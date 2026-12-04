package core.lifecycle

import android.view.Window
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat

class IWindowStatusBarImpl(private val window: Window, private val insetsController: WindowInsetsControllerCompat) : IWindowStatusBar {

    override fun showStatusBar() {
        insetsController.show(WindowInsetsCompat.Type.statusBars())
    }

    override fun hideStatusBar() {
        insetsController.hide(WindowInsetsCompat.Type.statusBars())
    }

    override fun showTransientBarsOnSwipe() {
        insetsController.systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
    }

    override fun setDarkIcons(useDarkIcons: Boolean) {
        // SystemBarStyle.auto turns the navigation bar contrast scrim back on whenever
        // edge-to-edge setup re-runs; the launcher must keep showing the wallpaper.
        window.isNavigationBarContrastEnforced = false
        insetsController.isAppearanceLightStatusBars = useDarkIcons
        insetsController.isAppearanceLightNavigationBars = useDarkIcons
    }
}
