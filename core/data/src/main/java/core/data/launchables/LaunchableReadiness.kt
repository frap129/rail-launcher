package core.data.launchables

/**
 * How far the Launchable State has resolved. [LastKnownHomeReady] resolves only Home's
 * Favorites, Folders and Pop-ups from the Last-known App list; its App List groups and picker
 * groups are empty, so it never drives the App List, Rail groups, stale-key cleanup or App
 * Widget reconciliation. [HomeReady] means the live App load did, so Home resolves its
 * Favorites with Launchable customizations, Folder membership and Private Space rules;
 * [AppListReady] also has the Launch counts that order the App List groups.
 *
 * [canShowAppList] is the gate for the Rail items, the App List and Scrolling UI state and the
 * Search UI state. The Rail index lookup still resolves against the full groups, so a release
 * before the App List can be shown is held until it can be.
 */
enum class LaunchableReadiness {
    Loading,
    LastKnownHomeReady,
    HomeReady,
    AppListReady;

    /** Whether Home's Launchables can be resolved. */
    val isHomeReady: Boolean get() = this != Loading

    /** Whether the App List groups are complete and ordered. */
    val isAppListReady: Boolean get() = this == AppListReady

    /** Whether the Rail items, App List and Search UI states may show the App List groups; for now only [AppListReady]. */
    val canShowAppList: Boolean get() = isAppListReady

    /** Whether the Launchables came from the live App load, the only source the App List may show. */
    val isLive: Boolean get() = this == HomeReady || this == AppListReady
}
