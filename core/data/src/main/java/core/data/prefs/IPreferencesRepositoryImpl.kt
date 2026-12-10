package core.data.prefs

import core.data.icons.IIconImageStore
import core.data.icons.model.CustomIcon
import core.data.icons.model.DotColor
import core.data.icons.model.IconPack
import core.data.icons.model.IconShape
import core.data.icons.model.IconStyle
import core.data.icons.model.iconPackKeyFor
import core.data.launchables.LaunchableState
import core.data.launchables.awaitLoadedLaunchableState
import core.data.launchables.model.Launchable
import core.data.launchables.storedKeysResolvingTo
import core.data.launchables.storedWriteKey
import core.data.room.DatabaseTransaction
import core.data.room.TransactionEffects
import core.data.room.dao.LaunchableCustomizationDao
import core.data.room.dao.LaunchablePackCustomIconDao
import core.data.room.dao.SettingsDao
import kotlin.coroutines.coroutineContext
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

class IPreferencesRepositoryImpl(
    private val launchableCustomizationDao: LaunchableCustomizationDao,
    private val launchablePackCustomIconDao: LaunchablePackCustomIconDao,
    private val settingsDao: SettingsDao,
    private val imageStore: IIconImageStore,
    private val scope: CoroutineScope,
    private val accentColorArgb: Flow<Int>,
    private val dispatcher: CoroutineDispatcher = Dispatchers.IO,
    private val launchableStateProvider: () -> StateFlow<LaunchableState>
) : IPreferencesRepository {
    private val iconWriteMutex: Mutex = Mutex()
    override val launchableCustomizations: Flow<LaunchableCustomizations> = launchableCustomizationDao.observeAllWithPackCustomIcons()
    override val settings: Flow<Settings> = settingsDao.observe()
    override val settingsWithIconAppearance: Flow<SettingsWithIconAppearance> =
        settings.settingsWithIconAppearance(accentColorArgb = accentColorArgb)
    override val homeNotificationsEnabled: Flow<Boolean> = settings.homeNotificationsEnabled

    /**
     * The one stored key among [candidates] a set writes [item] to: the exact key if stored,
     * else the stored key resolving to [item], else its own key.
     */
    private suspend fun storedWriteKeyFor(item: Launchable, candidates: List<String>): String {
        val state: LaunchableState = launchableStateProvider().awaitLoadedLaunchableState()
        return state.storedWriteKey(candidates = candidates, targetKey = item.key)
    }

    /** Every stored key among [candidates] resolving to [item], for resets and removals. */
    private suspend fun storedKeysFor(item: Launchable, candidates: List<String>): List<String> {
        val state: LaunchableState = launchableStateProvider().awaitLoadedLaunchableState()
        return state.storedKeysResolvingTo(candidates = candidates, targetKey = item.key)
    }

    /** The stored customization key of [item] a set writes to. */
    private suspend fun storedCustomizationWriteKey(item: Launchable): String = storedWriteKeyFor(
        item = item,
        candidates = launchableCustomizationDao.getAll().map { customization -> customization.key }
    )

    /** The stored customization keys of [item] a reset or removal acts on. */
    private suspend fun storedCustomizationKeys(item: Launchable): List<String> = storedKeysFor(
        item = item,
        candidates = launchableCustomizationDao.getAll().map { customization -> customization.key }
    )

    /** The stored per-pack Custom icon key of [item] a set writes to. */
    private suspend fun storedPackCustomIconWriteKey(item: Launchable): String = storedWriteKeyFor(
        item = item,
        candidates = launchablePackCustomIconDao.getAll().map { record -> record.key }.distinct()
    )

    /** The stored per-pack Custom icon keys of [item] a reset or removal acts on. */
    private suspend fun storedPackCustomIconKeys(item: Launchable): List<String> = storedKeysFor(
        item = item,
        candidates = launchablePackCustomIconDao.getAll().map { record -> record.key }.distinct()
    )

    override fun setItemName(item: Launchable, name: String) {
        if (name.isBlank()) {
            resetItemName(item)
            return
        }
        scope.launch(dispatcher) {
            launchableCustomizationDao.setName(key = storedCustomizationWriteKey(item = item), name = name)
        }
    }

    override fun resetItemName(item: Launchable) {
        scope.launch(dispatcher) {
            storedCustomizationKeys(item = item).forEach { key ->
                launchableCustomizationDao.resetName(key = key)
            }
        }
    }

    override fun setCustomIcon(item: Launchable, icon: CustomIcon) {
        scope.launch(dispatcher) {
            withIconWriteLock {
                when (icon) {
                    is CustomIcon.Image -> {
                        val key: String = storedCustomizationWriteKey(item = item)
                        val previousIcon: CustomIcon.Image? = launchableCustomizationDao.get(key = key)?.icon
                        // One transaction, so a pick is never half-applied.
                        launchableCustomizationDao.inTransaction {
                            launchableCustomizationDao.setIcon(key = key, icon = icon)
                            deleteActivePackCustomIcons(item = item)
                        }
                        deleteReplacedImage(previousIcon = previousIcon, icon = icon)
                    }

                    is CustomIcon.PackDrawable -> launchablePackCustomIconDao.set(
                        key = storedPackCustomIconWriteKey(item = item),
                        iconPack = activeIconPackKey(),
                        icon = icon
                    )
                }
            }
        }
    }

    override fun resetCustomIcon(item: Launchable) {
        scope.launch(dispatcher) {
            withIconWriteLock {
                val customizationKeys: List<String> = storedCustomizationKeys(item = item)
                val previousIcons: List<CustomIcon.Image?> = customizationKeys.map { key ->
                    launchableCustomizationDao.get(key = key)?.icon
                }
                launchableCustomizationDao.inTransaction {
                    customizationKeys.forEach { key -> launchableCustomizationDao.resetIcon(key = key) }
                    deleteActivePackCustomIcons(item = item)
                }
                previousIcons.forEach { previousIcon -> deleteReplacedImage(previousIcon = previousIcon, icon = null) }
            }
        }
    }

    override fun resetCustomIcons() {
        scope.launch(dispatcher) {
            withIconWriteLock {
                launchableCustomizationDao.inTransaction {
                    launchableCustomizationDao.resetIcons()
                    launchablePackCustomIconDao.deleteAll()
                }
                imageStore.deleteAll()
            }
        }
    }

    /** The Icon pack key a pack Custom icon is chosen under now: the active pack's, or the System pack key. */
    private suspend fun activeIconPackKey(): String = iconPackKeyFor(packageName = settingsDao.getRow()?.iconPack)

    /** Deletes [item]'s Custom icon choice for the Icon pack active now, keeping every other pack's choice. */
    private suspend fun deleteActivePackCustomIcons(item: Launchable) {
        val currentIconPackKey: String = activeIconPackKey()
        storedPackCustomIconKeys(item = item).forEach { packKey ->
            launchablePackCustomIconDao.delete(key = packKey, iconPack = currentIconPackKey)
        }
    }

    override fun setHidden(item: Launchable, hidden: Boolean) {
        scope.launch(dispatcher) {
            if (hidden) {
                launchableCustomizationDao.setHidden(key = storedCustomizationWriteKey(item = item), hidden = true)
            } else {
                storedCustomizationKeys(item = item).forEach { key ->
                    launchableCustomizationDao.setHidden(key = key, hidden = false)
                }
            }
        }
    }

    override suspend fun removeLaunchableCustomizations(keys: List<String>) {
        if (keys.isEmpty()) {
            return
        }
        withIconWriteLock {
            val imageFiles: List<String> = launchableCustomizationDao.get(keys = keys).mapNotNull { customization ->
                customization.icon?.fileName
            }
            launchableCustomizationDao.delete(keys = keys)
            launchablePackCustomIconDao.delete(keys = keys)
            deleteImageFilesAfterCommit(imageFiles = imageFiles)
        }
    }

    /** Deletes the file of [previousIcon] when it is an image the [icon] write replaced. */
    private fun deleteReplacedImage(previousIcon: CustomIcon.Image?, icon: CustomIcon?) {
        val previousImage: CustomIcon.Image = previousIcon ?: return
        if (previousImage == icon) {
            return
        }
        imageStore.delete(fileName = previousImage.fileName)
    }

    /** Queues [imageFiles] for deletion after the surrounding transaction commits, or deletes them now. */
    private suspend fun deleteImageFilesAfterCommit(imageFiles: List<String>) {
        val effects: TransactionEffects? = coroutineContext[TransactionEffects.Key]
        if (effects == null) {
            deleteImageFiles(imageFiles = imageFiles)
        } else {
            effects.afterCommit { deleteImageFiles(imageFiles = imageFiles) }
        }
    }

    private fun deleteImageFiles(imageFiles: List<String>) {
        imageFiles.forEach { fileName -> imageStore.delete(fileName = fileName) }
    }

    /**
     * Serializes icon writes outside a database transaction. Inside one the database already
     * serializes writes, and taking the lock there could invert locks against a writer waiting
     * for the write connection.
     */
    private suspend inline fun <T> withIconWriteLock(block: suspend () -> T): T = if (coroutineContext[DatabaseTransaction.Key] != null) {
        block()
    } else {
        iconWriteMutex.withLock { block() }
    }

    override fun setIconPack(iconPack: IconPack) {
        scope.launch(dispatcher) {
            val packageName: String? = (iconPack as? IconPack.CustomIconPack)?.packageName
            settingsDao.update { settings -> settings.copy(iconPack = packageName) }
        }
    }

    override fun setIconShape(iconShape: IconShape) {
        scope.launch(dispatcher) {
            settingsDao.update { settings -> settings.copy(iconShape = iconShape) }
        }
    }

    override fun setReshapeOldIcons(enabled: Boolean) {
        scope.launch(dispatcher) {
            settingsDao.update { settings -> settings.copy(reshapeOldIcons = enabled) }
        }
    }

    override fun setIconStyle(iconStyle: IconStyle) {
        scope.launch(dispatcher) {
            settingsDao.update { settings -> settings.copy(iconStyle = iconStyle) }
        }
    }

    override fun setDotColor(dotColor: DotColor) {
        scope.launch(dispatcher) {
            settingsDao.update { settings -> settings.copy(dotColor = dotColor) }
        }
    }

    override fun setAutoFill(enabled: Boolean) {
        scope.launch(dispatcher) {
            settingsDao.update { settings -> settings.copy(autoFill = enabled) }
        }
    }

    override fun setHidePrivateSpaceWhenLocked(hide: Boolean) {
        scope.launch(dispatcher) {
            settingsDao.update { settings -> settings.copy(hidePrivateSpaceWhenLocked = hide) }
        }
    }

    override fun setScrubEdges(edges: ScrubEdges) {
        scope.launch(dispatcher) {
            settingsDao.update { settings -> settings.copy(scrubEdges = edges) }
        }
    }

    override fun setRailSide(side: RailSide) {
        scope.launch(dispatcher) {
            settingsDao.update { settings -> settings.copy(railSide = side) }
        }
    }

    override fun setAppListOrder(order: AppListOrder) {
        scope.launch(dispatcher) {
            settingsDao.update { settings -> settings.copy(appListOrder = order) }
        }
    }

    override fun setRankFoldersByUse(enabled: Boolean) {
        scope.launch(dispatcher) {
            settingsDao.update { settings -> settings.copy(rankFoldersByUse = enabled) }
        }
    }

    override fun setShowRecentlyInstalled(enabled: Boolean) {
        scope.launch(dispatcher) {
            settingsDao.update { settings -> settings.copy(showRecentlyInstalled = enabled) }
        }
    }

    override fun setRailHaptics(enabled: Boolean) {
        scope.launch(dispatcher) {
            settingsDao.update { settings -> settings.copy(railHaptics = enabled) }
        }
    }

    override fun setShowRail(enabled: Boolean) {
        scope.launch(dispatcher) {
            settingsDao.update { settings -> settings.copy(showRail = enabled) }
        }
    }

    override fun setSuggestOftenUsedApps(enabled: Boolean) {
        scope.launch(dispatcher) {
            settingsDao.update { settings -> settings.copy(suggestOftenUsedApps = enabled) }
        }
    }

    override fun setRotateHome(enabled: Boolean) {
        scope.launch(dispatcher) {
            settingsDao.update { settings: Settings -> settings.copy(rotateHome = enabled) }
        }
    }

    override fun setDefaultLauncherPromptEnabled(enabled: Boolean) {
        scope.launch(dispatcher) {
            settingsDao.update { settings -> settings.copy(defaultLauncherPromptEnabled = enabled) }
        }
    }

    override fun setOnboardingCompleted(completed: Boolean) {
        scope.launch(dispatcher) {
            settingsDao.update { settings -> settings.copy(onboardingCompleted = completed) }
        }
    }

    override fun setOpenSearchOnSwipeUp(enabled: Boolean) {
        scope.launch(dispatcher) {
            settingsDao.update { settings -> settings.copy(openSearchOnSwipeUp = enabled) }
        }
    }

    override fun setExpandNotificationsOnSwipeDown(enabled: Boolean) {
        scope.launch(dispatcher) {
            settingsDao.update { settings -> settings.copy(expandNotificationsOnSwipeDown = enabled) }
        }
    }

    override fun setOpenSearchOnHomePress(enabled: Boolean) {
        scope.launch(dispatcher) {
            settingsDao.update { settings -> settings.copy(openSearchOnHomePress = enabled) }
        }
    }

    override fun setHomeNotificationsEnabled(enabled: Boolean) {
        scope.launch(dispatcher) {
            settingsDao.update { settings -> settings.copy(homeNotificationsEnabled = enabled) }
        }
    }

    override fun setShowNotificationsInAppList(enabled: Boolean) {
        scope.launch(dispatcher) {
            settingsDao.update { settings -> settings.copy(showNotificationsInAppList = enabled) }
        }
    }

    override fun setDoubleTapToSleep(enabled: Boolean) {
        scope.launch(dispatcher) {
            settingsDao.update { settings -> settings.copy(doubleTapToSleep = enabled) }
        }
    }

    override fun setSearchSuggestions(enabled: Boolean) {
        scope.launch(dispatcher) {
            settingsDao.update { settings -> settings.copy(searchSuggestions = enabled) }
        }
    }

    override fun setSearchShowHiddenApps(enabled: Boolean) {
        scope.launch(dispatcher) {
            settingsDao.update { settings -> settings.copy(searchShowHiddenApps = enabled) }
        }
    }

    override fun setSearchAutoLaunch(enabled: Boolean) {
        scope.launch(dispatcher) {
            settingsDao.update { settings -> settings.copy(searchAutoLaunch = enabled) }
        }
    }

    override fun setSearchBottomAnchoredResults(enabled: Boolean) {
        scope.launch(dispatcher) {
            settingsDao.update { settings -> settings.copy(searchBottomAnchoredResults = enabled) }
        }
    }

    override fun setSearchCalculatorRow(enabled: Boolean) {
        scope.launch(dispatcher) {
            settingsDao.update { settings -> settings.copy(searchCalculatorRow = enabled) }
        }
    }

    override fun setSearchWebRow(enabled: Boolean) {
        scope.launch(dispatcher) {
            settingsDao.update { settings -> settings.copy(searchWebRow = enabled) }
        }
    }

    override fun setSearchPlayStoreRow(enabled: Boolean) {
        scope.launch(dispatcher) {
            settingsDao.update { settings -> settings.copy(searchPlayStoreRow = enabled) }
        }
    }

    override fun setSearchWebSuggestions(enabled: Boolean) {
        scope.launch(dispatcher) {
            settingsDao.update { settings -> settings.copy(searchWebSuggestions = enabled) }
        }
    }

    override fun setSearchContacts(enabled: Boolean) {
        scope.launch(dispatcher) {
            settingsDao.update { settings -> settings.copy(searchContacts = enabled) }
        }
    }

    override fun setSearchEngine(engine: SearchEngine) {
        scope.launch(dispatcher) {
            settingsDao.update { settings ->
                settings.copy(
                    searchEngine = engine,
                    searchWebSuggestions = settings.searchWebSuggestions && engine != SearchEngine.None
                )
            }
        }
    }

    override fun setCustomSearchEngineTemplate(template: String) {
        scope.launch(dispatcher) {
            settingsDao.update { settings -> settings.copy(searchEngine = SearchEngine.Custom, searchEngineTemplate = template) }
        }
    }
}
