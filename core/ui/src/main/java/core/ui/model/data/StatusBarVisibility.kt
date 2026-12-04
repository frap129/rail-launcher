package core.ui.model.data

/**
 * Whether the status bar hides on the shown launcher surface: Home or the App List while the
 * Hide status bar setting is on.
 */
private fun isStatusBarHiddenOnLauncherSurface(hideStatusBar: Boolean, isHomeOrAppListShown: Boolean): Boolean =
    hideStatusBar && isHomeOrAppListShown

/**
 * Whether the window hides the status bar: only while the Hide status bar setting is on, the
 * launcher is shown and Home or the App List is the shown surface with no Pop-up covering it.
 * Search, Settings and every other surface keep the status bar.
 *
 * @param hideStatusBar the stored Hide status bar setting
 * @param isLauncherShown whether the launcher destination is shown
 * @param isHomeOrAppListShown whether Home or the App List is shown with no Pop-up covering it
 */
fun shouldHideStatusBar(hideStatusBar: Boolean, isLauncherShown: Boolean, isHomeOrAppListShown: Boolean): Boolean {
    if (!isLauncherShown) return false
    return isStatusBarHiddenOnLauncherSurface(
        hideStatusBar = hideStatusBar,
        isHomeOrAppListShown = isHomeOrAppListShown
    )
}

/**
 * Whether a held scroll reveals the hidden status bar: only while the status bar is hidden on
 * the launcher surface, no Agenda sheet covers it and a Rail scrub does not own the gesture.
 */
fun isStatusBarRevealEnabled(
    hideStatusBar: Boolean,
    isHomeOrAppListShown: Boolean,
    isAgendaOpen: Boolean,
    isRailScrubbing: Boolean
): Boolean {
    val isHiddenOnLauncherSurface: Boolean = isStatusBarHiddenOnLauncherSurface(
        hideStatusBar = hideStatusBar,
        isHomeOrAppListShown = isHomeOrAppListShown
    )
    return isHiddenOnLauncherSurface && !isAgendaOpen && !isRailScrubbing
}
