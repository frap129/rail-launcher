package feature.launcher

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.semantics.SemanticsNode
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.ComposeContentTestRule
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import core.data.apps.model.App
import core.data.notifications.NotificationPreview
import core.data.notifications.NotificationSnapshot
import core.data.testing.TEST_NOW_EPOCH_MS
import core.data.testing.TEST_SDK
import core.data.testing.createApp
import core.data.testing.createNotificationSnapshot
import core.ui.R as CoreUiR
import core.ui.composables.getString
import core.ui.testing.createLauncherItemActions
import core.util.MILLIS_PER_MINUTE
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

private const val FAVORITE_PACKAGE_NAME: String = "com.example.messages"
private const val FAVORITE_NAME: String = "Messages"
private const val PREVIEW_TITLE: String = "Title"
private const val PREVIEW_BODY: String = "Hello"
private const val PREVIEW_AGE_MINUTES: Long = 5L
private const val OLDER_COUNT: Int = 2
private val LONG_BODY: String = "A very long notification body ".repeat(20).trim()

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [TEST_SDK])
class HomeNotificationPreviewTest {
    @get:Rule
    val composeRule: ComposeContentTestRule = createComposeRule()

    private val inputFavorite: App = createApp(name = FAVORITE_NAME, packageName = FAVORITE_PACKAGE_NAME)
    private val inputNewest: NotificationSnapshot = createPreviewSnapshot()

    @Test
    fun `shows and announces a Favorite's notification preview with its age and older count`() {
        setFavoriteWithPreview()

        composeRule.onNodeWithText(previewContent()).assertIsDisplayed()
        composeRule.onNodeWithText(previewDetails()).assertIsDisplayed()
        val actualNode: SemanticsNode = composeRule.onNodeWithText(FAVORITE_NAME).fetchSemanticsNode()
        assertEquals(
            listOf(getString(CoreUiR.string.launcher_item_description, FAVORITE_NAME, previewAnnouncement())),
            actualNode.config[SemanticsProperties.ContentDescription]
        )
    }

    @Test
    fun `formats blank titles and texts and keeps the age beside a long body`() {
        var actualNewest: NotificationSnapshot by mutableStateOf(inputNewest.copy(title = ""))
        composeRule.setContent {
            LauncherHomeTestContent(
                home = createHomeState(
                    favorites = listOf(inputFavorite),
                    notificationPreviews = mapOf(
                        inputFavorite.key to NotificationPreview(newest = actualNewest, olderCount = OLDER_COUNT)
                    ),
                    nowMillis = TEST_NOW_EPOCH_MS
                ),
                itemActions = createLauncherItemActions(),
                isPopupSwipeEnabled = false
            )
        }

        composeRule.onNodeWithText(PREVIEW_BODY).assertIsDisplayed()
        composeRule.runOnIdle { actualNewest = inputNewest.copy(body = "") }
        composeRule.onNodeWithText(PREVIEW_TITLE).assertIsDisplayed()
        composeRule.runOnIdle { actualNewest = inputNewest.copy(body = LONG_BODY) }
        composeRule.onNodeWithText(previewDetails()).assertIsDisplayed()
    }

    private fun setFavoriteWithPreview(newest: NotificationSnapshot = inputNewest) {
        composeRule.setHomeFavoriteRows(
            favorites = listOf(inputFavorite),
            notificationPreviews = mapOf(
                inputFavorite.key to NotificationPreview(newest = newest, olderCount = OLDER_COUNT)
            ),
            nowMillis = TEST_NOW_EPOCH_MS
        )
    }

    private fun createPreviewSnapshot(): NotificationSnapshot = createNotificationSnapshot(
        packageName = FAVORITE_PACKAGE_NAME,
        postTime = TEST_NOW_EPOCH_MS - PREVIEW_AGE_MINUTES * MILLIS_PER_MINUTE,
        body = PREVIEW_BODY
    )

    private fun previewContent(): String = getString(CoreUiR.string.notification_preview_content, PREVIEW_TITLE, PREVIEW_BODY)

    private fun previewDetails(): String = getString(
        CoreUiR.string.notification_preview_older,
        getString(CoreUiR.string.notification_age_minutes, PREVIEW_AGE_MINUTES),
        OLDER_COUNT
    )

    private fun previewAnnouncement(): String = getString(CoreUiR.string.launcher_item_description, previewContent(), previewDetails())
}
