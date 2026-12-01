package core.data.notifications

import core.data.testing.TEST_NOTIFICATION_KEY
import core.data.testing.TEST_NOTIFICATION_OTHER_KEY
import core.data.testing.TEST_NOTIFICATION_REPLY_TEXT
import io.mockk.coEvery
import io.mockk.coVerify
import io.mockk.mockk
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Test

private const val TEST_ACTION_INDEX: Int = 0

@OptIn(ExperimentalCoroutinesApi::class)
class INotificationActionHandlerImplTest {
    private val mockNotificationSource: INotificationSource = mockk(relaxed = true)

    @Test
    fun `open sends the notification's content intent`() = runTest {
        val handler: INotificationActionHandler = createHandler()

        handler.open(key = TEST_NOTIFICATION_KEY)

        coVerify(exactly = 1) { mockNotificationSource.open(key = TEST_NOTIFICATION_KEY) }
    }

    @Test
    fun `dismiss clears the notification`() = runTest {
        val handler: INotificationActionHandler = createHandler()

        handler.dismiss(key = TEST_NOTIFICATION_KEY)

        coVerify(exactly = 1) { mockNotificationSource.dismiss(key = TEST_NOTIFICATION_KEY) }
    }

    @Test
    fun `a delivered reply runs the action with its reply text and reports it sent`() = runTest {
        stubRunAction(key = TEST_NOTIFICATION_KEY, delivered = true)
        val handler: INotificationActionHandler = createHandler()

        val actualResult: NotificationActionResult = handler.runAction(
            key = TEST_NOTIFICATION_KEY,
            index = TEST_ACTION_INDEX,
            replyText = TEST_NOTIFICATION_REPLY_TEXT
        )

        assertEquals(NotificationActionResult.ReplySent, actualResult)
        coVerify(exactly = 1) {
            mockNotificationSource.runAction(
                key = TEST_NOTIFICATION_KEY,
                index = TEST_ACTION_INDEX,
                replyText = TEST_NOTIFICATION_REPLY_TEXT
            )
        }
    }

    @Test
    fun `each call gets its own reply result`() = runTest {
        stubRunAction(key = TEST_NOTIFICATION_KEY, delivered = true)
        stubRunAction(key = TEST_NOTIFICATION_OTHER_KEY, delivered = false)
        val handler: INotificationActionHandler = createHandler()

        val actualDelivered: NotificationActionResult = handler.runAction(
            key = TEST_NOTIFICATION_KEY,
            index = TEST_ACTION_INDEX,
            replyText = TEST_NOTIFICATION_REPLY_TEXT
        )
        val actualFailed: NotificationActionResult = handler.runAction(
            key = TEST_NOTIFICATION_OTHER_KEY,
            index = TEST_ACTION_INDEX,
            replyText = TEST_NOTIFICATION_REPLY_TEXT
        )

        assertEquals(NotificationActionResult.ReplySent, actualDelivered)
        assertEquals(NotificationActionResult.ReplyFailed, actualFailed)
    }

    @Test
    fun `an action without a reply reports no reply`() = runTest {
        stubRunAction(key = TEST_NOTIFICATION_KEY, delivered = true, replyText = null)
        val handler: INotificationActionHandler = createHandler()

        val actualResult: NotificationActionResult = handler.runAction(key = TEST_NOTIFICATION_KEY, index = TEST_ACTION_INDEX)

        assertEquals(NotificationActionResult.NoReply, actualResult)
    }

    private fun createHandler(): INotificationActionHandler = INotificationActionHandlerImpl(notificationSource = mockNotificationSource)

    /** Stubs the action [key] offers, carrying [replyText], to report whether it was delivered. */
    private fun stubRunAction(key: String, delivered: Boolean, replyText: String? = TEST_NOTIFICATION_REPLY_TEXT) {
        coEvery {
            mockNotificationSource.runAction(key = key, index = TEST_ACTION_INDEX, replyText = replyText)
        } returns delivered
    }
}
