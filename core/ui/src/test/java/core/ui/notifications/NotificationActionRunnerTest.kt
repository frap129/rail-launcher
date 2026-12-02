package core.ui.notifications

import core.data.notifications.INotificationActionHandler
import core.data.notifications.NotificationActionResult
import core.data.notifications.NotificationIdentity
import core.data.testing.TEST_NOTIFICATION_KEY
import core.data.testing.TEST_NOTIFICATION_REPLY_TEXT
import core.ui.R
import core.ui.widgets.WidgetEvent
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

private const val TEST_NOTIFICATION_POST_TIME: Long = 1_000L

class NotificationActionRunnerTest {
    @Test
    fun `a delivered reply reports its Notification as sent and no event`() = runTest {
        val mockHandler: INotificationActionHandler = createActionHandler(result = NotificationActionResult.ReplySent)
        val inputIdentity: NotificationIdentity = createIdentity()
        val actualSentIdentities: MutableList<NotificationIdentity> = mutableListOf()
        val actualEvents: MutableList<WidgetEvent> = mutableListOf()

        mockHandler.runNotificationAction(
            identity = inputIdentity,
            index = 0,
            replyText = TEST_NOTIFICATION_REPLY_TEXT,
            onSent = { identity -> actualSentIdentities += identity },
            onEvent = { event -> actualEvents += event }
        )

        assertEquals(listOf(inputIdentity), actualSentIdentities)
        assertTrue(actualEvents.isEmpty())
    }

    @Test
    fun `a failed reply reports the couldn't-send message and nothing sent`() = runTest {
        val mockHandler: INotificationActionHandler = createActionHandler(result = NotificationActionResult.ReplyFailed)
        val actualSentIdentities: MutableList<NotificationIdentity> = mutableListOf()
        val actualEvents: MutableList<WidgetEvent> = mutableListOf()

        mockHandler.runNotificationAction(
            identity = createIdentity(),
            index = 0,
            replyText = TEST_NOTIFICATION_REPLY_TEXT,
            onSent = { identity -> actualSentIdentities += identity },
            onEvent = { event -> actualEvents += event }
        )

        assertTrue(actualSentIdentities.isEmpty())
        assertEquals(listOf(WidgetEvent.ShowMessage(message = R.string.couldnt_send)), actualEvents)
    }

    private fun createIdentity(): NotificationIdentity =
        NotificationIdentity(key = TEST_NOTIFICATION_KEY, postTime = TEST_NOTIFICATION_POST_TIME)

    private fun createActionHandler(result: NotificationActionResult): INotificationActionHandler = object : INotificationActionHandler {
        override suspend fun open(key: String) = Unit

        override suspend fun dismiss(key: String) = Unit

        override suspend fun runAction(key: String, index: Int, replyText: String?): NotificationActionResult = result
    }
}
