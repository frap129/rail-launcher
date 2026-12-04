package core.ui.model.data

import app.cash.turbine.test
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class LauncherSystemBarsTest {
    @Test
    fun `reports whether Home or the App List is shown`() {
        val launcherSystemBars: LauncherSystemBars = LauncherSystemBars()
        val actualInitial: Boolean = launcherSystemBars.isHomeOrAppListShown.value

        launcherSystemBars.setHomeOrAppListShown(isHomeOrAppListShown = true)
        val actualShown: Boolean = launcherSystemBars.isHomeOrAppListShown.value
        launcherSystemBars.setHomeOrAppListShown(isHomeOrAppListShown = false)
        val actualHidden: Boolean = launcherSystemBars.isHomeOrAppListShown.value

        assertFalse(actualInitial)
        assertTrue(actualShown)
        assertFalse(actualHidden)
    }

    @Test
    fun `reports whether the App List or Search is dimmed`() {
        val launcherSystemBars: LauncherSystemBars = LauncherSystemBars()
        val actualInitial: Boolean = launcherSystemBars.isDimmedSurfaceShown.value

        launcherSystemBars.setDimmedSurfaceShown(isDimmedSurfaceShown = true)
        val actualShown: Boolean = launcherSystemBars.isDimmedSurfaceShown.value
        launcherSystemBars.setDimmedSurfaceShown(isDimmedSurfaceShown = false)
        val actualHidden: Boolean = launcherSystemBars.isDimmedSurfaceShown.value

        assertFalse(actualInitial)
        assertTrue(actualShown)
        assertFalse(actualHidden)
    }

    @Test
    fun `reveals the status bar when asked`() = runTest {
        val launcherSystemBars: LauncherSystemBars = LauncherSystemBars()

        launcherSystemBars.statusBarReveals.test {
            launcherSystemBars.revealStatusBar()

            awaitItem()
        }
    }
}
