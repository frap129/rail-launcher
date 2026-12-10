package core.data.prefs

import core.data.icons.model.CustomIcon
import core.data.icons.model.DotColor
import core.data.icons.model.IconAppearance
import core.data.icons.model.IconPack
import core.data.icons.model.IconShape
import core.data.icons.model.IconStyle
import core.data.launchables.model.Launchable
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map

interface IPreferencesRepository {
    /**
     * The Launchable customizations with the Custom icons chosen from an Icon pack, one row per
     * Launchable and Icon pack, emitting one consistent snapshot per change to either.
     */
    val launchableCustomizations: Flow<LaunchableCustomizations>
    val settings: Flow<Settings>

    /** The stored settings with how every icon draws from them, resolved from the same emission. */
    val settingsWithIconAppearance: Flow<SettingsWithIconAppearance>

    /** Whether Home rows show Notification previews. */
    val homeNotificationsEnabled: Flow<Boolean>

    fun setItemName(item: Launchable, name: String)

    /** Removes [item]'s stored name so it uses its default name again. */
    fun resetItemName(item: Launchable)

    /**
     * Stores [icon] as [item]'s Custom icon, keeping its stored name and deleting the image it replaces.
     * A pack icon is stored under the active Icon pack, or the System pack when the System pack is
     * active, keeping every other pack's choice; a gallery icon replaces the stored gallery icon and
     * clears the active Icon pack's choice, keeping every other pack's choice.
     */
    fun setCustomIcon(item: Launchable, icon: CustomIcon)

    /**
     * Removes [item]'s Custom icon for the active Icon pack and its gallery icon, so it uses its normal
     * icon again, deleting its image; choices made under other Icon packs are kept.
     */
    fun resetCustomIcon(item: Launchable)

    /** Removes every Custom icon of every Icon pack, keeping custom names, and deletes every stored image. */
    fun resetCustomIcons()

    /** Hides [item] from the App List, or shows it there again, keeping its name and Custom icon. */
    fun setHidden(item: Launchable, hidden: Boolean)

    /** Removes the stored customizations for [keys]. */
    suspend fun removeLaunchableCustomizations(keys: List<String>)
    fun setIconPack(iconPack: IconPack)

    /** Sets the Icon shape every icon draws in, or the system default to keep each icon's own look. */
    fun setIconShape(iconShape: IconShape)

    /** Sets whether non-adaptive App, Icon pack and Shortcut icons fit onto a tinted plate in the Icon shape. */
    fun setReshapeOldIcons(enabled: Boolean)

    /** Sets the Icon style every icon draws in: the icon itself, or a coloured dot. */
    fun setIconStyle(iconStyle: IconStyle)

    /** Sets how a dot draws its colour: the icon's dominant colour, or the Accent colour. */
    fun setDotColor(dotColor: DotColor)

    /** Sets whether Apps the active Icon pack does not cover fill from the other installed Icon packs. */
    fun setAutoFill(enabled: Boolean)

    /** Sets whether Rail hides a Locked Private Space container. */
    fun setHidePrivateSpaceWhenLocked(hide: Boolean)

    /** Sets which screen edges scrub the Rail. */
    fun setScrubEdges(edges: ScrubEdges)

    /** Sets the screen side where the Rail is drawn. */
    fun setRailSide(side: RailSide)

    /** Sets how the App List orders the Launchables inside each group. */
    fun setAppListOrder(order: AppListOrder)

    /** Sets whether the App List ranks Folders by use instead of keeping them last in their group. */
    fun setRankFoldersByUse(enabled: Boolean)

    /** Sets whether the App List shows the Recently installed section after the Private Space group. */
    fun setShowRecentlyInstalled(enabled: Boolean)

    /** Sets whether the Rail plays its tick haptics while scrubbing. */
    fun setRailHaptics(enabled: Boolean)

    /** Sets whether the Rail draws its marks, keeping the Scrub edges scrubbing it while it is hidden. */
    fun setShowRail(enabled: Boolean)

    /** Sets whether Home shows the Home suggestions below the Favorites. */
    fun setSuggestOftenUsedApps(enabled: Boolean)

    /** Sets whether Home may rotate with the system. */
    fun setRotateHome(enabled: Boolean)

    /** Sets whether Home asks to become the default Home app. */
    fun setDefaultLauncherPromptEnabled(enabled: Boolean)

    /** Stores whether onboarding was skipped or finished so it does not return on later launches or restores. */
    fun setOnboardingCompleted(completed: Boolean)

    /** Sets whether swiping up on Home opens Search. */
    fun setOpenSearchOnSwipeUp(enabled: Boolean)

    /** Sets whether swiping down on Home expands the notification shade. */
    fun setExpandNotificationsOnSwipeDown(enabled: Boolean)

    /** Sets whether Home rows show Notification previews. */
    fun setHomeNotificationsEnabled(enabled: Boolean)

    /** Sets whether App List rows show Notification previews, while Home Notifications is on. */
    fun setShowNotificationsInAppList(enabled: Boolean)

    /** Sets whether double-tapping the Rail, a Rail scrub strip or an empty area of Home, the App List or Search locks the screen. */
    fun setDoubleTapToSleep(enabled: Boolean)

    /** Sets whether pressing Home on Home opens Search. */
    fun setOpenSearchOnHomePress(enabled: Boolean)

    /** Sets whether Search shows Search suggestions before typing. */
    fun setSearchSuggestions(enabled: Boolean)

    /** Sets whether Search shows Hidden apps in its results. */
    fun setSearchShowHiddenApps(enabled: Boolean)

    /** Sets whether Auto-launch opens the only matching Launchable. */
    fun setSearchAutoLaunch(enabled: Boolean)

    /** Sets whether Search anchors its results at the bottom. */
    fun setSearchBottomAnchoredResults(enabled: Boolean)

    /** Sets whether Search shows the Calculator row. */
    fun setSearchCalculatorRow(enabled: Boolean)

    /** Sets whether Search shows the typed-URL and Web search rows. */
    fun setSearchWebRow(enabled: Boolean)

    /** Sets whether Search shows the Play Store row. */
    fun setSearchPlayStoreRow(enabled: Boolean)

    /** Sets whether Search fetches Web suggestions from the Search engine while typing. */
    fun setSearchWebSuggestions(enabled: Boolean)

    /** Sets whether Search shows Contact rows, after their permission is granted. */
    fun setSearchContacts(enabled: Boolean)

    /** Sets the Search engine the Web search row uses, turning Live web suggestions off when none is chosen. */
    fun setSearchEngine(engine: SearchEngine)

    /** Stores [template] and makes it the custom Search engine the Web search row uses. */
    fun setCustomSearchEngineTemplate(template: String)
}

/** How every icon draws from these settings, with the resolved Accent colour. */
val IPreferencesRepository.iconAppearance: Flow<IconAppearance>
    get() = settingsWithIconAppearance.map { resolvedSettings -> resolvedSettings.iconAppearance }.distinctUntilChanged()
