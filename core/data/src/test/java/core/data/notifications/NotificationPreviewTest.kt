package core.data.notifications

import core.data.apps.model.App
import core.data.folders.Folder
import core.data.launchables.model.Launchable
import core.data.testing.TEST_SDK
import core.data.testing.WORK_USER_ID
import core.data.testing.createApp
import core.data.testing.createNotificationSnapshot
import core.data.testing.createUserHandle
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

private const val TEST_PACKAGE_NAME: String = "com.example.messages"
private const val TEST_OLDER_KEY: String = "older"

@RunWith(RobolectricTestRunner::class)
@Config(manifest = Config.NONE, sdk = [TEST_SDK])
class NotificationPreviewTest {
    private val inputApp: App = createApp(name = "Messages", packageName = TEST_PACKAGE_NAME)

    @Test
    fun `picks the newest notification and counts the older ones`() {
        val inputOlder: NotificationSnapshot = createNotificationSnapshot(
            key = TEST_OLDER_KEY,
            packageName = TEST_PACKAGE_NAME,
            postTime = 1_000L
        )
        val inputNewest: NotificationSnapshot = createNotificationSnapshot(packageName = TEST_PACKAGE_NAME, postTime = 2_000L)

        val actualPreviews: Map<String, NotificationPreview> = notificationPreviews(
            launchables = listOf(inputApp),
            notifications = listOf(inputOlder, inputNewest)
        )

        assertEquals(NotificationPreview(newest = inputNewest, olderCount = 1), actualPreviews[inputApp.key])
    }

    @Test
    fun `matches the notification's package and Profile`() {
        val inputOwn: NotificationSnapshot = createNotificationSnapshot(packageName = TEST_PACKAGE_NAME, postTime = 1_000L)
        val inputOtherPackage: NotificationSnapshot = createNotificationSnapshot(
            key = "other-package",
            packageName = "com.example.other",
            postTime = 2_000L
        )
        val inputOtherProfile: NotificationSnapshot = createNotificationSnapshot(
            key = "other-profile",
            packageName = TEST_PACKAGE_NAME,
            profile = createUserHandle(userId = WORK_USER_ID),
            postTime = 3_000L
        )

        val actualPreviews: Map<String, NotificationPreview> = notificationPreviews(
            launchables = listOf(inputApp),
            notifications = listOf(inputOtherPackage, inputOtherProfile, inputOwn)
        )

        assertEquals(NotificationPreview(newest = inputOwn, olderCount = 0), actualPreviews[inputApp.key])
    }

    @Test
    fun `ignores a Launchable that is not its package's representative`() {
        val inputOtherActivity: App = inputApp.copy(isPackageRepresentative = false)

        val actualPreviews: Map<String, NotificationPreview> = notificationPreviews(
            launchables = listOf(inputOtherActivity),
            notifications = listOf(createNotificationSnapshot())
        )

        assertNull(actualPreviews[inputOtherActivity.key])
    }

    @Test
    fun `ignores Launchables without notifications`() {
        val inputFolder: Folder = Folder(folderId = 1L)
        val inputSilentApp: App = createApp(name = "Silent", packageName = "com.example.silent")

        val actualPreviews: Map<String, NotificationPreview> = notificationPreviews(
            launchables = listOf<Launchable>(inputFolder, inputSilentApp),
            notifications = listOf(createNotificationSnapshot())
        )

        assertEquals(emptyMap<String, NotificationPreview>(), actualPreviews)
    }
}
