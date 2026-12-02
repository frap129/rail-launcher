package core.data.notifications

import core.data.apps.model.App
import core.data.folders.Folder
import core.data.launchables.model.Launchable
import core.data.popups.PopupItem
import core.data.testing.TEST_SDK
import core.data.testing.WORK_USER_ID
import core.data.testing.createApp
import core.data.testing.createNotificationSnapshot
import core.data.testing.createPausedWorkApp
import core.data.testing.createPrivateApp
import core.data.testing.createUserHandle
import core.data.testing.withQuiet
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

private const val TEST_PACKAGE_NAME: String = "com.example.messages"
private const val TEST_SECOND_PACKAGE_NAME: String = "com.example.chat"

@RunWith(RobolectricTestRunner::class)
@Config(manifest = Config.NONE, sdk = [TEST_SDK])
class NotificationPreviewTest {
    private val inputApp: App = createApp(name = "Messages", packageName = TEST_PACKAGE_NAME)
    private val inputFolder: Folder = Folder(folderId = 1L)
    private val inputFolderOtherMember: App = createApp(name = "Chat", packageName = TEST_SECOND_PACKAGE_NAME)
    private val inputFolderMembers: Map<String, List<PopupItem>> = mapOf(
        inputFolder.key to listOf(
            PopupItem.Launchable(launchable = inputApp),
            PopupItem.Launchable(launchable = inputFolderOtherMember)
        )
    )
    private val inputOlderSnapshot: NotificationSnapshot = createNotificationSnapshot(
        packageName = TEST_PACKAGE_NAME,
        postTime = 1_000L
    )
    private val inputWorkProfileSnapshot: NotificationSnapshot = createNotificationSnapshot(
        key = "work-profile",
        packageName = TEST_PACKAGE_NAME,
        profile = createUserHandle(userId = WORK_USER_ID),
        postTime = 3_000L
    )
    private val inputNewestSnapshot: NotificationSnapshot = createNotificationSnapshot(
        key = "newest",
        packageName = TEST_SECOND_PACKAGE_NAME,
        postTime = 2_000L
    )
    private val inputStrangerSnapshot: NotificationSnapshot = createNotificationSnapshot(
        key = "stranger",
        packageName = "com.example.other",
        postTime = 4_000L
    )
    private val inputFolderSnapshots: List<NotificationSnapshot> = listOf(
        inputOlderSnapshot,
        inputWorkProfileSnapshot,
        inputNewestSnapshot,
        inputStrangerSnapshot
    )

    @Test
    fun `picks the newest notification and counts the older ones`() {
        val inputNewest: NotificationSnapshot = createNotificationSnapshot(packageName = TEST_PACKAGE_NAME, postTime = 2_000L)

        val actualPreviews: Map<String, NotificationPreview> = notificationPreviews(
            launchables = listOf(inputApp),
            notifications = listOf(inputOlderSnapshot, inputNewest),
            folderNotifications = emptyMap()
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
            notifications = listOf(inputOtherPackage, inputOtherProfile, inputOwn),
            folderNotifications = emptyMap()
        )

        assertEquals(NotificationPreview(newest = inputOwn, olderCount = 0), actualPreviews[inputApp.key])
    }

    @Test
    fun `ignores a Launchable that is not its package's representative`() {
        val inputOtherActivity: App = inputApp.copy(isPackageRepresentative = false)

        val actualPreviews: Map<String, NotificationPreview> = notificationPreviews(
            launchables = listOf(inputOtherActivity),
            notifications = listOf(createNotificationSnapshot()),
            folderNotifications = emptyMap()
        )

        assertNull(actualPreviews[inputOtherActivity.key])
    }

    @Test
    fun `ignores Launchables without notifications`() {
        val inputSilentApp: App = createApp(name = "Silent", packageName = "com.example.silent")

        val actualPreviews: Map<String, NotificationPreview> = notificationPreviews(
            launchables = listOf<Launchable>(inputSilentApp),
            notifications = listOf(createNotificationSnapshot()),
            folderNotifications = emptyMap()
        )

        assertEquals(emptyMap<String, NotificationPreview>(), actualPreviews)
    }

    @Test
    fun `merges a Folder's member notifications by package and Profile`() {
        val actualFolders: Map<String, FolderNotifications> = foldersWithNotifications(
            folderMembers = inputFolderMembers,
            notifications = inputFolderSnapshots
        )

        assertEquals(
            mapOf(
                inputFolder.key to FolderNotifications(
                    memberNames = listOf(inputApp.name, inputFolderOtherMember.name),
                    notifications = listOf(inputOlderSnapshot, inputNewestSnapshot)
                )
            ),
            actualFolders
        )
    }

    @Test
    fun `picks a Folder's newest member notification and counts the rest`() {
        val actualPreviews: Map<String, NotificationPreview> = notificationPreviews(
            launchables = listOf(inputFolder),
            notifications = inputFolderSnapshots,
            folderNotifications = foldersWithNotifications(
                folderMembers = inputFolderMembers,
                notifications = inputFolderSnapshots
            )
        )

        assertEquals(NotificationPreview(newest = inputNewestSnapshot, olderCount = 1), actualPreviews[inputFolder.key])
    }

    @Test
    fun `ignores a Paused Launchable and previews it again when it resumes`() {
        val inputPausedApp: App = createPausedWorkApp()
        val inputResumedApp: App = inputPausedApp.withQuiet(isQuiet = false)
        val inputSnapshot: NotificationSnapshot = createNotificationSnapshot(
            packageName = inputPausedApp.packageName,
            profile = inputPausedApp.profile
        )

        val actualPaused: Map<String, NotificationPreview> = notificationPreviews(
            launchables = listOf(inputPausedApp),
            notifications = listOf(inputSnapshot),
            folderNotifications = emptyMap()
        )
        val actualResumed: Map<String, NotificationPreview> = notificationPreviews(
            launchables = listOf(inputResumedApp),
            notifications = listOf(inputSnapshot),
            folderNotifications = emptyMap()
        )

        assertEquals(emptyMap<String, NotificationPreview>(), actualPaused)
        assertEquals(NotificationPreview(newest = inputSnapshot, olderCount = 0), actualResumed[inputResumedApp.key])
    }

    @Test
    fun `ignores a private App while its Private Space is Locked`() {
        // A Locked Private Space is in quiet mode, so a private App that reaches the projection is Paused.
        val inputLockedPrivateApp: App = createPrivateApp().withQuiet(isQuiet = true)
        val inputSnapshot: NotificationSnapshot = createNotificationSnapshot(
            packageName = inputLockedPrivateApp.packageName,
            profile = inputLockedPrivateApp.profile
        )

        val actualPreviews: Map<String, NotificationPreview> = notificationPreviews(
            launchables = listOf(inputLockedPrivateApp),
            notifications = listOf(inputSnapshot),
            folderNotifications = emptyMap()
        )

        assertEquals(emptyMap<String, NotificationPreview>(), actualPreviews)
    }

    @Test
    fun `ignores a Paused Folder member and previews it again when it resumes`() {
        val inputPausedMember: App = createPausedWorkApp()
        val inputResumedMember: App = inputPausedMember.withQuiet(isQuiet = false)
        val inputPausedSnapshot: NotificationSnapshot = createNotificationSnapshot(
            key = "paused",
            packageName = inputPausedMember.packageName,
            profile = inputPausedMember.profile,
            postTime = 2_000L
        )
        val inputActiveSnapshot: NotificationSnapshot = createNotificationSnapshot(
            key = "active",
            packageName = inputFolderOtherMember.packageName,
            postTime = 1_000L
        )
        val inputSnapshots: List<NotificationSnapshot> = listOf(inputPausedSnapshot, inputActiveSnapshot)
        val inputPausedMembers: Map<String, List<PopupItem>> = mapOf(
            inputFolder.key to listOf(
                PopupItem.Launchable(launchable = inputPausedMember),
                PopupItem.Launchable(launchable = inputFolderOtherMember)
            )
        )
        val inputResumedMembers: Map<String, List<PopupItem>> = mapOf(
            inputFolder.key to listOf(
                PopupItem.Launchable(launchable = inputResumedMember),
                PopupItem.Launchable(launchable = inputFolderOtherMember)
            )
        )

        val actualPausedFolders: Map<String, FolderNotifications> = foldersWithNotifications(
            folderMembers = inputPausedMembers,
            notifications = inputSnapshots
        )
        val actualPausedPreviews: Map<String, NotificationPreview> = notificationPreviews(
            launchables = listOf(inputFolder),
            notifications = inputSnapshots,
            folderNotifications = actualPausedFolders
        )
        val actualResumedFolders: Map<String, FolderNotifications> = foldersWithNotifications(
            folderMembers = inputResumedMembers,
            notifications = inputSnapshots
        )
        val actualResumedPreviews: Map<String, NotificationPreview> = notificationPreviews(
            launchables = listOf(inputFolder),
            notifications = inputSnapshots,
            folderNotifications = actualResumedFolders
        )

        assertEquals(
            mapOf(
                inputFolder.key to FolderNotifications(
                    memberNames = listOf(inputFolderOtherMember.name),
                    notifications = listOf(inputActiveSnapshot)
                )
            ),
            actualPausedFolders
        )
        assertEquals(NotificationPreview(newest = inputActiveSnapshot, olderCount = 0), actualPausedPreviews[inputFolder.key])
        assertEquals(
            FolderNotifications(
                memberNames = listOf(inputResumedMember.name, inputFolderOtherMember.name),
                notifications = listOf(inputPausedSnapshot, inputActiveSnapshot)
            ),
            actualResumedFolders[inputFolder.key]
        )
        assertEquals(NotificationPreview(newest = inputPausedSnapshot, olderCount = 1), actualResumedPreviews[inputFolder.key])
    }

    @Test
    fun `has no Folder preview when its only member is Paused`() {
        val inputPausedMember: App = createPausedWorkApp()
        val inputSnapshot: NotificationSnapshot = createNotificationSnapshot(
            packageName = inputPausedMember.packageName,
            profile = inputPausedMember.profile
        )
        val actualFolders: Map<String, FolderNotifications> = foldersWithNotifications(
            folderMembers = mapOf(inputFolder.key to listOf(PopupItem.Launchable(launchable = inputPausedMember))),
            notifications = listOf(inputSnapshot)
        )
        val actualPreviews: Map<String, NotificationPreview> = notificationPreviews(
            launchables = listOf(inputFolder),
            notifications = listOf(inputSnapshot),
            folderNotifications = actualFolders
        )

        assertEquals(emptyMap<String, FolderNotifications>(), actualFolders)
        assertNull(actualPreviews[inputFolder.key])
    }

    @Test
    fun `has no Folder preview without a member notification`() {
        val actualFolders: Map<String, FolderNotifications> = foldersWithNotifications(
            folderMembers = inputFolderMembers,
            notifications = listOf(inputStrangerSnapshot)
        )
        val actualPreviews: Map<String, NotificationPreview> = notificationPreviews(
            launchables = listOf(inputFolder),
            notifications = listOf(inputStrangerSnapshot),
            folderNotifications = actualFolders
        )

        assertEquals(emptyMap<String, FolderNotifications>(), actualFolders)
        assertNull(actualPreviews[inputFolder.key])
    }
}
