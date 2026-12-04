package core.lifecycle

/** The window's status bar requests, so the controller can be tested without a window. */
interface IWindowStatusBar {
    fun showStatusBar()

    fun hideStatusBar()

    /** Shows the status bar transiently when the user swipes from the top edge. */
    fun showTransientBarsOnSwipe()

    fun setDarkIcons(useDarkIcons: Boolean)
}
