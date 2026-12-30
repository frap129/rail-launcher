package core.ui.widgets

import core.data.folders.Folder
import core.data.launchables.LaunchableReadiness
import core.data.launchables.LaunchableState
import core.data.launchables.model.RailLaunchable
import core.data.testing.TEST_SDK
import core.data.testing.createLaunchableState
import core.data.testing.createLoadedLaunchableState
import core.data.testing.createRailLaunchable
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(manifest = Config.NONE, sdk = [TEST_SDK])
class TapActionPickerStateTest {
    private val inputApp: RailLaunchable = createRailLaunchable(name = "Maps")
    private val inputFolder: Folder = Folder(folderId = 1L)
    private val inputState: LaunchableState = createLoadedLaunchableState(
        launchables = listOf(inputApp),
        folders = listOf(inputFolder)
    )

    @Test
    fun `builds a loaded picker state from the Launchables its owner offers`() {
        val actualState: TapActionPickerState<Unit> = createTapActionPickerState(
            target = Unit,
            state = inputState,
            query = "",
            offers = { launchable -> launchable == inputApp || launchable == inputFolder }
        )

        assertTrue(actualState.isLoaded)
        assertEquals(listOf(inputApp.name, inputFolder.name), actualState.launchables.map { row -> row.name })
        assertEquals(inputApp.key, actualState.launchables.first().action.key)
    }

    @Test
    fun `filters the offered Launchables by query`() {
        val actualState: TapActionPickerState<Unit> = createTapActionPickerState(
            target = Unit,
            state = inputState,
            query = "map",
            offers = { launchable -> launchable == inputApp || launchable == inputFolder }
        )

        assertEquals("map", actualState.query)
        assertEquals(listOf(inputApp.name), actualState.launchables.map { row -> row.name })
    }

    @Test
    fun `builds a loading picker state before Launchables load`() {
        val inputLoadingState: LaunchableState = createLaunchableState(groups = emptyList(), readiness = LaunchableReadiness.Loading)
        val actualState: TapActionPickerState<Unit> = createTapActionPickerState(
            target = Unit,
            state = inputLoadingState,
            query = "",
            offers = { true }
        )

        assertFalse(actualState.isLoaded)
        assertTrue(actualState.launchables.isEmpty())
    }
}
