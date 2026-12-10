package core.data.launchables

import android.os.UserHandle
import core.data.R
import core.data.apps.HomeApps
import core.data.apps.IAppRepository
import core.data.apps.model.App
import core.data.apps.model.AppProfile
import core.data.apps.model.isPrivateApp
import core.data.apps.model.packageRepresentativeNames
import core.data.folders.Folder
import core.data.folders.FolderRecord
import core.data.folders.resolveFolders
import core.data.icons.IIconRepository
import core.data.icons.model.Icon
import core.data.icons.model.IconAppearance
import core.data.icons.model.IconStyle
import core.data.icons.model.shapedFor
import core.data.launchables.model.Launchable
import core.data.launchables.model.LaunchableAppearance
import core.data.launchables.model.LaunchableGroup
import core.data.launchables.model.LaunchableIcons
import core.data.launchables.model.LaunchableNames
import core.data.launchables.model.RailLaunchable
import core.data.launchables.model.resolveCustomIcon
import core.data.launchables.model.resolveLaunchableIcons
import core.data.launchables.model.toPickerGroups
import core.data.launches.ILaunchCountRepository
import core.data.launches.LaunchCountRecord
import core.data.launches.combinedLaunchCount
import core.data.launches.combinedRecentUseRank
import core.data.prefs.AppListOrder
import core.data.prefs.IPreferencesRepository
import core.data.prefs.LaunchableCustomization
import core.data.prefs.LaunchableCustomizations
import core.data.prefs.Settings
import core.data.prefs.SettingsWithIconAppearance
import core.data.prefs.toCustomIconChoices
import core.data.prefs.toHiddenKeys
import core.data.prefs.toLaunchableNames
import core.data.prefs.withActivityAliasSwapResolvedKeys
import core.data.profiles.IPrivateSpaceStatus
import core.data.profiles.IProfileSource
import core.data.profiles.PrivateSpaceStatus
import core.data.profiles.ProfileInfo
import core.data.retryWithExponentialBackoff
import core.data.room.dao.FolderDao
import core.data.room.dao.PopupDao
import core.data.shortcuts.IStandaloneShortcutSource
import core.data.shortcuts.ShortcutKey
import core.data.shortcuts.ShortcutLaunchable
import core.data.shortcuts.StandaloneShortcuts
import core.data.shortcuts.withResolvedIcon
import core.data.time.IClockSource
import core.util.WHILE_SUBSCRIBED_TIMEOUT_MS
import java.util.Locale
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn

private data class FolderAppList(val records: List<FolderRecord>, val memberKeys: Set<String>)

private data class AppListSources(val folderAppList: FolderAppList, val standaloneShortcuts: StandaloneShortcuts)

private data class AppState(
    val homeApps: HomeApps?,
    val privateSpaceStatus: PrivateSpaceStatus,
    val locale: Locale,
    val profiles: List<ProfileInfo>
)

/** The Launch counts the App List order needs, or that they have not loaded yet. */
private sealed interface LaunchCounts {
    data object Loading : LaunchCounts

    data class Loaded(val records: List<LaunchCountRecord>) : LaunchCounts
}

/**
 * The Launchable State before the App List order applies, whose Initial groups hold the order
 * their items resolved in, plus the settings that choose the order to apply whenever a Launch
 * count changes.
 */
private data class UnorderedLaunchableState(val state: LaunchableState, val appListOrder: AppListOrder, val rankFoldersByUse: Boolean)

class ILaunchableRepositoryImpl(
    appRepository: IAppRepository,
    private val iconRepository: IIconRepository,
    private val profileSource: IProfileSource,
    private val preferencesRepository: IPreferencesRepository,
    folderDao: FolderDao,
    popupDao: PopupDao,
    standaloneShortcutSource: IStandaloneShortcutSource,
    private val privateSpaceStatus: IPrivateSpaceStatus,
    private val launchCountRepository: ILaunchCountRepository,
    private val clockSource: IClockSource,
    private val scope: CoroutineScope
) : ILaunchableRepository {
    private val builtinGroup: LaunchableGroup.Builtin = LaunchableGroup.Builtin(
        items = listOf(
            RailLaunchable(
                defaultName = "Rail Settings",
                defaultIcon = Icon.RailIcon(R.drawable.settings_icon),
                deeplink = "rail-launcher://settings/main"
            )
        )
    )

    private val folderAppList: Flow<FolderAppList> = combine(
        folderDao.observeAll(),
        popupDao.observeAllItems()
    ) { records, items ->
        val folderKeys: Set<String> = records.mapTo(mutableSetOf()) { record -> Folder(folderId = record.id).key }
        FolderAppList(
            records = records,
            memberKeys = items
                .asSequence()
                .filter { item -> item.ownerKey in folderKeys }
                .mapTo(mutableSetOf()) { item -> item.itemKey }
        )
    }.distinctUntilChanged()

    private val appListSources: Flow<AppListSources> = combine(
        folderAppList,
        standaloneShortcutSource.shortcuts
    ) { folders, shortcuts ->
        AppListSources(folderAppList = folders, standaloneShortcuts = shortcuts)
    }

    // Icon pack changes re-resolve every icon, so the pack flow triggers the App state. The clock
    // source reports locale changes, which re-key and re-order the Initial groups.
    private val appState: Flow<AppState> = combine(
        appRepository.homeApps,
        privateSpaceStatus.status,
        iconRepository.iconPacks,
        clockSource.readings.map { reading -> reading.locale }.distinctUntilChanged(),
        profileSource.profiles
    ) { homeApps, status, _, locale, profiles ->
        AppState(homeApps = homeApps, privateSpaceStatus = status, locale = locale, profiles = profiles)
    }

    private val unorderedLaunchableState: Flow<UnorderedLaunchableState> = combine(
        appState,
        preferencesRepository.launchableCustomizations,
        preferencesRepository.settingsWithIconAppearance,
        appListSources
    ) {
            apps: AppState,
            customizations: LaunchableCustomizations,
            settingsWithIconAppearance: SettingsWithIconAppearance,
            sources: AppListSources
        ->
        resolve(
            appState = apps,
            customizations = customizations,
            settings = settingsWithIconAppearance.settings,
            iconAppearance = settingsWithIconAppearance.iconAppearance,
            appListSources = sources
        )
    }

    // The retry wraps only the counts, so a count failure never restarts the other sources. Shared so
    // a re-collection or retry keeps the last loaded counts, and readiness never drops back to a
    // stage that hides the App List.
    private val launchCounts: StateFlow<LaunchCounts> = launchCountRepository.counts
        .map<List<LaunchCountRecord>, LaunchCounts> { records -> LaunchCounts.Loaded(records = records) }
        .retryWithExponentialBackoff()
        .stateIn(
            scope = scope,
            started = SharingStarted.WhileSubscribed(WHILE_SUBSCRIBED_TIMEOUT_MS),
            initialValue = LaunchCounts.Loading
        )

    override val launchableState: StateFlow<LaunchableState> = combine(
        unorderedLaunchableState,
        launchCounts
    ) { unorderedState, counts ->
        unorderedState.toLaunchableState(launchCounts = counts)
    }
        .retryWithExponentialBackoff()
        .withRecentlyInstalled(
            isShown = preferencesRepository.settings.map { settings -> settings.showRecentlyInstalled },
            clockSource = clockSource
        )
        .stateIn(
            scope = scope,
            started = SharingStarted.WhileSubscribed(WHILE_SUBSCRIBED_TIMEOUT_MS),
            initialValue = LaunchableState(
                groups = emptyList(),
                launchables = emptyList(),
                readiness = LaunchableReadiness.Loading
            )
        )

    override val launchables: Flow<List<Launchable>> = launchableState.map { state -> state.launchables }

    private fun UnorderedLaunchableState.toLaunchableState(launchCounts: LaunchCounts): LaunchableState = when (launchCounts) {
        LaunchCounts.Loading -> state

        is LaunchCounts.Loaded -> {
            val orderedReadiness: LaunchableReadiness? = when (state.readiness) {
                LaunchableReadiness.LastKnownHomeReady -> LaunchableReadiness.LastKnownAppListReady
                LaunchableReadiness.HomeReady -> LaunchableReadiness.AppListReady
                else -> null
            }
            if (orderedReadiness == null) {
                state
            } else {
                val ranking: AppListRanking = appListOrder.toAppListRanking(
                    usage = AppListUsage(
                        launchCountsByKey = state.launchCountsByResolvedKey(launchCounts = launchCounts.records),
                        rankFoldersByUse = rankFoldersByUse
                    )
                )
                state.copy(
                    groups = state.groups.withAppListOrder(ranking = ranking),
                    readiness = orderedReadiness
                )
            }
        }
    }

    private fun HomeApps?.toReadiness(): LaunchableReadiness = when (this) {
        null -> LaunchableReadiness.Loading
        is HomeApps.LastKnown -> LaunchableReadiness.LastKnownHomeReady
        is HomeApps.Live -> LaunchableReadiness.HomeReady
    }

    private suspend fun resolve(
        appState: AppState,
        customizations: LaunchableCustomizations,
        settings: Settings,
        iconAppearance: IconAppearance,
        appListSources: AppListSources
    ): UnorderedLaunchableState {
        val homeApps: HomeApps? = appState.homeApps
        val apps: List<App> = homeApps?.apps.orEmpty()
        val isLastKnown: Boolean = homeApps is HomeApps.LastKnown
        val profilesByUser: Map<UserHandle, ProfileInfo> = appState.profiles.associateBy { profile -> profile.user }
        val aliasSwapResolutions: Map<String, String> = ActivityAliasSwaps(apps = apps).resolutionsFor(
            storedKeys = customizations.keys + appListSources.folderAppList.memberKeys
        )
        val resolvedCustomizations: List<LaunchableCustomization> =
            customizations.customizations.withActivityAliasSwapResolvedKeys(resolutions = aliasSwapResolutions)
        val resolvedIcons: LaunchableIcons = iconRepository.resolveLaunchableIcons(
            choices = resolvedCustomizations.toCustomIconChoices(
                packCustomIcons = customizations.packCustomIcons.withActivityAliasSwapResolvedKeys(resolutions = aliasSwapResolutions),
                currentIconPackPackageName = settings.iconPack
            )
        )
        val names: LaunchableNames = resolvedCustomizations.toLaunchableNames()
        val hiddenKeys: Set<String> = resolvedCustomizations.toHiddenKeys()
        val packageRepresentativeNames: Map<AppProfile, String> = apps.packageRepresentativeNames()
        // One read of the selected pack's icons, instead of one per App.
        val packIcons: Map<String, Icon> = settings.iconPack
            ?.let { packPackageName -> iconRepository.getAppIcons(packPackageName = packPackageName, apps = apps) }
            .orEmpty()
        // Auto-fill reads the packs' icons in one pass for the Apps the selected pack leaves out, under Icons only,
        // so it never colours a dot while Dots hides its switch.
        val autoFilledIcons: Map<String, Icon> = settings.iconPack
            ?.takeIf { settings.autoFill && settings.iconStyle == IconStyle.ICONS }
            ?.let { packPackageName ->
                val uncoveredApps: List<App> = apps.filter { app -> app.key !in packIcons }
                if (uncoveredApps.isEmpty()) {
                    emptyMap()
                } else {
                    iconRepository.getAutoFilledAppIcons(currentPackPackageName = packPackageName, apps = uncoveredApps)
                }
            }
            .orEmpty()
        val listedLaunchables: List<Launchable> = apps
            .map { app ->
                app.resolve(
                    names = names,
                    icons = resolvedIcons,
                    packIcons = packIcons,
                    autoFilledIcons = autoFilledIcons,
                    iconAppearance = iconAppearance
                )
            } +
            appListSources.standaloneShortcuts.launchables.mapNotNull { shortcut ->
                profilesByUser[shortcut.profile]?.let { profile ->
                    shortcut.resolve(
                        names = names,
                        icons = resolvedIcons,
                        profileInfo = profile,
                        representedNames = packageRepresentativeNames,
                        iconAppearance = iconAppearance
                    )
                }
            }
        val resolvedLaunchables: List<Launchable> = listedLaunchables
            .filterNot { launchable ->
                appState.privateSpaceStatus.isLocked &&
                    launchable.isPrivateIn(privateSpace = appState.privateSpaceStatus.profile)
            }
        val resolvedBuiltinGroup: LaunchableGroup.Builtin = LaunchableGroup.Builtin(
            items = builtinGroup.items.map { item ->
                item.resolve(
                    names = names,
                    icons = resolvedIcons,
                    packIcons = packIcons,
                    iconAppearance = iconAppearance
                )
            }
        )
        val folders: List<Folder> = appListSources.folderAppList.records.resolveFolders(
            names = names,
            icons = resolvedIcons,
            iconAppearance = iconAppearance
        )
        val resolvedMemberKeys: Set<String> = appListSources.folderAppList.memberKeys
            .map { memberKey -> aliasSwapResolutions[memberKey] ?: memberKey }
            .toSet()
        val appListLaunchables: List<Launchable> = resolvedLaunchables
            .filterNot { launchable -> launchable.key in resolvedMemberKeys } + folders
        // A Last-known state builds the same App List groups as the live one, except that its Unlocked Private
        // Space group waits for the live Apps; the picker groups always wait for them.
        val groups: List<LaunchableGroup> = appListLaunchables
            .toLaunchableGroups(
                builtinGroup = resolvedBuiltinGroup,
                privateSpaceStatus = appState.privateSpaceStatus,
                locale = appState.locale
            )
            .let { builtGroups -> if (isLastKnown) builtGroups.withoutUnlockedPrivateSpace() else builtGroups }
        val pickerGroups: List<LaunchableGroup.Listed> = if (isLastKnown) {
            emptyList()
        } else {
            (resolvedLaunchables + folders)
                .toLaunchableGroups(
                    builtinGroup = resolvedBuiltinGroup,
                    privateSpaceStatus = appState.privateSpaceStatus,
                    locale = appState.locale
                )
                .toPickerGroups()
        }
        val resolvedState: LaunchableState = LaunchableState(
            groups = groups,
            // Folder members stay reachable through their Folder, pickers and the Favorites.
            launchables = resolvedLaunchables + resolvedBuiltinGroup.items + folders,
            readiness = homeApps.toReadiness(),
            keptKeys = appState.privateSpaceStatus.keptKeys,
            retainedKeys = appListSources.standaloneShortcuts.unresolvedKeys.filterTo(mutableSetOf()) { key ->
                ShortcutKey.parse(key)?.profile?.let { profile -> profile in profilesByUser } == true
            },
            hiddenKeys = hiddenKeys,
            profileUsers = profilesByUser.keys,
            pickerGroups = pickerGroups
        )
        return UnorderedLaunchableState(
            state = resolvedState,
            appListOrder = settings.appListOrder,
            rankFoldersByUse = settings.rankFoldersByUse
        )
    }

    private fun Launchable.resolve(
        names: LaunchableNames,
        icons: LaunchableIcons,
        packIcons: Map<String, Icon>,
        iconAppearance: IconAppearance,
        autoFilledIcons: Map<String, Icon> = emptyMap()
    ): Launchable {
        val name: String = resolveName(names)
        val icon: Icon = if (this is App) {
            resolveIcon(icons = icons, packIcons = packIcons, autoFilledIcons = autoFilledIcons, iconAppearance = iconAppearance)
        } else {
            defaultIcon
        }
        return if (this is App) {
            copy(name = name, icon = icon, badgedLabel = badgedLabel(name = name))
        } else {
            withCustomization(LaunchableAppearance(name = name, icon = icon))
        }
    }

    private fun App.resolveIcon(
        icons: LaunchableIcons,
        packIcons: Map<String, Icon>,
        autoFilledIcons: Map<String, Icon>,
        iconAppearance: IconAppearance
    ): Icon {
        val customIcon: Icon? = icons.resolveCustomIcon(key = key, profile = profileInfo)
        return (customIcon ?: packIcons[key] ?: autoFilledIcons[key] ?: defaultIcon).shapedFor(iconAppearance = iconAppearance)
    }

    private fun ShortcutLaunchable.resolve(
        names: LaunchableNames,
        icons: LaunchableIcons,
        profileInfo: ProfileInfo,
        representedNames: Map<AppProfile, String>,
        iconAppearance: IconAppearance
    ): ShortcutLaunchable {
        val labelledShortcut: ShortcutLaunchable = withRepresentedName(representedNames = representedNames)
        val name: String = labelledShortcut.resolveName(names)
        val customIcon: Icon? = icons.resolveCustomIcon(key = key, profile = profileInfo)
        return labelledShortcut
            .withResolvedIcon(
                profileInfo = profileInfo,
                iconAppearance = iconAppearance,
                customIcon = customIcon
            )
            .copy(name = name, badgedLabel = resolveBadgedLabel(name = name, profileInfo = profileInfo))
    }

    /** A Shortcut placeholder falls back to its Package representative's label instead of the package name. */
    private fun ShortcutLaunchable.withRepresentedName(representedNames: Map<AppProfile, String>): ShortcutLaunchable {
        if (!isPlaceholder) {
            return this
        }
        val representedName: String = representedNames[AppProfile(packageName = packageName, profile = profile)] ?: return this
        return copy(shortLabel = representedName, longLabel = representedName, defaultName = representedName)
    }

    private fun App.badgedLabel(name: String): String = resolveBadgedLabel(
        name = name,
        profileInfo = profileInfo,
        badgedDefaultName = badgedLabel.takeIf { name == defaultName }
    )

    private fun resolveBadgedLabel(name: String, profileInfo: ProfileInfo, badgedDefaultName: String? = null): String = when {
        profileInfo.kind.isPersonal -> name
        badgedDefaultName != null -> badgedDefaultName
        else -> profileSource.badgedLabel(label = name, user = profileInfo.user)
    }
}

/**
 * Projects each state's Recently installed section at the instant of every Clock source reading
 * (each minute tick, time and timezone change) while [isShown] is true, so an App expires at the
 * first reading past its window, even after deep sleep or a wall-clock jump, without an unrelated
 * state change. A state is left without a section while [isShown] is false.
 */
internal fun Flow<LaunchableState>.withRecentlyInstalled(isShown: Flow<Boolean>, clockSource: IClockSource): Flow<LaunchableState> =
    combine(this, isShown, clockSource.readings) { state, shown, reading ->
        if (shown) {
            state.copy(recentlyInstalled = state.recentlyInstalledSection(nowEpochMs = reading.instant.toEpochMilli()))
        } else {
            state
        }
    }

/**
 * [this] without an Unlocked Private Space group, so a Last-known state never shows the empty
 * group the live Apps fill once they land.
 */
private fun List<LaunchableGroup>.withoutUnlockedPrivateSpace(): List<LaunchableGroup> =
    filterNot { group -> group is LaunchableGroup.PrivateSpace.Unlocked }

/**
 * Applies [ranking] to the items of each Initial group and of the Unlocked Private Space
 * group, highest first. [AppListRanking.Alphabetical] returns [this] untouched: the Initial
 * groups already hold the grouped order, and the Unlocked Private Space group its A-Z order.
 */
internal fun List<LaunchableGroup>.withAppListOrder(ranking: AppListRanking): List<LaunchableGroup> = when (ranking) {
    AppListRanking.Alphabetical -> this

    is AppListRanking.MostUsed -> orderedByUse(usage = ranking.usage) { records ->
        records.combinedLaunchCount().toDouble()
    }

    is AppListRanking.RecentlyUsed -> orderedByUse(usage = ranking.usage) { records ->
        records.combinedRecentUseRank()
    }
}

/** A copy of [this] with each Initial group's and the Unlocked Private Space group's items ranked by use. */
private fun List<LaunchableGroup>.orderedByUse(
    usage: AppListUsage,
    rankingValue: (List<LaunchCountRecord>) -> Double
): List<LaunchableGroup> = map { group ->
    when (group) {
        is LaunchableGroup.InitialGroup, is LaunchableGroup.PrivateSpace.Unlocked ->
            group.withRankedItems(usage = usage, rankingValue = rankingValue)

        else -> group
    }
}

/** A copy of [this] holding its items ranked by use. */
private fun LaunchableGroup.Listed.withRankedItems(
    usage: AppListUsage,
    rankingValue: (List<LaunchCountRecord>) -> Double
): LaunchableGroup.Listed = withItems(items = items.rankedByUsage(usage = usage, rankingValue = rankingValue))

/**
 * Ranks the Launchables by [rankingValue], highest first, with A-Z ties. While
 * [AppListUsage.rankFoldersByUse] is off, Folders stay last in their current order instead
 * of taking part.
 */
private fun List<Launchable>.rankedByUsage(usage: AppListUsage, rankingValue: (List<LaunchCountRecord>) -> Double): List<Launchable> {
    val rankableItems: List<Launchable>
    val lastItems: List<Launchable>
    if (usage.rankFoldersByUse) {
        rankableItems = this
        lastItems = emptyList()
    } else {
        val (folders, others) = partition { launchable -> launchable is Folder }
        rankableItems = others
        lastItems = folders
    }
    return rankableItems.sortedWith(
        compareByDescending<Launchable> { launchable ->
            rankingValue(usage.launchCountsByKey[launchable.key].orEmpty())
        }
            .then(launchableNameOrder)
    ) + lastItems
}

/** Whether this Launchable belongs to [privateSpace]: a private App or a Shortcut its Profile publishes. */
internal fun Launchable.isPrivateIn(privateSpace: ProfileInfo?): Boolean =
    isPrivateApp || (this is ShortcutLaunchable && profile == privateSpace?.user)
