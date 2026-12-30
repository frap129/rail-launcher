package core.ui.widgets

import app.cash.turbine.test
import core.data.apps.model.App
import core.data.launchables.LaunchableState
import core.data.testing.TEST_SDK
import core.data.testing.createApp
import core.data.testing.createLoadedLaunchableState
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(manifest = Config.NONE, sdk = [TEST_SDK])
class TapActionPickerStateHolderTest {
    private val inputApp: App = createApp(name = "Maps", packageName = "com.example.maps")
    private val inputOtherApp: App = createApp(name = "Mail", packageName = "com.example.mail")
    private val inputState: MutableStateFlow<LaunchableState> = MutableStateFlow(
        createLoadedLaunchableState(launchables = listOf(inputApp, inputOtherApp))
    )

    @Test
    fun `opens with the offered Launchables filters by query and closes`() = runTest {
        val holder: TapActionPickerStateHolder<String> = TapActionPickerStateHolder(
            launchableState = inputState,
            offers = { launchable -> launchable == inputApp },
            scope = backgroundScope
        )

        holder.state.test {
            assertNull(awaitItem())
            holder.open(target = "time")
            val actualOpened: TapActionPickerState<String> = awaitItem() ?: error("Expected an open picker")
            assertEquals("time", actualOpened.target)
            assertEquals(listOf("Maps"), actualOpened.launchables.map { launchable -> launchable.name })
            holder.setQuery("ma")
            val actualFiltered: TapActionPickerState<String> = awaitItem() ?: error("Expected an open picker")
            assertEquals("ma", actualFiltered.query)
            assertEquals(listOf("Maps"), actualFiltered.launchables.map { launchable -> launchable.name })
            holder.close()
            assertNull(awaitItem())
            holder.open(target = "date")
            val actualReopened: TapActionPickerState<String> = awaitItem() ?: error("Expected an open picker")
            assertEquals("date", actualReopened.target)
            assertEquals("", actualReopened.query)
            cancelAndIgnoreRemainingEvents()
        }
    }
}
