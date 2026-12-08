package core.ui.widgets

import core.data.testing.appWidget
import core.data.testing.appWidgetProviderInfo
import core.data.testing.createWidgetAreaRepositoryMock
import core.data.widgets.IWidgetAreaRepository
import core.data.widgets.PlacedWidget
import core.data.widgets.WidgetAvailability
import core.ui.R as CoreUiR
import io.mockk.coVerify
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

private const val RECONFIGURED_WIDGET_ID: Long = 6L

@OptIn(ExperimentalCoroutinesApi::class)
class IWidgetReconfigureImplTest {
    private val mockRepository: IWidgetAreaRepository = createWidgetAreaRepositoryMock()

    private fun createReconfigure(scope: CoroutineScope): IWidgetReconfigure =
        IWidgetReconfigureImpl(repository = mockRepository, scope = scope)

    private fun reconfiguredWidget(availability: WidgetAvailability): PlacedWidget.AppWidget =
        appWidget(widgetId = RECONFIGURED_WIDGET_ID, availability = availability)

    @Test
    fun `clears a restored widget's needs-configuration mark after a successful configuration`() = runTest {
        val widgetReconfigure: IWidgetReconfigure = createReconfigure(scope = this)
        assertTrue(
            widgetReconfigure.start(
                widget = reconfiguredWidget(availability = WidgetAvailability.NeedsConfiguration),
                info = appWidgetProviderInfo(needsConfiguration = true)
            )
        )

        val actualEvent: WidgetEvent? = widgetReconfigure.onResult(ok = true)
        advanceUntilIdle()

        assertNull(actualEvent)
        coVerify(exactly = 1) {
            mockRepository.setNeedsConfiguration(widgetId = RECONFIGURED_WIDGET_ID, needsConfiguration = false)
        }
    }

    @Test
    fun `reports a failed configuration and keeps the mark`() = runTest {
        val widgetReconfigure: IWidgetReconfigure = createReconfigure(scope = this)
        assertTrue(
            widgetReconfigure.start(
                widget = reconfiguredWidget(availability = WidgetAvailability.NeedsConfiguration),
                info = appWidgetProviderInfo(needsConfiguration = true)
            )
        )

        val actualEvent: WidgetEvent? = widgetReconfigure.onResult(ok = false)

        assertEquals(WidgetEvent.ShowMessage(message = CoreUiR.string.couldnt_open_widget_settings), actualEvent)
        advanceUntilIdle()
        coVerify(exactly = 0) { mockRepository.setNeedsConfiguration(any(), any()) }
    }

    @Test
    fun `never clears an available widget's configuration`() = runTest {
        val widgetReconfigure: IWidgetReconfigure = createReconfigure(scope = this)
        assertTrue(
            widgetReconfigure.start(
                widget = reconfiguredWidget(availability = WidgetAvailability.Available),
                info = appWidgetProviderInfo(isReconfigurable = true)
            )
        )

        assertNull(widgetReconfigure.onResult(ok = true))
        advanceUntilIdle()

        coVerify(exactly = 0) { mockRepository.setNeedsConfiguration(any(), any()) }
    }

    @Test
    fun `rejects a widget that cannot be reconfigured`() = runTest {
        val widgetReconfigure: IWidgetReconfigure = createReconfigure(scope = this)

        assertFalse(
            widgetReconfigure.start(
                widget = reconfiguredWidget(availability = WidgetAvailability.ProfilePaused),
                info = appWidgetProviderInfo(isReconfigurable = true)
            )
        )

        assertNull(widgetReconfigure.onResult(ok = true))
        advanceUntilIdle()

        coVerify(exactly = 0) { mockRepository.setNeedsConfiguration(any(), any()) }
    }

    @Test
    fun `ignores a result it did not start`() = runTest {
        val widgetReconfigure: IWidgetReconfigure = createReconfigure(scope = this)

        assertNull(widgetReconfigure.onResult(ok = false))
        advanceUntilIdle()

        coVerify(exactly = 0) { mockRepository.setNeedsConfiguration(any(), any()) }
    }
}
