package core.data.icons

import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import core.data.apps.model.App
import core.data.folders.Folder
import core.data.icons.model.CustomIcon
import core.data.icons.model.Icon
import core.data.icons.model.IconAppearance
import core.data.icons.model.IconPack
import core.data.icons.model.IconPackCategory
import core.data.icons.model.UNKNOWN_APP_UPDATE_TIME
import core.data.icons.model.activityIconFor
import core.data.icons.model.badgedFor
import core.data.icons.model.pickerArtwork
import core.data.icons.model.shapedFor
import core.data.icons.model.sortedCustomIconPacks
import core.data.launchables.model.Launchable
import core.data.prefs.IPreferencesRepository
import core.data.prefs.iconAppearance
import core.data.profiles.IProfileSource
import core.data.profiles.ProfileChange
import core.data.profiles.ProfileInfo
import core.data.room.dao.CustomIconPackDao
import core.data.room.dao.PackIconDao
import core.data.shortcuts.ShortcutLaunchable
import core.util.reemittingFlow
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import timber.log.Timber

internal const val ICON_PACK_THEME_ACTION: String = "com.novalauncher.THEME"

class IIconRepositoryImpl(
    private val context: Context,
    private val iconPackDao: CustomIconPackDao,
    private val iconDao: PackIconDao,
    private val iconPackSource: IIconPackSource,
    private val imageStore: IIconImageStore,
    private val profileSource: IProfileSource,
    private val preferencesRepository: IPreferencesRepository,
    private val scope: CoroutineScope,
    private val dispatcher: CoroutineDispatcher = Dispatchers.IO
) : IIconRepository {
    private val packageManager: PackageManager = context.packageManager
    private val iconPackIntents = listOf(
        Intent(ICON_PACK_THEME_ACTION),
        Intent("org.adw.launcher.icons.ACTION_PICK_ICON"),
        Intent("com.dlto.atom.launcher.THEME"),
        Intent("app.lawnchair.icons.THEMED_ICON"),
        Intent("android.intent.action.MAIN").addCategory("com.anddoes.launcher.THEME")
    )

    private val _iconPacks: MutableSharedFlow<Set<IconPack>> = reemittingFlow<Set<IconPack>>(
        initialValue = setOf(IconPack.SystemIconPack)
    )
    override val iconPacks: Flow<Set<IconPack>> = _iconPacks.asSharedFlow()

    init {
        scope.launch(dispatcher) {
            updateIconPacks()
        }

        scope.launch(dispatcher) {
            profileSource.changes.collect { change ->
                val packageName: String = when (change) {
                    is ProfileChange.PackageAdded -> change.packageName
                    is ProfileChange.PackageRemoved -> change.packageName
                    is ProfileChange.PackageChanged -> change.packageName
                    else -> return@collect
                }
                if (isIconPackChange(packageName = packageName)) {
                    updateIconPacks(reemitUnchanged = true)
                }
            }
        }
    }

    // A removed icon pack is only in the cached list; an installed one is only in PackageManager.
    private fun isIconPackChange(packageName: String): Boolean = _iconPacks.replayCache.any { packs ->
        packs.any { pack -> pack is IconPack.CustomIconPack && pack.packageName == packageName }
    } ||
        iconPackIntents.any { intent ->
            packageManager.queryIntentActivities(intent, 0).any { info -> info.activityInfo.packageName == packageName }
        }

    /**
     * Re-reads the installed Icon packs. A pack update can change drawables without changing the
     * set, so [reemitUnchanged] re-emits an equal set; the startup read only emits a new one.
     */
    suspend fun updateIconPacks(reemitUnchanged: Boolean = false) {
        // Present cached packs for quick loading
        val cachedIconPacks = getIconPacksFromCache()
        emitIconPacks(iconPacks = cachedIconPacks, reemitUnchanged = false)

        // Query currently installed packs and update cache
        val installedIconPacks = getInstalledIconPacks()
        val iconsToCache: List<Icon.PackIcon> = installedIconPacks
            .filterIsInstance<IconPack.CustomIconPack>()
            .flatMap { pack -> iconPackSource.appIcons(packPackageName = pack.packageName) }
        val iconsToRemove = iconDao.getAll().filterNot { iconsToCache.contains(it) }
        val packsToCache = installedIconPacks
            .filterIsInstance<IconPack.CustomIconPack>()
        val packsToRemove = cachedIconPacks
            .filterIsInstance<IconPack.CustomIconPack>()
            .filterNot { installedIconPacks.contains(it) }
        iconsToRemove.forEach { iconDao.delete(it) }
        iconsToCache.forEach { iconDao.insert(it) }
        packsToRemove.forEach { iconPackDao.delete(it) }
        packsToCache.forEach { iconPackDao.insert(it) }
        emitIconPacks(iconPacks = installedIconPacks, reemitUnchanged = reemitUnchanged)
    }

    private fun emitIconPacks(iconPacks: Set<IconPack>, reemitUnchanged: Boolean) {
        if (reemitUnchanged || _iconPacks.replayCache.lastOrNull() != iconPacks) {
            _iconPacks.tryEmit(iconPacks)
        }
    }

    override suspend fun getIcon(packPackageName: String, componentName: ComponentName, profile: ProfileInfo): Icon {
        val packIcon: Icon.PackIcon? = iconDao.getIcon(componentName, packPackageName)
        // An App Widget host icon is not Home's icon, so its App update time is not read and it never enters the Home icon cache.
        return packIcon?.badgedFor(profile = profile) ?: activityIconFor(
            componentName = componentName,
            profile = profile,
            lastUpdateTime = UNKNOWN_APP_UPDATE_TIME
        )
    }

    override suspend fun getAppIcons(packPackageName: String, apps: List<App>): Map<String, Icon> {
        if (apps.isEmpty()) {
            return emptyMap()
        }
        val packIcons: Map<ComponentName, Icon.PackIcon> = iconDao.getAllFromPack(
            componentNames = apps.map { app -> app.componentName },
            packPackageName = packPackageName
        )
            .associateBy { icon -> icon.componentName }
        return apps.mapNotNull { app ->
            packIcons[app.componentName]?.let { packIcon -> app.key to packIcon.badgedFor(profile = app.profileInfo) }
        }.toMap()
    }

    override suspend fun getAvailableCustomIcons(customIcons: Set<CustomIcon>): Set<CustomIcon> = withContext(dispatcher) {
        val availablePackIcons: List<CustomIcon> = customIcons
            .filterIsInstance<CustomIcon.PackDrawable>()
            .groupBy(CustomIcon.PackDrawable::packPackageName)
            .flatMap { (packPackageName, packIcons) ->
                val availableNames: Set<String> = iconPackSource.availableDrawableNames(
                    packPackageName = packPackageName,
                    drawableNames = packIcons.mapTo(mutableSetOf(), CustomIcon.PackDrawable::drawableName)
                )
                packIcons.filter { packIcon -> packIcon.drawableName in availableNames }
            }
        val availableImages: List<CustomIcon> = customIcons
            .filterIsInstance<CustomIcon.Image>()
            .filter { image -> imageStore.hasImage(fileName = image.fileName) }
        (availablePackIcons + availableImages).toSet()
    }

    override suspend fun getPackCategories(packPackageName: String): List<IconPackCategory> = withContext(dispatcher) {
        val iconAppearance: IconAppearance = preferencesRepository.iconAppearance.first().pickerArtwork
        iconPackSource.drawableCategories(packPackageName = packPackageName).map { category ->
            IconPackCategory(
                name = category.name,
                icons = category.drawableNames.map { drawableName ->
                    Icon.PackDrawableIcon(packPackageName = packPackageName, drawableName = drawableName)
                        .shapedFor(iconAppearance = iconAppearance)
                }
            )
        }
    }

    @OptIn(ExperimentalCoroutinesApi::class)
    override fun getSuggestedIcons(launchable: Launchable): Flow<List<Icon>> = combine(
        iconPacks,
        preferencesRepository.iconAppearance.map { iconAppearance -> iconAppearance.pickerArtwork }.distinctUntilChanged()
    ) { packs, iconAppearance -> packs.sortedCustomIconPacks() to iconAppearance }
        .flatMapLatest { (packs, iconAppearance) ->
            suggestIcons(launchable = launchable, packs = packs, iconAppearance = iconAppearance)
        }
        .flowOn(dispatcher)

    private fun suggestIcons(
        launchable: Launchable,
        packs: List<IconPack.CustomIconPack>,
        iconAppearance: IconAppearance
    ): Flow<List<Icon>> = when (launchable) {
        is App -> suggestAppIcons(app = launchable, packs = packs, iconAppearance = iconAppearance)

        is Folder, is ShortcutLaunchable ->
            suggestLabelIcons(label = launchable.name, packs = packs, iconAppearance = iconAppearance)

        else -> flowOf(emptyList())
    }

    private fun suggestAppIcons(app: App, packs: List<IconPack.CustomIconPack>, iconAppearance: IconAppearance): Flow<List<Icon>> = flow {
        val originalIcon: Icon = app.defaultIcon.shapedFor(iconAppearance = iconAppearance)
        emit(listOf(originalIcon))
        val packIconsByPack: Map<String, List<Icon.PackIcon>> = iconDao.getAll().groupBy { packIcon -> packIcon.packPackageName }
        val candidates: List<SuggestedIconCandidate> = packs.flatMap { pack ->
            appFilterCandidates(pack = pack, packIcons = packIconsByPack[pack.packageName].orEmpty())
        }
        val suggestedIcons: List<Icon> = rankSuggestedIcons(app = app, candidates = candidates)
            .map { suggestedIcon -> suggestedIcon.shapedFor(iconAppearance = iconAppearance) }
        if (suggestedIcons.isNotEmpty()) {
            emit(listOf(originalIcon) + suggestedIcons)
        }
    }

    /** The Suggested icon candidates [pack]'s appfilter entries [packIcons] offer: each mapped entry, then each drawable by name. */
    private fun appFilterCandidates(pack: IconPack.CustomIconPack, packIcons: List<Icon.PackIcon>): List<SuggestedIconCandidate> {
        val drawableNamesByResId: Map<Int, String> = iconPackSource.resolveDrawableNames(
            packPackageName = pack.packageName,
            resIds = packIcons.map { packIcon -> packIcon.resId }
        )
        val mappedCandidates: List<SuggestedIconCandidate> = packIcons
            .mapNotNull { packIcon ->
                drawableNamesByResId[packIcon.resId]?.let { drawableName ->
                    SuggestedIconCandidate(
                        packPackageName = pack.packageName,
                        drawableName = drawableName,
                        componentName = packIcon.componentName
                    )
                } ?: run {
                    Timber.w("Icon pack %s no longer provides %s", pack.packageName, packIcon.componentName)
                    null
                }
            }
        val nameCandidates: List<SuggestedIconCandidate> = drawableNamesByResId.values.distinct()
            .map { drawableName -> SuggestedIconCandidate(packPackageName = pack.packageName, drawableName = drawableName) }
        return mappedCandidates + nameCandidates
    }

    private fun suggestLabelIcons(label: String, packs: List<IconPack.CustomIconPack>, iconAppearance: IconAppearance): Flow<List<Icon>> =
        flow {
            val words: List<String> = suggestionWordsFor(name = label)
            emit(emptyList())
            if (words.isEmpty()) {
                return@flow
            }
            val candidates: MutableList<SuggestedIconCandidate> = mutableListOf()
            for (pack in packs) {
                iconPackSource.drawableCategories(packPackageName = pack.packageName)
                    .flatMapTo(candidates) { category ->
                        category.drawableNames.map { drawableName ->
                            SuggestedIconCandidate(packPackageName = pack.packageName, drawableName = drawableName)
                        }
                    }
                emit(
                    rankLabelSuggestedIcons(labelWords = words, candidates = candidates)
                        .map { suggestedIcon -> suggestedIcon.shapedFor(iconAppearance = iconAppearance) }
                )
            }
        }

    private suspend fun getIconPacksFromCache(): Set<IconPack> = mutableSetOf<IconPack>(IconPack.SystemIconPack).apply {
        iconPackDao.getAll().forEach { pack ->
            add(
                IconPack.CustomIconPack(
                    pack.name,
                    pack.packageName,
                    pack.icon
                )
            )
        }
    }

    private fun getInstalledIconPacks(): Set<IconPack> = iconPackIntents
        .flatMap { packageManager.queryIntentActivities(it, 0) }
        .mapTo(mutableSetOf<IconPack>()) { info ->
            IconPack.CustomIconPack(
                info.loadLabel(packageManager).toString(),
                info.activityInfo.packageName,
                Icon.ApplicationIcon(info.activityInfo.packageName)
            )
        }.apply {
            add(IconPack.SystemIconPack)
        }
}
