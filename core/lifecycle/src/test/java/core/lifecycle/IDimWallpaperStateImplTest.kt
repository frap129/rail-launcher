package core.lifecycle

import app.cash.turbine.test
import core.data.appearance.AppearanceSettings
import core.data.appearance.DimLevel
import core.data.appearance.TextSize
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Test

private class DimWallpaperStateFixture(val state: IDimWallpaperState, val appearanceFixture: AppearanceFixture)

@OptIn(ExperimentalCoroutinesApi::class)
class IDimWallpaperStateImplTest {
    @Test
    fun `follows the Dim level and the dimmed surface`() = runTest {
        val inputSettingsFlow: MutableStateFlow<AppearanceSettings> =
            MutableStateFlow(AppearanceSettings(dimLevel = DimLevel(30)))
        val fixture: DimWallpaperStateFixture = createFixture(settingsFlow = inputSettingsFlow)

        fixture.state.dimWallpaper.test {
            skipItems(count = 1)
            assertEquals(DimWallpaper(dimLevel = DimLevel(30), isDimmedSurfaceShown = false), awaitItem())
            fixture.appearanceFixture.launcherSystemBars.setDimmedSurfaceShown(isDimmedSurfaceShown = true)
            assertEquals(DimWallpaper(dimLevel = DimLevel(30), isDimmedSurfaceShown = true), awaitItem())
            inputSettingsFlow.value = AppearanceSettings(dimLevel = DimLevel(60))
            assertEquals(DimWallpaper(dimLevel = DimLevel(60), isDimmedSurfaceShown = true), awaitItem())
        }
    }

    @Test
    fun `does not emit when an unrelated Appearance setting changes`() = runTest {
        val inputSettingsFlow: MutableStateFlow<AppearanceSettings> =
            MutableStateFlow(AppearanceSettings(dimLevel = DimLevel(30)))
        val fixture: DimWallpaperStateFixture = createFixture(settingsFlow = inputSettingsFlow)

        fixture.state.dimWallpaper.test {
            skipItems(count = 2)
            inputSettingsFlow.value = AppearanceSettings(dimLevel = DimLevel(30), textSize = TextSize(120))
            expectNoEvents()
        }
    }

    private fun TestScope.createFixture(settingsFlow: MutableStateFlow<AppearanceSettings>): DimWallpaperStateFixture {
        val appearanceFixture: AppearanceFixture = createAppearanceFixture(settingsFlow = settingsFlow)
        val state: IDimWallpaperState = IDimWallpaperStateImpl(
            appearanceSettingsRepository = appearanceFixture.mockAppearanceSettingsRepository,
            launcherSystemBars = appearanceFixture.launcherSystemBars,
            coroutineScope = backgroundScope
        )
        return DimWallpaperStateFixture(state = state, appearanceFixture = appearanceFixture)
    }
}
