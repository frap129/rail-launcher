package core.ui.model.data

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class StatusBarVisibilityTest {
    @Test
    fun `hides the status bar on Home and the App List while the setting is on`() {
        val actualHideStatusBar: Boolean = shouldHideStatusBar(
            hideStatusBar = true,
            isLauncherShown = true,
            isHomeOrAppListShown = true
        )
        assertTrue(actualHideStatusBar)
    }

    @Test
    fun `keeps the status bar while the Hide status bar setting is off`() {
        val actualHideStatusBar: Boolean = shouldHideStatusBar(
            hideStatusBar = false,
            isLauncherShown = true,
            isHomeOrAppListShown = true
        )
        assertFalse(actualHideStatusBar)
    }

    @Test
    fun `keeps the status bar outside the launcher`() {
        val actualHideStatusBar: Boolean = shouldHideStatusBar(
            hideStatusBar = true,
            isLauncherShown = false,
            isHomeOrAppListShown = true
        )
        assertFalse(actualHideStatusBar)
    }

    @Test
    fun `keeps the status bar while Search or a Pop-up covers Home or the App List`() {
        val actualHideStatusBar: Boolean = shouldHideStatusBar(
            hideStatusBar = true,
            isLauncherShown = true,
            isHomeOrAppListShown = false
        )
        assertFalse(actualHideStatusBar)
    }

    @Test
    fun `keeps the status bar hidden while the agenda sheet is open and disables the hold reveal`() {
        val actualIsStatusBarHidden: Boolean = shouldHideStatusBar(
            hideStatusBar = true,
            isLauncherShown = true,
            isHomeOrAppListShown = true
        )
        val actualIsRevealEnabled: Boolean = isStatusBarRevealEnabled(
            hideStatusBar = true,
            isHomeOrAppListShown = true,
            isAgendaOpen = true,
            isRailScrubbing = false
        )
        assertTrue(actualIsStatusBarHidden)
        assertFalse(actualIsRevealEnabled)
    }

    @Test
    fun `enables the hold reveal with the status bar hidden on Home and the App List`() {
        val actualIsRevealEnabled: Boolean = isStatusBarRevealEnabled(
            hideStatusBar = true,
            isHomeOrAppListShown = true,
            isAgendaOpen = false,
            isRailScrubbing = false
        )
        assertTrue(actualIsRevealEnabled)
    }

    @Test
    fun `disables the hold reveal while the status bar is shown`() {
        val actualIsRevealEnabled: Boolean = isStatusBarRevealEnabled(
            hideStatusBar = false,
            isHomeOrAppListShown = true,
            isAgendaOpen = false,
            isRailScrubbing = false
        )
        assertFalse(actualIsRevealEnabled)
    }

    @Test
    fun `disables the hold reveal while Home and the App List are not shown`() {
        val actualIsRevealEnabled: Boolean = isStatusBarRevealEnabled(
            hideStatusBar = true,
            isHomeOrAppListShown = false,
            isAgendaOpen = false,
            isRailScrubbing = false
        )
        assertFalse(actualIsRevealEnabled)
    }

    @Test
    fun `disables the hold reveal while a Rail scrub is in progress`() {
        val actualIsRevealEnabled: Boolean = isStatusBarRevealEnabled(
            hideStatusBar = true,
            isHomeOrAppListShown = true,
            isAgendaOpen = false,
            isRailScrubbing = true
        )
        assertFalse(actualIsRevealEnabled)
    }
}
