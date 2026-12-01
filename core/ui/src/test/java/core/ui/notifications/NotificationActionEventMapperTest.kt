package core.ui.notifications

import core.data.notifications.NotificationActionResult
import core.ui.R
import core.ui.widgets.WidgetEvent
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class NotificationActionEventMapperTest {
    @Test
    fun `a failed reply asks for the couldn't-send message`() {
        val actualEvent: WidgetEvent? = NotificationActionResult.ReplyFailed.toWidgetEvent()

        assertEquals(WidgetEvent.ShowMessage(message = R.string.couldnt_send), actualEvent)
    }

    @Test
    fun `a delivered reply asks for no message`() {
        val actualEvent: WidgetEvent? = NotificationActionResult.ReplySent.toWidgetEvent()

        assertNull(actualEvent)
    }

    @Test
    fun `an action without a reply asks for no message`() {
        val actualEvent: WidgetEvent? = NotificationActionResult.NoReply.toWidgetEvent()

        assertNull(actualEvent)
    }
}
