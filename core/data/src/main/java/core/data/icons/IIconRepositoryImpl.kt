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
import core.util.WarnOnce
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

    /** Warns once per stale pack icon, so a drawable a pack no longer provides does not warn on every pass. */
    private val stalePackIconWarnings: WarnOnce<Icon.PackIcon> = WarnOnce()

    private val _iconPacks: MutableSharedFlow<Set<IconPack>> = reemittingFlow<Set<IconPack>>(
        initialValue = setOf(IconPack.SystemIconPack)
    )
    override val iconPacks: Flow<Set<IconPack>> = _iconPacks.asSharedFlow()

    override suspend fun getInstalledIconPacks(): Set<IconPack> = withContext(dispatcher) {
        queryInstalledIconPacks()
    }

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
        val installedIconPacks = queryInstalledIconPacks()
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

    override suspend fun getAutoFilledAppIcons(currentPackPackageName: String, apps: List<App>): Map<String, Icon> {
        if (apps.isEmpty()) {
            return emptyMap()
        }
        val packs: List<IconPack.CustomIconPack> = iconPacks.first().sortedCustomIconPacks()
        if (packs.isEmpty()) {
            return emptyMap()
        }
        val candidatesByPackage: Map<String, List<SuggestedIconCandidate>> =
            autoFillCandidatesByPackage(packs = packs, apps = apps)
        return apps.mapNotNull { app ->
            val suggestedIcon: Icon.PackDrawableIcon? = autoFilledIconFor(
                currentPackPackageName = currentPackPackageName,
                app = app,
                candidates = candidatesByPackage[app.packageName].orEmpty()
            )
            suggestedIcon?.let { suggestedIcon ->
                app.key to suggestedIcon.badgedFor(profile = app.profileInfo)
            }
        }.toMap()
    }

    /**
     * The mapped Suggested icon candidates for [apps], grouped by the package their appfilter entry maps, built from
     * one read of only the packs' cached icons for those packages: each pack's
     * drawable names come from one batch read of its relevant entries' resIds, and no name candidates are built, as
     * name matches stay picker-only.
     */
    private suspend fun autoFillCandidatesByPackage(
        packs: List<IconPack.CustomIconPack>,
        apps: List<App>
    ): Map<String, List<SuggestedIconCandidate>> {
        val packIconsByPack: Map<String, List<Icon.PackIcon>> = iconDao.getAllForPackages(
            packPackageNames = packs.map { pack -> pack.packageName },
            componentPackageNames = apps.map { app -> app.packageName }.distinct()
        ).groupBy { packIcon -> packIcon.packPackageName }
        val candidatesByPackage: MutableMap<String, MutableList<SuggestedIconCandidate>> = mutableMapOf()
        for (pack in packs) {
            val packIcons: List<Icon.PackIcon> = packIconsByPack[pack.packageName].orEmpty()
            if (packIcons.isEmpty()) {
                continue
            }
            val drawableNamesByResId: Map<Int, String> = drawableNamesByResId(pack = pack, packIcons = packIcons)
            mappedCandidates(packIcons = packIcons, drawableNamesByResId = drawableNamesByResId)
                .forEach { candidate ->
                    val candidatePackageName: String = candidate.componentName?.packageName ?: return@forEach
                    candidatesByPackage.getOrPut(key = candidatePackageName) { mutableListOf() }.add(candidate)
                }
        }
        return candidatesByPackage
    }

    /**
     * The Auto-fill icon for [app] among its package's mapped [candidates]: a package-level match in the current pack
     * (another activity of the App) fills before any other pack's match, and the current pack's exact-component icon
     * never fills, as a covered App is the caller's to leave out.
     */
    private fun autoFilledIconFor(
        currentPackPackageName: String,
        app: App,
        candidates: List<SuggestedIconCandidate>
    ): Icon.PackDrawableIcon? {
        val activePackageCandidates: List<SuggestedIconCandidate> = candidates.filter { candidate ->
            candidate.packPackageName == currentPackPackageName && candidate.componentName != app.componentName
        }
        val otherPackCandidates: List<SuggestedIconCandidate> = candidates.filter { candidate ->
            candidate.packPackageName != currentPackPackageName
        }
        val prioritizedCandidates: List<SuggestedIconCandidate> =
            activePackageCandidates.ifEmpty { otherPackCandidates }
        return rankSuggestedIcons(app = app, candidates = prioritizedCandidates).firstOrNull()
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
        val drawableNamesByResId: Map<Int, String> = drawableNamesByResId(pack = pack, packIcons = packIcons)
        val mappedCandidates: List<SuggestedIconCandidate> =
            mappedCandidates(packIcons = packIcons, drawableNamesByResId = drawableNamesByResId)
        val nameCandidates: List<SuggestedIconCandidate> = drawableNamesByResId.values.distinct()
            .map { drawableName -> SuggestedIconCandidate(packPackageName = pack.packageName, drawableName = drawableName) }
        return mappedCandidates + nameCandidates
    }

    /** The drawable names [packIcons]' resIds resolve to in [pack], in one batch read, dropping any it no longer provides. */
    private fun drawableNamesByResId(pack: IconPack.CustomIconPack, packIcons: List<Icon.PackIcon>): Map<Int, String> =
        iconPackSource.resolveDrawableNames(
            packPackageName = pack.packageName,
            resIds = packIcons.map { packIcon -> packIcon.resId }
        )

    /**
     * The candidates [packIcons] map, dropping any whose drawable its pack no longer provides: a dropped entry warns
     * once per breakage, forgotten when it resolves again so a later breakage warns again.
     */
    private fun mappedCandidates(packIcons: List<Icon.PackIcon>, drawableNamesByResId: Map<Int, String>): List<SuggestedIconCandidate> =
        packIcons.mapNotNull { packIcon ->
            val drawableName: String? = drawableNamesByResId[packIcon.resId]
            if (drawableName == null) {
                stalePackIconWarnings.warnOnce(key = packIcon) {
                    Timber.w("Icon pack %s no longer provides %s", packIcon.packPackageName, packIcon.componentName)
                }
                null
            } else {
                stalePackIconWarnings.forget(key = packIcon)
                SuggestedIconCandidate(
                    packPackageName = packIcon.packPackageName,
                    drawableName = drawableName,
                    componentName = packIcon.componentName
                )
            }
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

    private fun queryInstalledIconPacks(): Set<IconPack> = iconPackIntents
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
