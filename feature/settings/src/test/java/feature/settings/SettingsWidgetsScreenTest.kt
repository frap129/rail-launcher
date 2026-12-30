package feature.settings

import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.ComposeContentTestRule
import androidx.compose.ui.test.junit4.StateRestorationTester
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import core.data.calendar.ICalendarPermissionGate
import core.data.testing.MainDispatcherRule
import core.data.testing.TEST_CLOCK_READING_INSTANT
import core.data.testing.TEST_SDK
import core.data.testing.WidgetAreaRepositoryState
import core.data.testing.appWidgetPlace
import core.data.testing.createClockReading
import core.data.testing.createClockSourceMock
import core.data.testing.createWidgetAreaRepositoryMock
import core.data.testing.headerPlace
import core.data.time.ClockReading
import core.data.time.IClockSource
import core.data.widgets.WidgetPlace
import core.ui.R as CoreUiR
import core.ui.composables.getString
import core.ui.testing.KoinRule
import core.ui.testing.createResolvedAppearance
import core.ui.theme.LocalResolvedAppearance
import core.ui.widgets.IAppWidgetViewCache
import io.mockk.mockk
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableSharedFlow
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.koin.dsl.module
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

private const val APP_WIDGET_COUNT: Int = 10
private const val MEDIA_SECTION_INDEX: Int = 27
private const val MEDIA_SECTION: String = "media"

private val inputPlaces: List<WidgetPlace> = listOf(headerPlace) + List(APP_WIDGET_COUNT) { index ->
    appWidgetPlace(placeId = index + 2L, widgetId = index + 2L, appWidgetId = index + 10)
}

@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [TEST_SDK])
class SettingsWidgetsScreenTest {
    @get:Rule
    val mainDispatcherRule: MainDispatcherRule = MainDispatcherRule()

    @get:Rule
    val composeRule: ComposeContentTestRule = createComposeRule()

    @get:Rule
    val koinRule: KoinRule = KoinRule(
        listOf(
            module {
                single<IAppWidgetViewCache> { mockk(relaxed = true) }
                single<ICalendarPermissionGate> { mockk(relaxed = true) }
            }
        )
    )

    private val restorationTester: StateRestorationTester = StateRestorationTester(composeRule)

    @Test
    @Config(sdk = [TEST_SDK], qualifiers = "w640dp-h360dp-land-mdpi")
    fun `restores the Media Player section after process recreation with fresh settings loading later`() {
        val inputRestoration = RestorableWidgetsContent()
        composeRule.waitForIdle()
        assertEquals(MEDIA_SECTION_INDEX, inputRestoration.listState.firstVisibleItemIndex)
        assertEquals(0, inputRestoration.listState.firstVisibleItemScrollOffset)
        composeRule.onNodeWithText(getString(CoreUiR.string.media_player)).assertIsDisplayed()

        inputRestoration.restoreWithFreshViewModelLoadingLater()

        assertEquals(MEDIA_SECTION_INDEX, inputRestoration.listState.firstVisibleItemIndex)
        assertEquals(0, inputRestoration.listState.firstVisibleItemScrollOffset)
        composeRule.onNodeWithText(getString(CoreUiR.string.media_player)).assertIsDisplayed()
    }

    @Test
    @Config(sdk = [TEST_SDK], qualifiers = "w640dp-h360dp-land-mdpi")
    fun `does not scroll back to the Media Player section after the user scrolls away and the screen rotates`() {
        val inputRestoration = RestorableWidgetsContent()
        composeRule.waitForIdle()
        assertEquals(MEDIA_SECTION_INDEX, inputRestoration.listState.firstVisibleItemIndex)

        composeRule.scrollSettingsListTo(listState = inputRestoration.listState, index = 0)
        inputRestoration.restore()

        assertEquals(0, inputRestoration.listState.firstVisibleItemIndex)
        assertEquals(0, inputRestoration.listState.firstVisibleItemScrollOffset)
    }

    private inner class RestorableWidgetsContent {
        private var currentViewModel: WidgetSettingsViewModel = createWidgetsViewModel()
        private val restoration: RestorableSettingsList = RestorableSettingsList(restorationTester, composeRule) { listState ->
            WidgetsScreenTestContent(viewModel = currentViewModel, listState = listState)
        }
        val listState: LazyListState get() = restoration.listState

        fun restore() = restoration.restore()

        fun restoreWithFreshViewModelLoadingLater() {
            val freshClockReadings: MutableSharedFlow<ClockReading> = MutableSharedFlow(extraBufferCapacity = 1)
            currentViewModel = createWidgetsViewModel(
                mockClockSource = createClockSourceMock(readings = freshClockReadings, now = { TEST_CLOCK_READING_INSTANT })
            )
            restore()
            composeRule.runOnIdle { freshClockReadings.tryEmit(createClockReading(instant = TEST_CLOCK_READING_INSTANT)) }
            composeRule.waitUntil {
                composeRule.onAllNodes(hasText(getString(CoreUiR.string.media_player))).fetchSemanticsNodes().isNotEmpty()
            }
        }
    }

    @Composable
    private fun WidgetsScreenTestContent(viewModel: WidgetSettingsViewModel, listState: LazyListState) {
        CompositionLocalProvider(LocalResolvedAppearance provides createResolvedAppearance()) {
            SettingsWidgetsScreen(
                section = MEDIA_SECTION,
                onAddWidget = {},
                viewModel = viewModel,
                listState = listState
            )
        }
    }

    private fun createWidgetsViewModel(
        mockClockSource: IClockSource = createClockSourceMock(createClockReading(TEST_CLOCK_READING_INSTANT))
    ): WidgetSettingsViewModel = createWidgetSettingsViewModel(
        mockAreaRepository = createWidgetAreaRepositoryMock(
            WidgetAreaRepositoryState(initialPlacesByOwner = mapOf(null to inputPlaces))
        ),
        mockClockSource = mockClockSource
    )
}
