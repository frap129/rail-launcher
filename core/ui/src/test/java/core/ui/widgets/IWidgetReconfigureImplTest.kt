package core.ui.widgets

import app.cash.turbine.test
import core.data.testing.appWidgetProviderInfo
import core.data.testing.createWidgetAreaRepositoryMock
import core.data.widgets.IWidgetAreaRepository
import core.data.widgets.PlacedWidget
import core.data.widgets.WidgetAvailability
import core.data.widgets.WidgetProvider
import core.ui.R as CoreUiR
import core.util.EventChannel
import io.mockk.coVerify
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

private const val RECONFIGURED_WIDGET_ID: Long = 6L

class IWidgetReconfigureImplTest {
    private val mockRepository: IWidgetAreaRepository = createWidgetAreaRepositoryMock()
    private val widgetReconfigure: IWidgetReconfigure = IWidgetReconfigureImpl(repository = mockRepository)

    @Test
    fun `clears a restored widget's needs-configuration mark after a successful configuration`() = runTest {
        val inputEvents: EventChannel<WidgetEvent> = EventChannel()
        val inputWidget: PlacedWidget.AppWidget = appWidget(availability = WidgetAvailability.NeedsConfiguration)
        assertTrue(
            widgetReconfigure.start(
                widget = inputWidget,
                info = appWidgetProviderInfo(needsConfiguration = true),
                events = inputEvents
            )
        )

        widgetReconfigure.onResult(ok = true, scope = backgroundScope, events = inputEvents)
        runCurrent()

        coVerify(exactly = 1) {
            mockRepository.setNeedsConfiguration(widgetId = RECONFIGURED_WIDGET_ID, needsConfiguration = false)
        }
    }

    @Test
    fun `reports a failed configuration and keeps the mark`() = runTest {
        val inputEvents: EventChannel<WidgetEvent> = EventChannel()
        assertTrue(
            widgetReconfigure.start(
                widget = appWidget(availability = WidgetAvailability.NeedsConfiguration),
                info = appWidgetProviderInfo(needsConfiguration = true),
                events = inputEvents
            )
        )

        inputEvents.flow.test {
            widgetReconfigure.onResult(ok = false, scope = backgroundScope, events = inputEvents)
            assertEquals(WidgetEvent.ShowMessage(message = CoreUiR.string.couldnt_open_widget_settings), awaitItem())
            cancelAndIgnoreRemainingEvents()
        }
        coVerify(exactly = 0) { mockRepository.setNeedsConfiguration(any(), any()) }
    }

    @Test
    fun `never clears an available widget's configuration`() = runTest {
        val inputEvents: EventChannel<WidgetEvent> = EventChannel()
        assertTrue(
            widgetReconfigure.start(
                widget = appWidget(availability = WidgetAvailability.Available),
                info = appWidgetProviderInfo(isReconfigurable = true),
                events = inputEvents
            )
        )

        widgetReconfigure.onResult(ok = true, scope = backgroundScope, events = inputEvents)
        runCurrent()

        coVerify(exactly = 0) { mockRepository.setNeedsConfiguration(any(), any()) }
    }

    @Test
    fun `rejects a widget that cannot be reconfigured`() = runTest {
        val inputEvents: EventChannel<WidgetEvent> = EventChannel()

        assertFalse(
            widgetReconfigure.start(
                widget = appWidget(availability = WidgetAvailability.ProfilePaused),
                info = appWidgetProviderInfo(isReconfigurable = true),
                events = inputEvents
            )
        )

        widgetReconfigure.onResult(ok = true, scope = backgroundScope, events = inputEvents)
        runCurrent()
        coVerify(exactly = 0) { mockRepository.setNeedsConfiguration(any(), any()) }
    }

    @Test
    fun `ignores a result it did not start`() = runTest {
        val inputEvents: EventChannel<WidgetEvent> = EventChannel()

        widgetReconfigure.onResult(ok = false, scope = backgroundScope, events = inputEvents)
        runCurrent()

        coVerify(exactly = 0) { mockRepository.setNeedsConfiguration(any(), any()) }
    }

    private fun appWidget(availability: WidgetAvailability): PlacedWidget.AppWidget = PlacedWidget.AppWidget(
        id = RECONFIGURED_WIDGET_ID,
        appWidgetId = 9,
        provider = WidgetProvider(packageName = "com.example", className = "ExampleWidget"),
        profileSerial = 0L,
        extendsUnderRail = false,
        availability = availability,
        needsConfiguration = availability == WidgetAvailability.NeedsConfiguration
    )
}
