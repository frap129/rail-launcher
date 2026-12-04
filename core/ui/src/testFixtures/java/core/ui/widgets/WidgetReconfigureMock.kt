package core.ui.widgets

import io.mockk.every
import io.mockk.mockk

/** A MockK [IWidgetReconfigure] whose [IWidgetReconfigure.start] returns [canStart]. */
fun createWidgetReconfigureMock(canStart: Boolean = true): IWidgetReconfigure {
    val mockWidgetReconfigure: IWidgetReconfigure = mockk(relaxed = true)
    every { mockWidgetReconfigure.start(any(), any(), any()) } returns canStart
    return mockWidgetReconfigure
}
