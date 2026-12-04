package core.lifecycle

import core.data.appearance.AppearanceSettings
import core.data.appearance.TextSize
import core.data.testing.createAppearanceSettingsRepositoryMock
import core.ui.model.data.LauncherSystemBars
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

private enum class WindowStatusBarCall { ShowStatusBar, HideStatusBar, ShowTransientBarsOnSwipe, SetDarkIcons }

private class RecordingWindowStatusBar : IWindowStatusBar {
    val calls: MutableList<WindowStatusBarCall> = mutableListOf()
    var actualUseDarkIcons: Boolean? = null

    override fun showStatusBar() {
        calls += WindowStatusBarCall.ShowStatusBar
    }

    override fun hideStatusBar() {
        calls += WindowStatusBarCall.HideStatusBar
    }

    override fun showTransientBarsOnSwipe() {
        calls += WindowStatusBarCall.ShowTransientBarsOnSwipe
    }

    override fun setDarkIcons(useDarkIcons: Boolean) {
        calls += WindowStatusBarCall.SetDarkIcons
        actualUseDarkIcons = useDarkIcons
    }
}

private class StatusBarControllerFixture(
    val controller: IStatusBarController,
    val mockWindowStatusBar: RecordingWindowStatusBar,
    val launcherSystemBars: LauncherSystemBars
)

@OptIn(ExperimentalCoroutinesApi::class)
class IStatusBarControllerImplTest {
    @Test
    fun `hides the status bar on Home and the App List while the setting is on`() = runTest {
        val fixture: StatusBarControllerFixture = createFixture(settings = AppearanceSettings(hideStatusBar = true))
        fixture.controller.start()

        runCurrent()

        assertTrue(fixture.mockWindowStatusBar.calls.contains(WindowStatusBarCall.ShowTransientBarsOnSwipe))
        assertEquals(WindowStatusBarCall.HideStatusBar, fixture.mockWindowStatusBar.calls.last())
    }

    @Test
    fun `shows the status bar when the Hide status bar setting is off`() = runTest {
        val fixture: StatusBarControllerFixture = createFixture(settings = AppearanceSettings(hideStatusBar = false))
        fixture.controller.start()

        runCurrent()

        assertEquals(WindowStatusBarCall.ShowStatusBar, fixture.mockWindowStatusBar.calls.last())
        assertFalse(fixture.mockWindowStatusBar.calls.contains(WindowStatusBarCall.HideStatusBar))
        assertFalse(fixture.mockWindowStatusBar.calls.contains(WindowStatusBarCall.ShowTransientBarsOnSwipe))
    }

    @Test
    fun `shows the status bar outside the launcher`() = runTest {
        val fixture: StatusBarControllerFixture = createFixture(settings = AppearanceSettings(hideStatusBar = true))
        fixture.controller.start()
        runCurrent()

        fixture.controller.setLauncherShown(isLauncherShown = false)

        assertEquals(WindowStatusBarCall.ShowStatusBar, fixture.mockWindowStatusBar.calls.last())
    }

    @Test
    fun `shows the status bar while Search or a Pop-up covers Home or the App List`() = runTest {
        val fixture: StatusBarControllerFixture = createFixture(settings = AppearanceSettings(hideStatusBar = true))
        fixture.controller.start()
        runCurrent()

        fixture.launcherSystemBars.setHomeOrAppListShown(isHomeOrAppListShown = false)
        runCurrent()

        assertEquals(WindowStatusBarCall.ShowStatusBar, fixture.mockWindowStatusBar.calls.last())
    }

    @Test
    fun `reveals the status bar briefly and hides it again`() = runTest {
        val fixture: StatusBarControllerFixture = createFixture(settings = AppearanceSettings(hideStatusBar = true))
        fixture.controller.start()
        runCurrent()
        fixture.mockWindowStatusBar.calls.clear()

        fixture.launcherSystemBars.revealStatusBar()
        runCurrent()

        assertEquals(
            listOf(WindowStatusBarCall.ShowStatusBar, WindowStatusBarCall.SetDarkIcons),
            fixture.mockWindowStatusBar.calls
        )
        advanceTimeBy(2_000)
        runCurrent()
        assertEquals(
            listOf(WindowStatusBarCall.ShowStatusBar, WindowStatusBarCall.SetDarkIcons, WindowStatusBarCall.HideStatusBar),
            fixture.mockWindowStatusBar.calls
        )
    }

    @Test
    fun `keeps the status bar shown after a hold when the surface changes`() = runTest {
        val fixture: StatusBarControllerFixture = createFixture(settings = AppearanceSettings(hideStatusBar = true))
        fixture.controller.start()
        runCurrent()
        fixture.launcherSystemBars.revealStatusBar()
        runCurrent()

        fixture.launcherSystemBars.setHomeOrAppListShown(isHomeOrAppListShown = false)
        runCurrent()
        fixture.mockWindowStatusBar.calls.clear()
        advanceTimeBy(2_000)
        runCurrent()

        assertTrue(fixture.mockWindowStatusBar.calls.isEmpty())
    }

    @Test
    fun `applies the given system bar icon tone while the status bar is hidden`() = runTest {
        val fixture: StatusBarControllerFixture = createFixture(settings = AppearanceSettings(hideStatusBar = true))

        fixture.controller.setDarkIcons(useDarkIcons = true)

        assertEquals(true, fixture.mockWindowStatusBar.actualUseDarkIcons)
        assertEquals(listOf(WindowStatusBarCall.SetDarkIcons), fixture.mockWindowStatusBar.calls)
    }

    @Test
    fun `reapplies the system bar icon tone when a hold reveals the hidden status bar`() = runTest {
        val fixture: StatusBarControllerFixture = createFixture(settings = AppearanceSettings(hideStatusBar = true))
        fixture.controller.start()
        runCurrent()
        fixture.controller.setDarkIcons(useDarkIcons = true)
        fixture.mockWindowStatusBar.calls.clear()

        fixture.launcherSystemBars.revealStatusBar()
        runCurrent()

        assertEquals(listOf(WindowStatusBarCall.ShowStatusBar, WindowStatusBarCall.SetDarkIcons), fixture.mockWindowStatusBar.calls)
        assertEquals(true, fixture.mockWindowStatusBar.actualUseDarkIcons)
    }

    @Test
    fun `keeps a reveal when an unrelated Appearance setting changes`() = runTest {
        val inputSettingsFlow: MutableStateFlow<AppearanceSettings> = MutableStateFlow(AppearanceSettings(hideStatusBar = true))
        val fixture: StatusBarControllerFixture = createFixture(settings = inputSettingsFlow.value, settingsFlow = inputSettingsFlow)
        fixture.controller.start()
        runCurrent()
        fixture.launcherSystemBars.revealStatusBar()
        runCurrent()
        fixture.mockWindowStatusBar.calls.clear()

        inputSettingsFlow.value = AppearanceSettings(hideStatusBar = true, textSize = TextSize(120))
        advanceTimeBy(1_000)
        runCurrent()

        assertTrue(fixture.mockWindowStatusBar.calls.isEmpty())
    }

    private fun TestScope.createFixture(
        settings: AppearanceSettings,
        settingsFlow: MutableStateFlow<AppearanceSettings> = MutableStateFlow(settings)
    ): StatusBarControllerFixture {
        val mockAppearanceSettingsRepository = createAppearanceSettingsRepositoryMock(settings = settings, settingsFlow = settingsFlow)
        val launcherSystemBars: LauncherSystemBars = LauncherSystemBars().apply {
            setHomeOrAppListShown(isHomeOrAppListShown = true)
        }
        val mockWindowStatusBar: RecordingWindowStatusBar = RecordingWindowStatusBar()
        val controller: IStatusBarController = IStatusBarControllerImpl(
            windowStatusBar = mockWindowStatusBar,
            appearanceSettingsRepository = mockAppearanceSettingsRepository,
            launcherSystemBars = launcherSystemBars,
            coroutineScope = backgroundScope
        )
        controller.setLauncherShown(isLauncherShown = true)
        mockWindowStatusBar.calls.clear()
        return StatusBarControllerFixture(
            controller = controller,
            mockWindowStatusBar = mockWindowStatusBar,
            launcherSystemBars = launcherSystemBars
        )
    }
}
