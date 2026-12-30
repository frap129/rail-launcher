package core.ui.widgets

import core.data.launchables.LaunchableState
import core.data.prefs.HeaderSettings
import core.data.prefs.TapAction

/** Resolves the stored Tap actions into what each Header line opens and what the settings screen shows. */
interface IHeaderTapTargetResolver {
    /** Rewrites a formatted Header's tap targets from [settings]. */
    fun applyTo(header: HeaderModel, settings: HeaderSettings, launchableState: LaunchableState, atEpochMillis: Long): HeaderModel

    /**
     * Resolves a stored Tap action for display: a fixed choice the Header does not offer falls
     * back to the system default, and a Launchable that no longer exists or is in a Locked
     * Profile falls back once Launchables have loaded.
     */
    fun resolveSetting(setting: TapAction, launchableState: LaunchableState): TapAction
}
