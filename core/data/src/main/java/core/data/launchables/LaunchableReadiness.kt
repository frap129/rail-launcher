package core.data.launchables

/**
 * How far the Launchable State has resolved. [LastKnownHomeReady] resolves Home's Launchables
 * from the Last-known App list before the Launch counts that order its App List groups load;
 * the groups are built but may not be shown yet. [LastKnownAppListReady] adds those Launch
 * counts, so the Rail, App List and Search may show the Last-known groups. [HomeReady] means the
 * live App load resolved, so Home resolves its Favorites with Launchable customizations, Folder
 * membership and Private Space rules; [AppListReady] also has the Launch counts that order the
 * live App List groups. Picker groups stay empty for a Last-known state, and stale-key cleanup
 * and App Widget reconciliation require the live [AppListReady].
 *
 * [canShowAppList] is the gate for the Rail items, the App List and Scrolling UI state and the
 * Search UI state. The Rail index lookup resolves against the same groups, so before it is true
 * a Rail event reaches only the Star.
 */
enum class LaunchableReadiness {
    Loading,
    LastKnownHomeReady,
    LastKnownAppListReady,
    HomeReady,
    AppListReady;

    /** Whether Home's Launchables can be resolved. */
    val isHomeReady: Boolean get() = this != Loading

    /** Whether the App List groups are complete and ordered from the live App load. */
    val isAppListReady: Boolean get() = this == AppListReady

    /**
     * Whether the Rail items, App List and Search UI states may show the App List groups; true
     * at [LastKnownAppListReady] and [AppListReady].
     */
    val canShowAppList: Boolean get() = this == LastKnownAppListReady || isAppListReady
}
