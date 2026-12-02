package feature.launcher

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsNode
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.click
import androidx.compose.ui.test.junit4.ComposeContentTestRule
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.longClick
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipe
import core.data.apps.model.App
import core.data.folders.Folder
import core.data.launchables.model.Launchable
import core.data.notifications.NotificationPreview
import core.data.notifications.NotificationSnapshot
import core.data.testing.TEST_NOW_EPOCH_MS
import core.data.testing.TEST_SDK
import core.data.testing.createApp
import core.data.testing.createNotificationSnapshot
import core.ui.R as CoreUiR
import core.ui.composables.LauncherItemActions
import core.ui.composables.MenuSuggestion
import core.ui.composables.getString
import core.ui.testing.createLauncherItemActions
import core.util.MILLIS_PER_MINUTE
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

private const val FAVORITE_PACKAGE_NAME: String = "com.example.messages"
private const val FAVORITE_NAME: String = "Messages"
private const val FOLDER_NAME: String = "Games"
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
    private val inputFolder: Folder = Folder(folderId = 1L, name = FOLDER_NAME)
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

    @Test
    fun `opens the newest notification when the preview is tapped`() {
        val actualNotificationOpens: MutableList<String> = mutableListOf()
        val actualLaunches: MutableList<Launchable> = mutableListOf()
        setFavoriteWithPreview(itemActions = recordingItemActions(actualLaunches, actualNotificationOpens))

        composeRule.onNodeWithText(previewContent(), useUnmergedTree = true).performClick()

        assertEquals(listOf(inputNewest.key), actualNotificationOpens)
        assertTrue(actualLaunches.isEmpty())
    }

    @Test
    fun `launches the App when the row name is tapped`() {
        val actualNotificationOpens: MutableList<String> = mutableListOf()
        val actualLaunches: MutableList<Launchable> = mutableListOf()
        setFavoriteWithPreview(itemActions = recordingItemActions(actualLaunches, actualNotificationOpens))

        composeRule.onAllNodesWithText(FAVORITE_NAME, useUnmergedTree = true).onFirst().performClick()

        assertEquals(listOf(inputFavorite), actualLaunches)
        assertTrue(actualNotificationOpens.isEmpty())
    }

    @Test
    fun `opens a Folder preview's newest member notification when tapped`() {
        val actualNotificationOpens: MutableList<String> = mutableListOf()
        val actualLaunches: MutableList<Launchable> = mutableListOf()
        setFavoriteWithPreview(
            favorite = inputFolder,
            itemActions = recordingItemActions(actualLaunches, actualNotificationOpens)
        )

        composeRule.onNodeWithText(previewContent(), useUnmergedTree = true).performClick()

        assertEquals(listOf(inputNewest.key), actualNotificationOpens)
        assertTrue(actualLaunches.isEmpty())
    }

    @Test
    fun `opens the Folder when its name is tapped`() {
        val actualNotificationOpens: MutableList<String> = mutableListOf()
        val actualLaunches: MutableList<Launchable> = mutableListOf()
        setFavoriteWithPreview(
            favorite = inputFolder,
            itemActions = recordingItemActions(actualLaunches, actualNotificationOpens)
        )

        composeRule.onAllNodesWithText(FOLDER_NAME, useUnmergedTree = true).onFirst().performClick()

        assertEquals(listOf(inputFolder), actualLaunches)
        assertTrue(actualNotificationOpens.isEmpty())
    }

    @Test
    fun `launches the App when the blank area right of the preview is tapped`() {
        val actualNotificationOpens: MutableList<String> = mutableListOf()
        val actualLaunches: MutableList<Launchable> = mutableListOf()
        setFavoriteWithPreview(itemActions = recordingItemActions(actualLaunches, actualNotificationOpens))

        val actualDetailsBounds = composeRule.onNodeWithText(previewDetails(), useUnmergedTree = true).fetchSemanticsNode().boundsInRoot
        composeRule.onRoot().performTouchInput {
            click(Offset(x = actualDetailsBounds.right + 24f, y = actualDetailsBounds.center.y))
        }

        assertEquals(listOf(inputFavorite), actualLaunches)
        assertTrue(actualNotificationOpens.isEmpty())
    }

    @Test
    fun `offers opening the preview's notification as a TalkBack action`() {
        val actualNotificationOpens: MutableList<String> = mutableListOf()
        setFavoriteWithPreview(
            itemActions = createLauncherItemActions().copy(onOpenNotification = { key -> actualNotificationOpens += key })
        )

        val actualActions: List<CustomAccessibilityAction> =
            composeRule.onNodeWithText(FAVORITE_NAME).fetchSemanticsNode().config[SemanticsActions.CustomActions]
        val actualOpenAction: CustomAccessibilityAction =
            actualActions.first { action -> action.label == getString(CoreUiR.string.notification_open) }
        actualOpenAction.action()

        assertEquals(listOf(inputNewest.key), actualNotificationOpens)
    }

    @Test
    fun `long-presses the row from its preview`() {
        val actualLongPresses: MutableList<Pair<Launchable, MenuSuggestion>> = mutableListOf()
        setFavoriteWithPreview(
            itemActions = createLauncherItemActions().copy(
                onItemLongPress = { launchable, suggestion -> actualLongPresses += launchable to suggestion }
            )
        )

        composeRule.onNodeWithText(previewContent(), useUnmergedTree = true).performTouchInput { longClick() }
        composeRule.waitForIdle()

        assertEquals(listOf(inputFavorite to MenuSuggestion.None), actualLongPresses)
    }

    @Test
    fun `opens the Pop-up when the preview is swiped`() {
        val actualPopupOpens: MutableList<Launchable> = mutableListOf()
        val actualNotificationOpens: MutableList<String> = mutableListOf()
        setFavoriteWithPreview(
            newest = inputNewest.copy(body = LONG_BODY),
            itemActions = createLauncherItemActions().copy(
                onItemOpenPopup = { launchable, _ -> actualPopupOpens += launchable },
                onOpenNotification = { key -> actualNotificationOpens += key }
            ),
            isPopupSwipeEnabled = true
        )

        val actualPreviewBounds = composeRule
            .onNodeWithText(previewContent(body = LONG_BODY), useUnmergedTree = true)
            .fetchSemanticsNode()
            .boundsInRoot
        composeRule.onRoot().performTouchInput {
            swipe(start = actualPreviewBounds.center, end = actualPreviewBounds.center + Offset(x = 100f, y = 0f))
        }
        composeRule.waitForIdle()

        assertEquals(listOf(inputFavorite), actualPopupOpens)
        assertTrue(actualNotificationOpens.isEmpty())
    }

    @Test
    fun `keeps the preview shown but inert while editing Favorites`() {
        val actualNotificationOpens: MutableList<String> = mutableListOf()
        setFavoriteWithPreview(
            itemActions = createLauncherItemActions().copy(onOpenNotification = { key -> actualNotificationOpens += key }),
            isEditingFavorites = true
        )

        composeRule.onNodeWithText(previewContent(), useUnmergedTree = true).assertIsDisplayed()
        composeRule.onNodeWithText(previewContent(), useUnmergedTree = true).performClick()

        assertTrue(actualNotificationOpens.isEmpty())
    }

    private fun recordingItemActions(
        actualLaunches: MutableList<Launchable>,
        actualNotificationOpens: MutableList<String>
    ): LauncherItemActions = createLauncherItemActions().copy(
        onItemTap = { launchable, _ -> actualLaunches += launchable },
        onOpenNotification = { key -> actualNotificationOpens += key }
    )

    private fun setFavoriteWithPreview(
        favorite: Launchable = inputFavorite,
        newest: NotificationSnapshot = inputNewest,
        itemActions: LauncherItemActions = createLauncherItemActions(),
        isPopupSwipeEnabled: Boolean = false,
        isEditingFavorites: Boolean = false
    ) {
        composeRule.setHomeFavoriteRows(
            favorites = listOf(favorite),
            itemActions = itemActions,
            isPopupSwipeEnabled = isPopupSwipeEnabled,
            isEditingFavorites = isEditingFavorites,
            notificationPreviews = mapOf(
                favorite.key to NotificationPreview(newest = newest, olderCount = OLDER_COUNT)
            ),
            nowMillis = TEST_NOW_EPOCH_MS
        )
    }

    private fun createPreviewSnapshot(): NotificationSnapshot = createNotificationSnapshot(
        packageName = FAVORITE_PACKAGE_NAME,
        postTime = TEST_NOW_EPOCH_MS - PREVIEW_AGE_MINUTES * MILLIS_PER_MINUTE,
        body = PREVIEW_BODY
    )

    private fun previewContent(body: String = PREVIEW_BODY): String =
        getString(CoreUiR.string.notification_preview_content, PREVIEW_TITLE, body)

    private fun previewDetails(): String = getString(
        CoreUiR.string.notification_preview_older,
        getString(CoreUiR.string.notification_age_minutes, PREVIEW_AGE_MINUTES),
        OLDER_COUNT
    )

    private fun previewAnnouncement(): String = getString(CoreUiR.string.launcher_item_description, previewContent(), previewDetails())
}
