package core.ui.widgets

import io.mockk.coEvery
import io.mockk.every
import io.mockk.mockk

/**
 * A MockK [IWidgetReconfigure] whose [IWidgetReconfigure.start] returns [canStart] and whose
 * [IWidgetReconfigure.onResult] returns [resultEvent].
 */
fun createWidgetReconfigureMock(canStart: Boolean = true, resultEvent: WidgetEvent? = null): IWidgetReconfigure {
    val mockWidgetReconfigure: IWidgetReconfigure = mockk(relaxed = true)
    every { mockWidgetReconfigure.start(any(), any()) } returns canStart
    coEvery { mockWidgetReconfigure.onResult(any()) } returns resultEvent
    return mockWidgetReconfigure
}
