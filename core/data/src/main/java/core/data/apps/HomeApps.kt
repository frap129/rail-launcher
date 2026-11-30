package core.data.apps

import core.data.apps.model.App

/**
 * The Apps Home resolves its Favorites and builds the App List groups from: the Last-known App
 * list until the live LauncherApps load finishes, then that live load.
 *
 * The variant is the only distinction a consumer needs: [LastKnown] resolves Home's Favorites,
 * Folders and Pop-ups and builds the App List groups for the Last-known App List readiness stage,
 * while its picker groups stay empty; [Live] drives every group and the live-only consumers,
 * stale-key cleanup and App Widget reconciliation.
 */
sealed interface HomeApps {
    val apps: List<App>

    /** The live LauncherApps load. */
    data class Live(override val apps: List<App>) : HomeApps

    /** The Last-known App list stored after the previous live load. */
    data class LastKnown(override val apps: List<App>) : HomeApps
}
