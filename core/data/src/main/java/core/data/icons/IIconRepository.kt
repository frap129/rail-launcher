package core.data.icons

import android.content.ComponentName
import core.data.apps.model.App
import core.data.icons.model.CustomIcon
import core.data.icons.model.Icon
import core.data.icons.model.IconPack
import core.data.icons.model.IconPackCategory
import core.data.launchables.model.Launchable
import core.data.profiles.ProfileInfo
import kotlinx.coroutines.flow.Flow

interface IIconRepository {
    /**
     * The installed Icon packs, emitting after every re-read even when the set is unchanged, so
     * Launchable resolution and the Icon picker react to pack updates.
     */
    val iconPacks: Flow<Set<IconPack>>

    /**
     * The Icon packs installed on this device right now, read from the system instead of the
     * [iconPacks] flow, which starts with the System pack before its first read.
     */
    suspend fun getInstalledIconPacks(): Set<IconPack>

    suspend fun getIcon(packPackageName: String, componentName: ComponentName, profile: ProfileInfo): Icon

    /**
     * The pack icons [packPackageName] provides for [apps], keyed by App key, in one read of the
     * pack's cached icons regardless of the number of Apps. An App the pack does not map is
     * absent, so its default icon applies; every mapped icon is badged for the App's Profile and
     * left unshaped, as Launchable resolution draws it in the Icon appearance.
     */
    suspend fun getAppIcons(packPackageName: String, apps: List<App>): Map<String, Icon>

    /**
     * The Auto-fill icon for each of [apps]: the best Suggested icon an installed Icon pack maps to
     * the App's component or package, keyed by App key, read only from the cached icons the packs
     * map to the Apps' packages. A package-level match in [currentPackPackageName] fills before
     * another pack's match, and that pack's exact-component icon never fills. An App no pack maps is
     * absent (a name-similar icon never fills), so its system icon applies; covered Apps are the
     * caller's to leave out, and a Custom icon still draws ahead of the returned icon. Each icon is
     * badged for its App's Profile and left unshaped, as Launchable resolution draws it.
     */
    suspend fun getAutoFilledAppIcons(currentPackPackageName: String, apps: List<App>): Map<String, Icon>

    /**
     * The Custom icons among [customIcons] that are still available, unshaped and unbadged: pack
     * Custom icons in one read per Icon pack, gallery Custom icons by their stored image.
     */
    suspend fun getAvailableCustomIcons(customIcons: Set<CustomIcon>): Set<CustomIcon>

    /** The categories [packPackageName] lists, in pack order; a pack without headings has one untitled category. */
    suspend fun getPackCategories(packPackageName: String): List<IconPackCategory>

    /** The likely icons for [launchable]: an App's Original icon first, then its ranked suggestions once every installed Icon pack is read. */
    fun getSuggestedIcons(launchable: Launchable): Flow<List<Icon>>
}
