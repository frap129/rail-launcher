package feature.launcher

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsNode
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsFocused
import androidx.compose.ui.test.assertTouchHeightIsEqualTo
import androidx.compose.ui.test.assertTouchWidthIsEqualTo
import androidx.compose.ui.test.click
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.junit4.ComposeContentTestRule
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.longClick
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipe
import core.data.apps.model.App
import core.data.folders.Folder
import core.data.launchables.model.Launchable
import core.data.launchables.model.LaunchableGroup
import core.data.notifications.NotificationAction
import core.data.notifications.NotificationIdentity
import core.data.notifications.NotificationPreview
import core.data.notifications.NotificationSnapshot
import core.data.notifications.identity
import core.data.testing.TEST_NOTIFICATION_REPLY_TEXT
import core.data.testing.TEST_NOW_EPOCH_MS
import core.data.testing.TEST_SDK
import core.data.testing.createApp
import core.data.testing.createNotificationSnapshot
import core.ui.R as CoreUiR
import core.ui.composables.LAUNCHER_ROW_TEST_MODIFIER
import core.ui.composables.LauncherItemActions
import core.ui.composables.MenuSuggestion
import core.ui.composables.getString
import core.ui.composables.launchableIconSize
import core.ui.layout.minTouchTargetSize
import core.ui.notifications.NotificationPreviews
import core.ui.notifications.NotificationReply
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
private const val REPLYABLE_PACKAGE_NAME: String = "com.example.mail"
private const val REPLYABLE_NAME: String = "Mail"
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

/** What a composed Home or App List row recorded from its item actions. */
private class RowRecordings {
    val launches: MutableList<Launchable> = mutableListOf()
    val notificationOpens: MutableList<String> = mutableListOf()
    val notificationDismissals: MutableList<String> = mutableListOf()
    val notificationReplies: MutableList<NotificationReply> = mutableListOf()
    val popupOpens: MutableList<Launchable> = mutableListOf()
    val longPresses: MutableList<Pair<Launchable, MenuSuggestion>> = mutableListOf()

    fun toItemActions(): LauncherItemActions = createLauncherItemActions().copy(
        onItemTap = { launchable, _ -> launches += launchable },
        onItemLongPress = { launchable, suggestion -> longPresses += launchable to suggestion },
        onItemOpenPopup = { launchable, _ -> popupOpens += launchable },
        onOpenNotification = { key -> notificationOpens += key },
        onDismissNotification = { key -> notificationDismissals += key },
        onReplyNotification = { reply -> notificationReplies += reply }
    )
}

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [TEST_SDK])
class NotificationPreviewTest {
    @get:Rule
    val composeRule: ComposeContentTestRule = createComposeRule()

    private val inputFavorite: App = createApp(name = FAVORITE_NAME, packageName = FAVORITE_PACKAGE_NAME)
    private val inputReplyableFavorite: App = createApp(name = REPLYABLE_NAME, packageName = REPLYABLE_PACKAGE_NAME)
    private val inputFolder: Folder = Folder(folderId = 1L, name = FOLDER_NAME)
    private val inputNewest: NotificationSnapshot = createPreviewSnapshot()
    private val inputReplyableNewest: NotificationSnapshot = createPreviewSnapshot().withReplyAction()
    private val inputSecondReplyableNewest: NotificationSnapshot =
        createPreviewSnapshot(packageName = REPLYABLE_PACKAGE_NAME).withReplyAction()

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

        val actualActions: List<CustomAccessibilityAction> = previewActions()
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

        val actualActions: List<CustomAccessibilityAction> = previewActions()
        assertTrue(actualRecordings.notificationDismissals.isEmpty())
        assertTrue(actualActions.none { action -> action.label == getString(CoreUiR.string.notification_dismiss) })
    }

    @Test
    fun `offers dismissing the preview's notification as a TalkBack action`() {
        val actualRecordings: RowRecordings = createRowRecordings()

        val actualActions: List<CustomAccessibilityAction> = previewActions()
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
    fun `offers no reply affordance when the newest notification accepts no reply`() {
        createRowRecordings()

        composeRule.onNodeWithContentDescription(getString(CoreUiR.string.notification_reply)).assertDoesNotExist()
        val actualActions: List<CustomAccessibilityAction> = previewActions()
        assertTrue(actualActions.none { action -> action.label == getString(CoreUiR.string.notification_reply) })
    }

    @Test
    fun `offers a labelled reply button that meets the minimum touch target`() {
        createRowRecordings(newest = inputReplyableNewest)

        val actualAffordance = composeRule.onNodeWithContentDescription(getString(CoreUiR.string.notification_reply))
        actualAffordance.assertIsDisplayed()
        actualAffordance.assert(SemanticsMatcher.expectValue(SemanticsProperties.Role, Role.Button))
        actualAffordance.assertTouchWidthIsEqualTo(minTouchTargetSize)
        actualAffordance.assertTouchHeightIsEqualTo(minTouchTargetSize)
    }

    @Test
    fun `keeps a preview row the same height with and without the reply affordance`() {
        setFavoriteWithPreview(
            favorites = listOf(inputFavorite, inputReplyableFavorite),
            previews = listOf(
                NotificationPreview(newest = inputNewest, olderCount = OLDER_COUNT),
                NotificationPreview(newest = inputSecondReplyableNewest, olderCount = OLDER_COUNT)
            )
        )

        val actualPlainHeight: Float = composeRule.onNodeWithText(FAVORITE_NAME).fetchSemanticsNode().boundsInRoot.height
        val actualReplyHeight: Float = composeRule.onNodeWithText(REPLYABLE_NAME).fetchSemanticsNode().boundsInRoot.height
        val actualAffordanceHeight: Float = composeRule
            .onNodeWithContentDescription(getString(CoreUiR.string.notification_reply))
            .fetchSemanticsNode()
            .boundsInRoot
            .height
        val expectedMaxAffordanceHeight: Float = with(composeRule.density) { launchableIconSize.toPx() }

        assertEquals(actualPlainHeight, actualReplyHeight, BOUNDS_TOLERANCE_PX)
        assertTrue(actualAffordanceHeight <= expectedMaxAffordanceHeight)
    }

    @Test
    fun `launches the App when the name line beside the reply affordance is tapped`() {
        val actualRecordings: RowRecordings = createRowRecordings(newest = inputReplyableNewest)
        val actualNameBounds: Rect = composeRule
            .onAllNodesWithText(FAVORITE_NAME, useUnmergedTree = true)
            .onFirst()
            .fetchSemanticsNode()
            .boundsInRoot
        val actualAffordanceBounds: Rect = composeRule
            .onNodeWithContentDescription(getString(CoreUiR.string.notification_reply))
            .fetchSemanticsNode()
            .boundsInRoot

        composeRule.onRoot().performTouchInput {
            click(Offset(x = actualAffordanceBounds.left - 8f, y = actualNameBounds.center.y))
        }

        assertEquals(listOf(inputFavorite), actualRecordings.launches)
        assertTrue(actualRecordings.notificationOpens.isEmpty())
        composeRule.onNode(hasSetTextAction()).assertDoesNotExist()
    }

    @Test
    fun `offers no reply affordance while editing Favorites`() {
        createRowRecordings(newest = inputReplyableNewest, isEditingFavorites = true)

        composeRule.onNodeWithContentDescription(getString(CoreUiR.string.notification_reply)).assertDoesNotExist()
    }

    @Test
    fun `sends the reply text from Home`() {
        val actualRecordings: RowRecordings = createRowRecordings(newest = inputReplyableNewest)

        composeRule.onNodeWithContentDescription(getString(CoreUiR.string.notification_reply)).performClick()
        composeRule.onNode(hasSetTextAction()).performTextInput(TEST_NOTIFICATION_REPLY_TEXT)
        composeRule.onNodeWithContentDescription(getString(CoreUiR.string.notification_send)).performClick()

        assertEquals(
            listOf(
                NotificationReply(
                    identity = inputReplyableNewest.identity,
                    actionIndex = 0,
                    text = TEST_NOTIFICATION_REPLY_TEXT
                )
            ),
            actualRecordings.notificationReplies
        )
        assertTrue(actualRecordings.notificationOpens.isEmpty())
    }

    @Test
    fun `sends the reply through the newest notification's reply action index`() {
        val inputReplyAtSecond: NotificationSnapshot = inputNewest.withReplyAction(
            leadingActions = listOf(NotificationAction(label = getString(CoreUiR.string.notification_open), hasRemoteInput = false))
        )
        val actualRecordings: RowRecordings = createRowRecordings(newest = inputReplyAtSecond)

        composeRule.onNodeWithContentDescription(getString(CoreUiR.string.notification_reply)).performClick()
        composeRule.onNode(hasSetTextAction()).performTextInput(TEST_NOTIFICATION_REPLY_TEXT)
        composeRule.onNodeWithContentDescription(getString(CoreUiR.string.notification_send)).performClick()

        assertEquals(
            listOf(
                NotificationReply(
                    identity = inputReplyAtSecond.identity,
                    actionIndex = 1,
                    text = TEST_NOTIFICATION_REPLY_TEXT
                )
            ),
            actualRecordings.notificationReplies
        )
    }

    @Test
    fun `replies to a Folder preview's newest member notification`() {
        val actualRecordings: RowRecordings = createRowRecordings(favorite = inputFolder, newest = inputReplyableNewest)

        composeRule.onNodeWithContentDescription(getString(CoreUiR.string.notification_reply)).performClick()
        composeRule.onNode(hasSetTextAction()).performTextInput(TEST_NOTIFICATION_REPLY_TEXT)
        composeRule.onNodeWithContentDescription(getString(CoreUiR.string.notification_send)).performClick()

        assertEquals(
            listOf(
                NotificationReply(
                    identity = inputReplyableNewest.identity,
                    actionIndex = 0,
                    text = TEST_NOTIFICATION_REPLY_TEXT
                )
            ),
            actualRecordings.notificationReplies
        )
        assertTrue(actualRecordings.launches.isEmpty())
    }

    @Test
    fun `shows Sent once the reply is delivered`() {
        var actualSentNotifications: Set<NotificationIdentity> by mutableStateOf(emptySet())
        val actualRecordings: RowRecordings = RowRecordings()
        setFavoriteWithPreview(
            newest = inputReplyableNewest,
            itemActions = actualRecordings.toItemActions(),
            sentNotifications = { actualSentNotifications }
        )

        composeRule.onNodeWithContentDescription(getString(CoreUiR.string.notification_reply)).performClick()
        composeRule.onNode(hasSetTextAction()).performTextInput(TEST_NOTIFICATION_REPLY_TEXT)
        composeRule.runOnIdle { actualSentNotifications = setOf(inputReplyableNewest.identity) }

        composeRule.onNodeWithText(getString(CoreUiR.string.notification_sent)).assertIsDisplayed()
        val actualSentNode: SemanticsNode =
            composeRule.onNodeWithText(getString(CoreUiR.string.notification_sent), useUnmergedTree = true).fetchSemanticsNode()
        assertEquals(LiveRegionMode.Polite, actualSentNode.config[SemanticsProperties.LiveRegion])
        composeRule.onNode(hasSetTextAction()).assertDoesNotExist()
    }

    @Test
    fun `offers replying to the preview's notification as a TalkBack action`() {
        createRowRecordings(newest = inputReplyableNewest)

        val actualActions: List<CustomAccessibilityAction> = previewActions()
        val actualReplyAction: CustomAccessibilityAction =
            actualActions.first { action -> action.label == getString(CoreUiR.string.notification_reply) }
        actualReplyAction.action()

        composeRule.onNode(hasSetTextAction()).assertIsDisplayed()
    }

    @Test
    fun `closes the reply field when a newer post arrives under the same key`() {
        var actualNewest: NotificationSnapshot by mutableStateOf(inputReplyableNewest)
        var actualSentNotifications: Set<NotificationIdentity> by mutableStateOf(setOf(inputReplyableNewest.identity))
        val actualRecordings: RowRecordings = RowRecordings()
        setFavoriteWithPreview(
            newest = inputReplyableNewest,
            itemActions = actualRecordings.toItemActions(),
            notificationPreviews = {
                mapOf(inputFavorite.key to NotificationPreview(newest = actualNewest, olderCount = OLDER_COUNT))
            },
            sentNotifications = { actualSentNotifications }
        )

        composeRule.onNodeWithContentDescription(getString(CoreUiR.string.notification_reply)).performClick()
        composeRule.onNodeWithText(getString(CoreUiR.string.notification_sent)).assertIsDisplayed()
        composeRule.runOnIdle {
            actualNewest = inputReplyableNewest.copy(postTime = inputReplyableNewest.postTime + 1)
            actualSentNotifications = emptySet()
        }

        assertEquals(inputReplyableNewest.key, actualNewest.key)
        composeRule.onNodeWithText(getString(CoreUiR.string.notification_sent)).assertDoesNotExist()
        composeRule.onNodeWithContentDescription(getString(CoreUiR.string.notification_reply)).performClick()
        composeRule.onNode(hasSetTextAction()).assertIsDisplayed()
    }

    @Test
    fun `closes the reply field when the notification disappears`() {
        var actualPreviews: Map<String, NotificationPreview> by mutableStateOf(
            mapOf(inputFavorite.key to NotificationPreview(newest = inputReplyableNewest, olderCount = OLDER_COUNT))
        )
        val actualRecordings: RowRecordings = RowRecordings()
        setFavoriteWithPreview(
            newest = inputReplyableNewest,
            itemActions = actualRecordings.toItemActions(),
            notificationPreviews = { actualPreviews }
        )

        composeRule.onNodeWithContentDescription(getString(CoreUiR.string.notification_reply)).performClick()
        composeRule.onNode(hasSetTextAction()).assertIsFocused()
        composeRule.runOnIdle { actualPreviews = emptyMap() }

        composeRule.onNode(hasSetTextAction()).assertDoesNotExist()
        composeRule.onNodeWithContentDescription(getString(CoreUiR.string.notification_reply)).assertDoesNotExist()
    }

    @Test
    fun `keeps the preview shown but inert while editing Favorites`() {
        val actualRecordings: RowRecordings = createRowRecordings(isEditingFavorites = true)

        composeRule.onNodeWithText(previewContent(), useUnmergedTree = true).assertIsDisplayed()
        composeRule.onNodeWithText(previewContent(), useUnmergedTree = true).performClick()

        assertTrue(actualRecordings.notificationOpens.isEmpty())
    }

    @Test
    fun `shows an App List row's notification preview with its age and older count`() {
        setAppListRowWithPreview()

        composeRule.onNodeWithText(previewContent()).assertIsDisplayed()
        composeRule.onNodeWithText(previewDetails()).assertIsDisplayed()
    }

    @Test
    fun `opens the newest notification when an App List preview is tapped`() {
        val actualRecordings: RowRecordings = RowRecordings()
        setAppListRowWithPreview(itemActions = actualRecordings.toItemActions())

        composeRule.onNodeWithText(previewContent(), useUnmergedTree = true).performClick()

        assertEquals(listOf(inputNewest.key), actualRecordings.notificationOpens)
        assertTrue(actualRecordings.launches.isEmpty())
    }

    @Test
    fun `dismisses the newest notification when an App List preview is swiped`() {
        val actualRecordings: RowRecordings = RowRecordings()
        setAppListRowWithPreview(itemActions = actualRecordings.toItemActions())

        swipePreview(dx = -PREVIEW_SWIPE_PX)

        assertEquals(listOf(inputNewest.key), actualRecordings.notificationDismissals)
        assertTrue(actualRecordings.launches.isEmpty())
        assertTrue(actualRecordings.notificationOpens.isEmpty())
    }

    @Test
    fun `replies to an App List preview's newest notification`() {
        val actualRecordings: RowRecordings = RowRecordings()
        setAppListRowWithPreview(itemActions = actualRecordings.toItemActions(), newest = inputReplyableNewest)

        composeRule.onNodeWithContentDescription(getString(CoreUiR.string.notification_reply)).performClick()
        composeRule.onNode(hasSetTextAction()).performTextInput(TEST_NOTIFICATION_REPLY_TEXT)
        composeRule.onNodeWithContentDescription(getString(CoreUiR.string.notification_send)).performClick()

        assertEquals(
            listOf(
                NotificationReply(
                    identity = inputReplyableNewest.identity,
                    actionIndex = 0,
                    text = TEST_NOTIFICATION_REPLY_TEXT
                )
            ),
            actualRecordings.notificationReplies
        )
        assertTrue(actualRecordings.launches.isEmpty())
    }

    /** Composes [inputFavorite] as an App List row with [newest]'s preview. */
    private fun setAppListRowWithPreview(
        itemActions: LauncherItemActions = createLauncherItemActions(),
        newest: NotificationSnapshot = inputNewest
    ) {
        composeRule.setLauncherAppListContent(
            itemActions = itemActions,
            appList = listOf(LaunchableGroup.InitialGroup(label = "M", items = listOf(inputFavorite))),
            notifications = NotificationPreviews(
                previews = mapOf(inputFavorite.key to NotificationPreview(newest = newest, olderCount = OLDER_COUNT)),
                nowMillis = TEST_NOW_EPOCH_MS
            )
        )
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
            favorites = listOf(favorite),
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
        favorites: List<Launchable> = listOf(inputFavorite),
        newest: NotificationSnapshot = inputNewest,
        previews: List<NotificationPreview> = favorites.map { NotificationPreview(newest = newest, olderCount = OLDER_COUNT) },
        itemActions: LauncherItemActions = createLauncherItemActions(),
        isPopupSwipeEnabled: Boolean = false,
        isEditingFavorites: Boolean = false,
        notificationPreviews: () -> Map<String, NotificationPreview> = {
            favorites.zip(previews).associate { (favorite, preview) -> favorite.key to preview }
        },
        sentNotifications: () -> Set<NotificationIdentity> = { emptySet() }
    ) {
        require(favorites.size == previews.size) { "Every Favorite needs one preview" }
        composeRule.setContent {
            LauncherHomeTestContent(
                modifier = LAUNCHER_ROW_TEST_MODIFIER,
                home = createHomeState(
                    favorites = favorites,
                    isEditingFavorites = isEditingFavorites,
                    notificationPreviews = notificationPreviews(),
                    sentNotifications = sentNotifications(),
                    nowMillis = TEST_NOW_EPOCH_MS
                ),
                itemActions = itemActions,
                isPopupSwipeEnabled = isPopupSwipeEnabled
            )
        }
    }

    private fun createPreviewSnapshot(packageName: String = FAVORITE_PACKAGE_NAME): NotificationSnapshot = createNotificationSnapshot(
        packageName = packageName,
        postTime = TEST_NOW_EPOCH_MS - PREVIEW_AGE_MINUTES * MILLIS_PER_MINUTE,
        body = PREVIEW_BODY
    )

    private fun NotificationSnapshot.withReplyAction(leadingActions: List<NotificationAction> = emptyList()): NotificationSnapshot = copy(
        actions = leadingActions + NotificationAction(
            label = getString(CoreUiR.string.notification_reply),
            hasRemoteInput = true
        )
    )

    private fun previewContent(body: String = PREVIEW_BODY): String =
        getString(CoreUiR.string.notification_preview_content, PREVIEW_TITLE, body)

    private fun previewDetails(): String = getString(
        CoreUiR.string.notification_preview_older,
        getString(CoreUiR.string.notification_age_minutes, PREVIEW_AGE_MINUTES),
        OLDER_COUNT
    )

    private fun previewAnnouncement(): String = getString(CoreUiR.string.launcher_item_description, previewContent(), previewDetails())

    private fun previewActions(): List<CustomAccessibilityAction> =
        composeRule.onNodeWithText(FAVORITE_NAME).fetchSemanticsNode().config[SemanticsActions.CustomActions]
}
