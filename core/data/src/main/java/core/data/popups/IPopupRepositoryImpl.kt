package core.data.popups

import core.data.apps.model.AppProfile
import core.data.cleanup.IStoredKeyClassifier
import core.data.cleanup.StoredKeyState
import core.data.launchables.ILaunchableRepository
import core.data.launchables.LaunchableState
import core.data.launchables.awaitLoadedLaunchableState
import core.data.launchables.isKeptKey
import core.data.launchables.resolvedKey
import core.data.launchables.resolvesTo
import core.data.launchables.storedKeysResolvingTo
import core.data.launchables.storedWriteKey
import core.data.reorderedPinned
import core.data.retryWithExponentialBackoff
import core.data.room.DatabaseTransaction
import core.data.room.TransactionEffects
import core.data.room.dao.PopupDao
import core.data.room.dao.ShortcutPlaceholderMarkDao
import core.data.shortcuts.IShortcutPinCoordinator
import core.data.shortcuts.ShortcutKey
import core.data.shortcuts.ShortcutLaunchable
import core.data.widgets.AppWidgetId
import core.data.widgets.IRemoveOwnerWidgets
import core.data.widgets.IWidgetAreaRepository
import kotlin.coroutines.coroutineContext
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.channels.BufferOverflow
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

private data class ItemResolution(val itemsByOwner: Map<String, List<PopupItem>>)

private val UNLOADED_ITEMS: ItemResolution = ItemResolution(itemsByOwner = emptyMap())

class IPopupRepositoryImpl(
    private val popupDao: PopupDao,
    private val launchableRepository: ILaunchableRepository,
    private val storedKeyClassifier: IStoredKeyClassifier,
    private val shortcutPinCoordinator: IShortcutPinCoordinator,
    private val shortcutPlaceholderMarkDao: ShortcutPlaceholderMarkDao,
    scope: CoroutineScope,
    private val widgetAreaRepository: IWidgetAreaRepository,
    private val removeOwnerWidgets: IRemoveOwnerWidgets
) : IPopupRepository {
    private val itemMutex: Mutex = Mutex()
    private val removedWidgets: MutableSharedFlow<AppWidgetId> = MutableSharedFlow(
        extraBufferCapacity = 32,
        onBufferOverflow = BufferOverflow.DROP_OLDEST
    )

    override val removedWidgetIds: SharedFlow<AppWidgetId> = removedWidgets.asSharedFlow()

    private val itemRecords: StateFlow<List<PopupItemRecord>?> = popupDao.observeAllItems()
        .map<List<PopupItemRecord>, List<PopupItemRecord>?> { records -> records }
        .stateIn(scope = scope, started = SharingStarted.Eagerly, initialValue = null)

    private val classifiedKeys: Flow<Set<String>> = itemRecords.filterNotNull()
        .map { records ->
            records.flatMapTo(mutableSetOf()) { record -> listOf(record.itemKey, record.ownerKey) }
        }
        .distinctUntilChanged()

    private val itemResolution: StateFlow<ItemResolution> = combine(
        itemRecords.filterNotNull(),
        storedKeyClassifier.observe(classifiedKeys)
    ) { records, states ->
        // The classifier lags a key-set change, so wait for it to reach every stored key.
        if (states == null || records.any { record -> record.itemKey !in states || record.ownerKey !in states }) {
            null
        } else {
            resolveItems(records = records, states = states)
        }
    }
        .filterNotNull()
        .retryWithExponentialBackoff()
        .stateIn(scope = scope, started = SharingStarted.Eagerly, initialValue = UNLOADED_ITEMS)

    override fun hiddenShortcuts(ownerKey: String): Flow<Set<String>> = combine(
        popupDao.observeAllHiddenShortcuts(),
        launchableRepository.launchableState
    ) { allHiddenShortcuts, state ->
        allHiddenShortcuts
            .filter { shortcut -> state.resolvesTo(storedKey = shortcut.ownerKey, targetKey = ownerKey) }
            .mapTo(mutableSetOf()) { shortcut -> shortcut.shortcutId }
    }.distinctUntilChanged()

    override val hiddenShortcutsByOwner: Flow<Map<String, Set<String>>> = combine(
        popupDao.observeAllHiddenShortcuts(),
        launchableRepository.launchableState
    ) { allHiddenShortcuts, state ->
        allHiddenShortcuts
            .groupBy(
                { shortcut -> state.resolvedKey(key = shortcut.ownerKey) },
                { shortcut -> shortcut.shortcutId }
            )
            .mapValues { (_, shortcutIds) -> shortcutIds.toSet() }
    }.distinctUntilChanged()

    override suspend fun setShortcutHidden(ownerKey: String, shortcutId: String, hidden: Boolean) {
        val state: LaunchableState = launchableRepository.launchableState.awaitLoadedLaunchableState()
        if (hidden) {
            popupDao.setShortcutHidden(
                ownerKey = state.storedWriteKey(candidates = storedOwnerCandidates(), targetKey = ownerKey),
                shortcutId = shortcutId,
                hidden = true
            )
        } else {
            storedOwnerKeys(ownerKey = ownerKey, state = state).forEach { storedOwner ->
                popupDao.setShortcutHidden(ownerKey = storedOwner, shortcutId = shortcutId, hidden = false)
            }
        }
    }

    override fun items(ownerKey: String): Flow<List<PopupItem>> = itemResolution
        .map { resolution -> resolution.itemsByOwner[ownerKey].orEmpty() }
        .distinctUntilChanged()

    override val itemCounts: Flow<Map<String, Int>> = itemResolution
        .map { resolution -> resolution.itemsByOwner.mapValues { (_, items) -> items.size } }
        .distinctUntilChanged()

    override suspend fun setItems(ownerKey: String, add: List<String>, remove: Set<String>) {
        val additions: List<String> = add
            .filterNot { itemKey -> itemKey == ownerKey || itemKey in remove }
            .distinct()
        withItemLock {
            val state: LaunchableState = launchableRepository.launchableState.awaitLoadedLaunchableState()
            val ownerCandidates: List<String> = storedOwnerCandidates()
            val storedOwners: List<String> = state.storedKeysResolvingTo(candidates = ownerCandidates, targetKey = ownerKey)
            val recordsByOwner: Map<String, List<PopupItemRecord>> = storedOwners.associateWith { storedOwner ->
                popupDao.getItems(ownerKey = storedOwner)
            }
            val removedKeysByOwner: List<Pair<String, List<String>>> = removedKeysByOwner(
                recordsByOwner = recordsByOwner,
                removedItemKeys = { storedItemKey ->
                    storedItemKey in remove || remove.any { target -> state.resolvesTo(storedKey = storedItemKey, targetKey = target) }
                }
            )
            val existingItemKeys: Set<String> = recordsByOwner.values
                .flatMap { records -> records.map { record -> state.resolvedKey(key = record.itemKey) } }
                .toSet()
            val newAdditions: List<String> = additions.filterNot { itemKey -> itemKey in existingItemKeys }
            val writeOwnerKey: String = state.storedWriteKey(candidates = ownerCandidates, targetKey = ownerKey)
            val affectedPins: Set<AppProfile> = pinsOf(additions + remove)
            popupDao.inTransaction {
                val removedItemKeys: List<String> = removedKeysByOwner.flatMap { (_, keys) -> keys }
                if (removedItemKeys.isNotEmpty()) {
                    deleteItemKeys(itemKeys = removedItemKeys) {
                        removedKeysByOwner.forEach { (storedOwner, keys) -> popupDao.removeItems(ownerKey = storedOwner, itemKeys = keys) }
                    }
                }
                if (newAdditions.isNotEmpty()) {
                    popupDao.appendItems(ownerKey = writeOwnerKey, itemKeys = newAdditions)
                }
            }
            shortcutPinCoordinator.reapplyPins(affectedProfiles = affectedPins)
        }
    }

    override suspend fun removeItem(ownerKey: String, itemKey: String) {
        withItemLock {
            val state: LaunchableState = launchableRepository.launchableState.awaitLoadedLaunchableState()
            val removedKeysByOwner: List<Pair<String, List<String>>> = removedKeysByOwner(
                recordsByOwner = storedOwnerKeys(ownerKey = ownerKey, state = state).associateWith { storedOwner ->
                    popupDao.getItems(ownerKey = storedOwner)
                },
                removedItemKeys = { storedItemKey -> state.resolvesTo(storedKey = storedItemKey, targetKey = itemKey) }
            )
            val removedItemKeys: List<String> = removedKeysByOwner.flatMap { (_, keys) -> keys }
            deleteItemKeys(itemKeys = removedItemKeys) {
                removedKeysByOwner.forEach { (storedOwner, keys) -> popupDao.removeItems(ownerKey = storedOwner, itemKeys = keys) }
            }
            shortcutPinCoordinator.reapplyPins(affectedProfiles = pinsOf(listOf(itemKey)))
        }
    }

    override suspend fun setItemOrder(ownerKey: String, orderedItemKeys: List<String>) {
        withItemLock {
            val state: LaunchableState = launchableRepository.launchableState.awaitLoadedLaunchableState()
            val records: List<PopupItemRecord> = storedOwnerKeys(ownerKey = ownerKey, state = state)
                .flatMap { storedOwner -> popupDao.getItems(ownerKey = storedOwner) }
                .sortedBy { item -> item.position }
                .distinctBy { record -> state.resolvedKey(key = record.itemKey) }
            val reordered: List<PopupItemRecord> = records.reorderedPinned(
                orderedKeys = orderedItemKeys,
                keyOf = { record -> state.resolvedKey(key = record.itemKey) },
                isPinned = { record -> state.isKeptKey(record.itemKey) }
            )
            if (reordered != records) {
                popupDao.updatePositions(reordered.mapIndexed { index, record -> record.copy(position = index) })
            }
        }
    }

    /** Every stored Pop-up owner key, from Pop-up items and hidden Shortcuts. */
    private suspend fun storedOwnerCandidates(): List<String> = (
        popupDao.getAllItems().map { record -> record.ownerKey } +
            popupDao.getAllOwnerKeys()
        ).distinct()

    /** The stored Pop-up owner keys resolving to [ownerKey] in [state]. */
    private suspend fun storedOwnerKeys(ownerKey: String, state: LaunchableState): List<String> =
        state.storedKeysResolvingTo(candidates = storedOwnerCandidates(), targetKey = ownerKey)

    /** The stored item keys in each owner's [recordsByOwner] that [removedItemKeys] selects. */
    private fun removedKeysByOwner(
        recordsByOwner: Map<String, List<PopupItemRecord>>,
        removedItemKeys: (storedItemKey: String) -> Boolean
    ): List<Pair<String, List<String>>> = recordsByOwner.mapNotNull { (storedOwner, records) ->
        val removedKeys: List<String> = records
            .map { record -> record.itemKey }
            .filter(removedItemKeys)
        removedKeys.takeIf { keys -> keys.isNotEmpty() }?.let { keys -> storedOwner to keys }
    }

    override suspend fun deleteOwner(ownerKey: String): List<AppWidgetId> = withItemLock {
        val state: LaunchableState = launchableRepository.launchableState.awaitLoadedLaunchableState()
        val storedOwners: List<String> = storedOwnerKeys(ownerKey = ownerKey, state = state)
        val removedKeys: List<String> = storedOwners.flatMap { storedOwner -> popupDao.getItems(storedOwner).map { item -> item.itemKey } }
        storedOwners.forEach { storedOwner -> popupDao.deleteHiddenForOwner(storedOwner) }
        deleteItemKeys(itemKeys = removedKeys) {
            storedOwners.forEach { storedOwner -> popupDao.deleteItemsForOwner(storedOwner) }
        }
        val effects: TransactionEffects? = coroutineContext[TransactionEffects.Key]
        shortcutPinCoordinator.reapplyPins(affectedProfiles = pinsOf(removedKeys))
        val freedIds: List<AppWidgetId> = if (effects == null) {
            removeOwnerWidgets(ownerKey).also { ownedIds ->
                ownedIds.forEach { appWidgetId -> removedWidgets.tryEmit(appWidgetId) }
            }
        } else {
            widgetAreaRepository.removeOwnerPlaces(ownerKey).also { ownedIds ->
                // Releasing system Widget ids cannot be undone, so it waits for the commit.
                effects.afterCommit {
                    removeOwnerWidgets.release(appWidgetIds = ownedIds)
                    ownedIds.forEach { appWidgetId -> removedWidgets.tryEmit(appWidgetId) }
                }
            }
        }
        freedIds
    }

    override suspend fun deleteItemsByKey(itemKeys: List<String>) {
        if (itemKeys.isEmpty()) {
            return
        }
        withItemLock {
            val storedItemKeys: List<String> = itemKeys.distinct()
            deleteItemKeys(itemKeys = storedItemKeys) { popupDao.deleteItemsByKey(storedItemKeys) }
            shortcutPinCoordinator.reapplyPins(affectedProfiles = pinsOf(storedItemKeys))
        }
    }

    override val notificationsEnabled: Flow<Boolean> = popupDao.observeSettings()
        .map { settings -> settings?.notificationsEnabled ?: false }

    override suspend fun setNotificationsEnabled(enabled: Boolean) {
        popupDao.upsertSettings(settings = PopupSettingsRecord(notificationsEnabled = enabled))
    }

    /** Deletes the stored [itemKeys] with [delete] and clears their unstored Shortcut placeholder marks in one transaction. */
    private suspend fun deleteItemKeys(itemKeys: Collection<String>, delete: suspend () -> Unit) {
        if (itemKeys.isEmpty()) {
            return
        }
        popupDao.inTransaction {
            delete()
            shortcutPlaceholderMarkDao.clearMarksWithoutStoredShortcuts(keys = itemKeys.toList())
        }
    }

    /**
     * Serializes Pop-up writes. Inside a database transaction the database already serializes them,
     * and taking the lock there could invert locks against a writer waiting for the write connection.
     */
    private suspend inline fun <T> withItemLock(block: suspend () -> T): T = if (coroutineContext[DatabaseTransaction.Key] != null) {
        block()
    } else {
        itemMutex.withLock { block() }
    }
}

private fun pinsOf(itemKeys: Iterable<String>): Set<AppProfile> = itemKeys
    .mapNotNull { itemKey -> ShortcutKey.parse(itemKey) }
    .mapTo(mutableSetOf()) { key -> key.toAppProfile() }

private fun resolveItems(records: List<PopupItemRecord>, states: Map<String, StoredKeyState>): ItemResolution {
    val itemsByOwner: MutableMap<String, MutableList<PopupItem>> = mutableMapOf()
    records.sortedBy { record -> record.position }.forEach { record ->
        val state: StoredKeyState = states[record.itemKey] ?: return@forEach
        if (state is StoredKeyState.Present) {
            val ownerKey: String = (states[record.ownerKey] as? StoredKeyState.Present)?.launchable?.key ?: record.ownerKey
            itemsByOwner.getOrPut(ownerKey) { mutableListOf() }.add(state.toPopupItem())
        }
    }
    return ItemResolution(
        itemsByOwner = itemsByOwner.mapValues { (_, items) -> items.distinctBy { item -> item.launchable.key } }
    )
}

private fun StoredKeyState.Present.toPopupItem(): PopupItem = when (val current = launchable) {
    is ShortcutLaunchable -> PopupItem.Shortcut(launchable = current, isEnabled = current.isEnabled)
    else -> PopupItem.Launchable(launchable = current)
}
