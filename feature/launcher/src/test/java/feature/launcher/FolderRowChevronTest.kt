package feature.launcher

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.ComposeContentTestRule
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import core.data.folders.Folder
import core.data.launchables.model.LaunchableGroup
import core.data.notifications.NotificationPreview
import core.data.testing.TEST_NOW_EPOCH_MS
import core.data.testing.TEST_SDK
import core.data.testing.createNotificationSnapshot
import core.ui.R as CoreUiR
import core.ui.composables.FOLDER_SUMMARY_CHEVRON_TEST_TAG
import core.ui.composables.getString
import core.ui.notifications.NotificationPreviews
import core.ui.testing.createLauncherItemActions
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

private const val FOLDER_SUMMARY: String = "WhatsApp, Signal"
private const val PREVIEW_BODY: String = "New message"

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [TEST_SDK])
class FolderRowChevronTest {
    @get:Rule
    val composeRule: ComposeContentTestRule = createComposeRule()

    private val inputFolder: Folder = Folder(folderId = 1L)
    private val inputPreview: NotificationPreview = NotificationPreview(
        newest = createNotificationSnapshot(body = PREVIEW_BODY),
        olderCount = 1
    )

    @Test
    fun `shows a Home Folder's summary and chevron when it has no notification preview`() {
        composeRule.setHomeFavoriteRows(
            favorites = listOf(inputFolder),
            folderSummaryLines = mapOf(inputFolder.key to FOLDER_SUMMARY)
        )

        composeRule.onNodeWithText(FOLDER_SUMMARY).assertIsDisplayed()
        composeRule.onNodeWithTag(FOLDER_SUMMARY_CHEVRON_TEST_TAG, useUnmergedTree = true).assertExists()
    }

    @Test
    fun `shows no summary chevron beside a Home Folder's notification preview`() {
        composeRule.setHomeFavoriteRows(
            favorites = listOf(inputFolder),
            folderSummaryLines = mapOf(inputFolder.key to FOLDER_SUMMARY),
            notificationPreviews = mapOf(inputFolder.key to inputPreview),
            nowMillis = TEST_NOW_EPOCH_MS
        )

        val previewContent: String = getString(
            CoreUiR.string.notification_preview_content,
            inputPreview.newest.title,
            inputPreview.newest.body
        )
        composeRule.onNodeWithText(previewContent).assertIsDisplayed()
        composeRule.onNodeWithText(FOLDER_SUMMARY).assertDoesNotExist()
        composeRule.onNodeWithTag(FOLDER_SUMMARY_CHEVRON_TEST_TAG, useUnmergedTree = true).assertDoesNotExist()
    }

    @Test
    fun `shows the summary chevron beside an App List Folder summary`() {
        composeRule.setLauncherAppListContent(
            itemActions = createLauncherItemActions(),
            appList = listOf(LaunchableGroup.InitialGroup(label = "F", items = listOf(inputFolder))),
            folderSummaryLines = mapOf(inputFolder.key to FOLDER_SUMMARY)
        )

        composeRule.onNodeWithText(FOLDER_SUMMARY).assertIsDisplayed()
        composeRule.onNodeWithTag(FOLDER_SUMMARY_CHEVRON_TEST_TAG, useUnmergedTree = true).assertExists()
    }

    @Test
    fun `shows an App List Folder's notification preview instead of its summary`() {
        composeRule.setLauncherAppListContent(
            itemActions = createLauncherItemActions(),
            appList = listOf(LaunchableGroup.InitialGroup(label = "F", items = listOf(inputFolder))),
            folderSummaryLines = mapOf(inputFolder.key to FOLDER_SUMMARY),
            notifications = NotificationPreviews(
                previews = mapOf(inputFolder.key to inputPreview),
                nowMillis = TEST_NOW_EPOCH_MS
            )
        )

        val previewContent: String = getString(
            CoreUiR.string.notification_preview_content,
            inputPreview.newest.title,
            inputPreview.newest.body
        )
        composeRule.onNodeWithText(previewContent).assertIsDisplayed()
        composeRule.onNodeWithText(FOLDER_SUMMARY).assertDoesNotExist()
        composeRule.onNodeWithTag(FOLDER_SUMMARY_CHEVRON_TEST_TAG, useUnmergedTree = true).assertDoesNotExist()
    }
}
