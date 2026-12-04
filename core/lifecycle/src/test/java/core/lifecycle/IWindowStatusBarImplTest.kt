package core.lifecycle

import android.view.Window
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import io.mockk.mockk
import io.mockk.verify
import org.junit.Test

class IWindowStatusBarImplTest {
    @Test
    fun `shows the status bar transiently when the user swipes from the top edge`() {
        val mockWindow: Window = mockk(relaxed = true)
        val mockInsetsController: WindowInsetsControllerCompat = mockk(relaxed = true)
        val windowStatusBar: IWindowStatusBar = IWindowStatusBarImpl(
            window = mockWindow,
            insetsController = mockInsetsController
        )

        windowStatusBar.showTransientBarsOnSwipe()

        verify {
            mockInsetsController.systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
        }
    }

    @Test
    fun `hides and shows the status bar`() {
        val mockWindow: Window = mockk(relaxed = true)
        val mockInsetsController: WindowInsetsControllerCompat = mockk(relaxed = true)
        val windowStatusBar: IWindowStatusBar = IWindowStatusBarImpl(
            window = mockWindow,
            insetsController = mockInsetsController
        )

        windowStatusBar.hideStatusBar()
        windowStatusBar.showStatusBar()

        verify(exactly = 1) { mockInsetsController.hide(WindowInsetsCompat.Type.statusBars()) }
        verify(exactly = 1) { mockInsetsController.show(WindowInsetsCompat.Type.statusBars()) }
    }

    @Test
    fun `applies the given dark icon tone without the navigation bar contrast scrim`() {
        val mockWindow: Window = mockk(relaxed = true)
        val mockInsetsController: WindowInsetsControllerCompat = mockk(relaxed = true)
        val windowStatusBar: IWindowStatusBar = IWindowStatusBarImpl(
            window = mockWindow,
            insetsController = mockInsetsController
        )

        windowStatusBar.setDarkIcons(useDarkIcons = true)

        verify { mockWindow.isNavigationBarContrastEnforced = false }
        verify { mockInsetsController.isAppearanceLightStatusBars = true }
        verify { mockInsetsController.isAppearanceLightNavigationBars = true }
    }
}
