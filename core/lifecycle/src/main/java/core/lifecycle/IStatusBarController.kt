package core.lifecycle

/**
 * Owns the launcher's status bar visibility: the stored Hide status bar setting, whether the
 * launcher shows Home or the App List, and the brief reveals a hold asks for.
 */
interface IStatusBarController {
    /** Starts following the stored Hide status bar setting and the launcher's system bar state. */
    fun start()

    /** Records whether the launcher destination is shown, since only the launcher hides the status bar. */
    fun setLauncherShown(isLauncherShown: Boolean)

    /** Applies the system bar icon tone, and keeps it for the next reveal of a hidden status bar. */
    fun setDarkIcons(useDarkIcons: Boolean)

    /** Re-applies the visibility after a configuration change or a window focus change. */
    fun applyVisibility()
}
