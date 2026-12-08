package core.ui.widgets

import core.data.testing.appWidget
import core.data.testing.createAppWidgetHostMock
import core.data.widgets.PlacedWidget
import io.mockk.every
import io.mockk.mockk
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Test

class WidgetFlowActionsTest {
    private val inputWidget: PlacedWidget.AppWidget = appWidget(widgetId = 2L)

    @Test
    fun `starts a reconfigure, clears the menu and then reports the launch`() = runTest {
        val actualSteps: MutableList<String> = mutableListOf()
        val mockWidgetReconfigure: IWidgetReconfigure = mockk(relaxed = true)
        every { mockWidgetReconfigure.start(any(), any()) } answers {
            actualSteps += "start"
            true
        }

        mockWidgetReconfigure.startReconfigure(
            widget = inputWidget,
            appWidgetHost = createAppWidgetHostMock(),
            clearMenu = { actualSteps += "menu" },
            onEvent = { actualSteps += "event" }
        )

        assertEquals(listOf("start", "menu", "event"), actualSteps)
    }

    @Test
    fun `does nothing more when the reconfigure cannot start`() = runTest {
        val actualSteps: MutableList<String> = mutableListOf()
        val mockWidgetReconfigure: IWidgetReconfigure = mockk(relaxed = true)
        every { mockWidgetReconfigure.start(any(), any()) } answers {
            actualSteps += "start"
            false
        }

        mockWidgetReconfigure.startReconfigure(
            widget = inputWidget,
            appWidgetHost = createAppWidgetHostMock(),
            clearMenu = { actualSteps += "menu" },
            onEvent = { actualSteps += "event" }
        )

        assertEquals(listOf("start"), actualSteps)
    }
}
