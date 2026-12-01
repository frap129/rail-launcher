package core.data.notifications

import app.cash.turbine.test
import core.data.testing.TEST_SDK
import core.data.testing.createNotificationSnapshot
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

private const val TEST_PACKAGE_NAME: String = "com.example.messages"

@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
@Config(manifest = Config.NONE, sdk = [TEST_SDK])
class NotificationStreamsTest {
    private val inputSnapshot: NotificationSnapshot = createNotificationSnapshot(packageName = TEST_PACKAGE_NAME)
    private val inputNotifications: MutableStateFlow<List<NotificationSnapshot>> = MutableStateFlow(listOf(inputSnapshot))

    @Test
    fun `yields notifications while the consumer's setting is on`() = runTest {
        inputNotifications.notificationsWhileEnabled(isEnabled = MutableStateFlow(true)).test {
            assertEquals(listOf(inputSnapshot), awaitItem())
        }
    }

    @Test
    fun `yields nothing while the consumer's setting is off`() = runTest {
        inputNotifications.notificationsWhileEnabled(isEnabled = MutableStateFlow(false)).test {
            assertEquals(emptyList<NotificationSnapshot>(), awaitItem())
        }
    }
}
