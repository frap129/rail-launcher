package core.ui.widgets

import app.cash.turbine.test
import core.ui.R as CoreUiR
import core.util.EventChannel
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class WidgetFlowActionsTest {
    @Test
    fun `reports a failed reconfigure to the event channel`() = runTest {
        val mockWidgetReconfigure: IWidgetReconfigure = createWidgetReconfigureMock(
            resultEvent = WidgetEvent.ShowMessage(message = CoreUiR.string.couldnt_open_widget_settings)
        )
        val inputEvents: EventChannel<WidgetEvent> = EventChannel()

        inputEvents.flow.test {
            mockWidgetReconfigure.reportReconfigureResult(ok = false, scope = backgroundScope, events = inputEvents)

            assertEquals(
                WidgetEvent.ShowMessage(message = CoreUiR.string.couldnt_open_widget_settings),
                awaitItem()
            )
            cancelAndIgnoreRemainingEvents()
        }
    }

    @Test
    fun `reports nothing when the reconfigure result has no failure`() = runTest {
        val mockWidgetReconfigure: IWidgetReconfigure = createWidgetReconfigureMock()
        val inputEvents: EventChannel<WidgetEvent> = EventChannel()

        inputEvents.flow.test {
            mockWidgetReconfigure.reportReconfigureResult(ok = true, scope = backgroundScope, events = inputEvents)
            runCurrent()

            expectNoEvents()
        }
    }
}
