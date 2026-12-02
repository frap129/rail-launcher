package feature.launcher

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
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
private const val PREVIEW_SWIPE_PX: Float = 100f
private const val PREVIEW_DRAG_PX: Float = 30f
private const val BOUNDS_TOLERANCE_PX: Float = 1f
private const val LONG_PRESS_MILLIS: Long = 600L
private val LONG_BODY: String = "A very long notification body ".repeat(20).trim()

/** What a composed Home row recorded from its item actions. */
private class RowRecordings {
    val launches: MutableList<Launchable> = mutableListOf()
    val notificationOpens: MutableList<String> = mutableListOf()
    val notificationDismissals: MutableList<String> = mutableListOf()
    val popupOpens: MutableList<Launchable> = mutableListOf()
    val longPresses: MutableList<Pair<Launchable, MenuSuggestion>> = mutableListOf()

    fun toItemActions(): LauncherItemActions = createLauncherItemActions().copy(
        onItemTap = { launchable, _ -> launches += launchable },
        onItemLongPress = { launchable, suggestion -> longPresses += launchable to suggestion },
        onItemOpenPopup = { launchable, _ -> popupOpens += launchable },
        onOpenNotification = { key -> notificationOpens += key },
        onDismissNotification = { key -> notificationDismissals += key }
    )
}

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
        val actualRecordings: RowRecordings = createRowRecordings()

        composeRule.onNodeWithText(previewContent(), useUnmergedTree = true).performClick()

        assertEquals(listOf(inputNewest.key), actualRecordings.notificationOpens)
        assertTrue(actualRecordings.launches.isEmpty())
    }

    @Test
    fun `launches the App when the row name is tapped`() {
        val actualRecordings: RowRecordings = createRowRecordings()

        composeRule.onAllNodesWithText(FAVORITE_NAME, useUnmergedTree = true).onFirst().performClick()

        assertEquals(listOf(inputFavorite), actualRecordings.launches)
        assertTrue(actualRecordings.notificationOpens.isEmpty())
    }

    @Test
    fun `opens a Folder preview's newest member notification when tapped`() {
        val actualRecordings: RowRecordings = createRowRecordings(favorite = inputFolder)

        composeRule.onNodeWithText(previewContent(), useUnmergedTree = true).performClick()

        assertEquals(listOf(inputNewest.key), actualRecordings.notificationOpens)
        assertTrue(actualRecordings.launches.isEmpty())
    }

    @Test
    fun `opens the Folder when its name is tapped`() {
        val actualRecordings: RowRecordings = createRowRecordings(favorite = inputFolder)

        composeRule.onAllNodesWithText(FOLDER_NAME, useUnmergedTree = true).onFirst().performClick()

        assertEquals(listOf(inputFolder), actualRecordings.launches)
        assertTrue(actualRecordings.notificationOpens.isEmpty())
    }

    @Test
    fun `launches the App when the blank area right of the preview is tapped`() {
        val actualRecordings: RowRecordings = createRowRecordings()

        val actualDetailsBounds = composeRule.onNodeWithText(previewDetails(), useUnmergedTree = true).fetchSemanticsNode().boundsInRoot
        composeRule.onRoot().performTouchInput {
            click(Offset(x = actualDetailsBounds.right + 24f, y = actualDetailsBounds.center.y))
        }

        assertEquals(listOf(inputFavorite), actualRecordings.launches)
        assertTrue(actualRecordings.notificationOpens.isEmpty())
    }

    @Test
    fun `offers opening the preview's notification as a TalkBack action`() {
        val actualRecordings: RowRecordings = createRowRecordings()

        val actualActions: List<CustomAccessibilityAction> =
            composeRule.onNodeWithText(FAVORITE_NAME).fetchSemanticsNode().config[SemanticsActions.CustomActions]
        val actualOpenAction: CustomAccessibilityAction =
            actualActions.first { action -> action.label == getString(CoreUiR.string.notification_open) }
        actualOpenAction.action()

        assertEquals(listOf(inputNewest.key), actualRecordings.notificationOpens)
    }

    @Test
    fun `long-presses the row from its preview`() {
        val actualRecordings: RowRecordings = createRowRecordings()

        composeRule.onNodeWithText(previewContent(), useUnmergedTree = true).performTouchInput { longClick() }
        composeRule.waitForIdle()

        assertEquals(listOf(inputFavorite to MenuSuggestion.None), actualRecordings.longPresses)
    }

    @Test
    fun `dismisses a Folder preview's newest member notification when swiped`() {
        val actualRecordings: RowRecordings = createRowRecordings(favorite = inputFolder, isPopupSwipeEnabled = true)

        swipePreview(dx = -PREVIEW_SWIPE_PX)

        assertEquals(listOf(inputNewest.key), actualRecordings.notificationDismissals)
        assertTrue(actualRecordings.launches.isEmpty())
    }

    @Test
    fun `follows the finger with the preview before dismissing`() {
        createRowRecordings(isPopupSwipeEnabled = true)

        val actualStartBounds: Rect = previewBounds()
        composeRule.onRoot().performTouchInput {
            down(actualStartBounds.center)
            moveBy(delta = Offset(x = -PREVIEW_DRAG_PX, y = 0f))
        }
        composeRule.waitForIdle()

        assertEquals(actualStartBounds.left - PREVIEW_DRAG_PX, previewBounds().left, BOUNDS_TOLERANCE_PX)
    }

    @Test
    fun `dismisses the newest notification when the preview is swiped left`() {
        val actualRecordings: RowRecordings = createRowRecordings(isPopupSwipeEnabled = true)

        swipePreview(dx = -PREVIEW_SWIPE_PX)

        assertEquals(listOf(inputNewest.key), actualRecordings.notificationDismissals)
        assertTrue(actualRecordings.notificationOpens.isEmpty())
        assertTrue(actualRecordings.popupOpens.isEmpty())
    }

    @Test
    fun `dismisses the newest notification when the preview is swiped right`() {
        val actualRecordings: RowRecordings = createRowRecordings(isPopupSwipeEnabled = true)

        swipePreview(dx = PREVIEW_SWIPE_PX)

        assertEquals(listOf(inputNewest.key), actualRecordings.notificationDismissals)
        assertTrue(actualRecordings.popupOpens.isEmpty())
    }

    @Test
    fun `does not dismiss the preview on a vertical swipe`() {
        val actualRecordings: RowRecordings = createRowRecordings(isPopupSwipeEnabled = true)

        swipeFrom(center = previewBounds().center, dx = 0f, dy = -PREVIEW_SWIPE_PX)

        assertTrue(actualRecordings.notificationDismissals.isEmpty())
        assertTrue(actualRecordings.popupOpens.isEmpty())
    }

    @Test
    fun `does not dismiss while the row's long-press menu owns the gesture`() {
        val actualRecordings: RowRecordings = createRowRecordings(isPopupSwipeEnabled = true)

        composeRule.onRoot().performTouchInput {
            down(previewBounds().center)
            advanceEventTime(LONG_PRESS_MILLIS)
            moveBy(delta = Offset(x = -PREVIEW_SWIPE_PX, y = 0f))
            up()
        }
        composeRule.waitForIdle()

        assertEquals(listOf(inputFavorite to MenuSuggestion.None), actualRecordings.longPresses)
        assertTrue(actualRecordings.notificationDismissals.isEmpty())
    }

    @Test
    fun `does not dismiss a non-clearable notification from its preview or offer the action`() {
        val actualRecordings: RowRecordings = createRowRecordings(
            newest = inputNewest.copy(isClearable = false),
            isPopupSwipeEnabled = true
        )

        swipePreview(dx = -PREVIEW_SWIPE_PX)

        val actualActions: List<CustomAccessibilityAction> =
            composeRule.onNodeWithText(FAVORITE_NAME).fetchSemanticsNode().config[SemanticsActions.CustomActions]
        assertTrue(actualRecordings.notificationDismissals.isEmpty())
        assertTrue(actualActions.none { action -> action.label == getString(CoreUiR.string.notification_dismiss) })
    }

    @Test
    fun `offers dismissing the preview's notification as a TalkBack action`() {
        val actualRecordings: RowRecordings = createRowRecordings()

        val actualActions: List<CustomAccessibilityAction> =
            composeRule.onNodeWithText(FAVORITE_NAME).fetchSemanticsNode().config[SemanticsActions.CustomActions]
        val actualDismissAction: CustomAccessibilityAction =
            actualActions.first { action -> action.label == getString(CoreUiR.string.notification_dismiss) }
        actualDismissAction.action()

        assertEquals(listOf(inputNewest.key), actualRecordings.notificationDismissals)
    }

    @Test
    fun `opens the Pop-up when the row outside the preview is swiped`() {
        val actualRecordings: RowRecordings = createRowRecordings(isPopupSwipeEnabled = true)

        swipeRow(dx = PREVIEW_SWIPE_PX)

        assertEquals(listOf(inputFavorite), actualRecordings.popupOpens)
        assertTrue(actualRecordings.notificationDismissals.isEmpty())
    }

    @Test
    fun `keeps the preview shown but inert while editing Favorites`() {
        val actualRecordings: RowRecordings = createRowRecordings(isEditingFavorites = true)

        composeRule.onNodeWithText(previewContent(), useUnmergedTree = true).assertIsDisplayed()
        composeRule.onNodeWithText(previewContent(), useUnmergedTree = true).performClick()

        assertTrue(actualRecordings.notificationOpens.isEmpty())
    }

    /** Composes a Favorite row with a [RowRecordings] recording every item action. */
    private fun createRowRecordings(
        favorite: Launchable = inputFavorite,
        newest: NotificationSnapshot = inputNewest,
        isPopupSwipeEnabled: Boolean = false,
        isEditingFavorites: Boolean = false
    ): RowRecordings {
        val actualRecordings: RowRecordings = RowRecordings()
        setFavoriteWithPreview(
            favorite = favorite,
            newest = newest,
            itemActions = actualRecordings.toItemActions(),
            isPopupSwipeEnabled = isPopupSwipeEnabled,
            isEditingFavorites = isEditingFavorites
        )
        return actualRecordings
    }

    private fun swipePreview(dx: Float) {
        swipeFrom(center = previewBounds().center, dx = dx)
    }

    private fun previewBounds(): Rect = composeRule
        .onNodeWithText(previewContent(), useUnmergedTree = true)
        .fetchSemanticsNode()
        .boundsInRoot

    private fun swipeRow(dx: Float) {
        val actualNameBounds: Rect = composeRule
            .onAllNodesWithText(FAVORITE_NAME, useUnmergedTree = true)
            .onFirst()
            .fetchSemanticsNode()
            .boundsInRoot
        swipeFrom(center = actualNameBounds.center, dx = dx)
    }

    private fun swipeFrom(center: Offset, dx: Float, dy: Float = 0f) {
        composeRule.onRoot().performTouchInput {
            swipe(start = center, end = center + Offset(x = dx, y = dy))
        }
        composeRule.waitForIdle()
    }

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
