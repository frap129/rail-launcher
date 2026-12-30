package core.data.shortcuts

import core.data.apps.model.AppProfile
import core.data.prefs.IPreferencesRepository
import core.data.prefs.withoutTapTargets
import core.data.profiles.IProfileSource
import core.data.profiles.awaitLoaded
import core.data.room.TransactionEffects
import core.data.room.dao.FavoriteDao
import core.data.room.dao.FloatingButtonSettingsDao
import core.data.room.dao.HeaderSettingsDao
import core.data.room.dao.ShortcutPlaceholderMarkDao
import core.data.room.dao.StandaloneShortcutDao
import core.data.runContained
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@OptIn(ExperimentalCoroutinesApi::class)
class IStandaloneShortcutRepositoryImpl(
    private val source: IStandaloneShortcutSource,
    private val standaloneShortcutDao: StandaloneShortcutDao,
    private val shortcutPlaceholderMarkDao: ShortcutPlaceholderMarkDao,
    private val favoriteDao: FavoriteDao,
    private val headerSettingsDao: HeaderSettingsDao,
    private val floatingButtonSettingsDao: FloatingButtonSettingsDao,
    private val preferencesRepository: IPreferencesRepository,
    private val shortcutSource: IShortcutSource,
    private val profileSource: IProfileSource,
    private val shortcutPinCoordinator: IShortcutPinCoordinator,
    scope: CoroutineScope
) : IStandaloneShortcutRepository {
    override val shortcuts: Flow<List<ShortcutLaunchable>> = source.shortcuts.map { shortcuts -> shortcuts.launchables }

    init {
        scope.launch {
            if (!shortcutPlaceholderMarkDao.hasMarks()) {
                return@launch
            }
            profileSource.awaitLoaded()
            combine(
                shortcutPlaceholderMarkDao.observeKeys(),
                profileSource.profiles
            ) { markKeys, profiles ->
                markKeys.toSet() to profiles.toShortcutProfiles()
            }
                .distinctUntilChanged()
                .flatMapLatest { (markKeys, profiles) -> resolutionOfMarks(markKeys = markKeys, profiles = profiles) }
                .collect { (droppedKeys, resolvedKeys) ->
                    runContained(message = "Failed to clear Shortcut placeholder marks") {
                        shortcutPlaceholderMarkDao.clearMarks(keys = (droppedKeys + resolvedKeys).toList())
                    }
                }
        }
    }

    /**
     * The marks this device can drop: a Shortcut the source resolved, or a key whose Profile is
     * gone. A mark whose Shortcut is unresolved or gone stays until the user removes it.
     */
    private fun resolutionOfMarks(markKeys: Set<String>, profiles: ShortcutProfiles): Flow<Pair<Set<String>, Set<String>>> {
        val knownKeys: Set<ShortcutKey> = markKeys
            .mapNotNullTo(mutableSetOf()) { key ->
                ShortcutKey.parse(key)?.takeIf { shortcutKey ->
                    isShortcutPlaceholder(key = shortcutKey, markedKeys = markKeys, profiles = profiles)
                }
            }
        val droppedKeys: Set<String> = markKeys - knownKeys.mapTo(mutableSetOf()) { key -> key.format() }
        if (knownKeys.isEmpty()) {
            return flowOf(droppedKeys to emptySet())
        }
        return shortcutSource.resolve(knownKeys).map { resolution ->
            droppedKeys to resolution.shortcuts.keys.mapTo(mutableSetOf()) { key -> key.format() }
        }
    }

    override suspend fun add(key: ShortcutKey, accept: suspend () -> Boolean): Boolean =
        shortcutPinCoordinator.runUnderPinLock(affectedProfiles = setOf(key.toAppProfile())) {
            if (!accept()) {
                return@runUnderPinLock false
            }
            // The system accepted the pin, so store it even if the requesting dialog is gone.
            withContext(NonCancellable) {
                val formattedKey: String = key.format()
                standaloneShortcutDao.inTransaction {
                    standaloneShortcutDao.insert(
                        StandaloneShortcutRecord(key = formattedKey, addedAt = System.currentTimeMillis())
                    )
                    favoriteDao.add(key = formattedKey)
                }
            }
            true
        }

    override suspend fun remove(keys: List<String>) {
        if (keys.isEmpty()) {
            return
        }
        reapplyPinsAround(keys = keys) {
            val effects: TransactionEffects = TransactionEffects()
            standaloneShortcutDao.inTransaction {
                withContext(effects) {
                    standaloneShortcutDao.delete(keys = keys)
                    favoriteDao.remove(keys = keys)
                    headerSettingsDao.updateIfChanged { settings -> settings.withoutTapTargets(keys = keys.toSet()) }
                    floatingButtonSettingsDao.updateIfChanged { settings -> settings.withoutTapTargets(keys = keys.toSet()) }
                    preferencesRepository.removeLaunchableCustomizations(keys = keys)
                    shortcutPlaceholderMarkDao.clearMarksWithoutStoredShortcuts(keys = keys)
                }
            }
            effects.run()
        }
    }

    override suspend fun delete(keys: List<String>) {
        if (keys.isEmpty()) {
            return
        }
        reapplyPinsAround(keys = keys) {
            standaloneShortcutDao.delete(keys = keys)
        }
    }

    private suspend fun reapplyPinsAround(keys: List<String>, block: suspend () -> Unit) {
        val affectedProfiles: Set<AppProfile> = keys.mapNotNullTo(mutableSetOf()) { key ->
            ShortcutKey.parse(key)?.toAppProfile()
        }
        shortcutPinCoordinator.runUnderPinLock(affectedProfiles = affectedProfiles) { block() }
    }
}
