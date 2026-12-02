package core.ui.notifications

import core.data.notifications.NotificationIdentity
import core.data.notifications.NotificationSnapshot
import core.data.notifications.identity
import core.data.testing.TEST_NOTIFICATION_KEY
import core.data.testing.TEST_NOTIFICATION_OTHER_KEY
import core.data.testing.TEST_SDK
import core.data.testing.createNotificationSnapshot
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

private const val TEST_LATER_POST_TIME: Long = 2_000L

@RunWith(RobolectricTestRunner::class)
@Config(manifest = Config.NONE, sdk = [TEST_SDK])
class SentNotificationsTest {
    private val inputNotification: NotificationSnapshot = createNotificationSnapshot()
    private val inputOther: NotificationSnapshot = createNotificationSnapshot(key = TEST_NOTIFICATION_OTHER_KEY)

    @Test
    fun `marks a delivered reply as sent`() {
        val actualSentNotifications: SentNotifications = SentNotifications()
        actualSentNotifications.markSent(identity = inputNotification.identity)
        assertEquals(setOf(inputNotification.identity), actualSentNotifications.sentIdentities.value)
    }

    @Test
    fun `clears every sent notification`() {
        val actualSentNotifications: SentNotifications = SentNotifications()
        actualSentNotifications.markSent(identity = inputNotification.identity)
        actualSentNotifications.markSent(identity = inputOther.identity)
        actualSentNotifications.clearSent()
        assertEquals(emptySet<NotificationIdentity>(), actualSentNotifications.sentIdentities.value)
    }

    @Test
    fun `shows the sent notifications the surface still shows`() {
        val actualShown: ShownSentNotifications = ShownSentNotifications().track(
            marked = setOf(inputNotification.identity),
            notifications = listOf(inputNotification, inputOther)
        )
        assertEquals(setOf(inputNotification.identity), actualShown.shown)
    }

    @Test
    fun `drops a sent notification once a newer post replaces it under the same key`() {
        val inputNewer: NotificationSnapshot = createNotificationSnapshot(key = TEST_NOTIFICATION_KEY, postTime = TEST_LATER_POST_TIME)
        val actualShown: ShownSentNotifications = ShownSentNotifications()
            .track(marked = setOf(inputNotification.identity), notifications = listOf(inputNotification))
            .track(marked = setOf(inputNotification.identity), notifications = listOf(inputNewer))
        assertEquals(emptySet<NotificationIdentity>(), actualShown.shown)
    }

    @Test
    fun `does not show a dropped sent notification again when its post returns`() {
        val actualShown: ShownSentNotifications = ShownSentNotifications()
            .track(marked = setOf(inputNotification.identity), notifications = listOf(inputNotification))
            .track(marked = setOf(inputNotification.identity), notifications = emptyList())
            .track(marked = setOf(inputNotification.identity), notifications = listOf(inputNotification))
        assertEquals(emptySet<NotificationIdentity>(), actualShown.shown)
    }

    @Test
    fun `shows a notification marked after earlier ones were dropped`() {
        val actualShown: ShownSentNotifications = ShownSentNotifications()
            .track(marked = setOf(inputNotification.identity), notifications = emptyList())
            .track(marked = setOf(inputNotification.identity, inputOther.identity), notifications = listOf(inputNotification, inputOther))
        assertEquals(setOf(inputOther.identity), actualShown.shown)
    }

    @Test
    fun `drops every shown sent notification once the marks are cleared`() {
        val actualShown: ShownSentNotifications = ShownSentNotifications()
            .track(marked = setOf(inputNotification.identity), notifications = listOf(inputNotification))
            .track(marked = emptySet(), notifications = listOf(inputNotification))
        assertEquals(emptySet<NotificationIdentity>(), actualShown.shown)
    }
}
