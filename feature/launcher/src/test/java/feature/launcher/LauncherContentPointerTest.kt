package feature.launcher

import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.ComposeContentTestRule
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.performMouseInput
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.rightClick
import core.data.launchables.model.Launchable
import core.data.launchables.model.LaunchableGroup
import core.data.notifications.NotificationPreview
import core.data.testing.TEST_NOW_EPOCH_MS
import core.data.testing.TEST_SDK
import core.data.testing.createNotificationSnapshot
import core.ui.composables.MenuSuggestion
import core.ui.composables.getString
import core.ui.testing.createFavorite
import core.ui.testing.createLauncherItemActions
import core.ui.testing.createLongPressRecordingActions
import core.ui.testing.testFirstApp
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

private const val SCROLLABLE_APP_COUNT: Int = 40
private const val PREVIEW_SCROLL_APP_COUNT: Int = 12
private const val MOUSE_WHEEL_DELTA: Float = 500f
private const val DRAG_DISTANCE_PX: Float = 240f

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [TEST_SDK])
class LauncherContentPointerTest {
    @get:Rule
    val composeRule: ComposeContentTestRule = createComposeRule()

    @Test
    fun `a secondary click opens the long-press menu on a Favourite row`() {
        val actualLongPresses: MutableList<Pair<Launchable, MenuSuggestion>> = mutableListOf()
        composeRule.setHomeFavoriteRows(
            favorites = listOf(testFirstApp),
            itemActions = createLongPressRecordingActions(actualLongPresses = actualLongPresses)
        )
        composeRule.onAllNodesWithText("Alpha").onFirst().performMouseInput { rightClick() }
        assertEquals(listOf(testFirstApp to MenuSuggestion.None), actualLongPresses)
    }

    @Test
    fun `a secondary click does not open a menu while widgets are edited`() {
        assertHomeFavouriteIgnoresSecondaryClick(isEditingWidgets = true)
    }

    @Test
    fun `a secondary click does not open a menu while widgets are resized`() {
        assertHomeFavouriteIgnoresSecondaryClick(isResizing = true)
    }

    @Test
    fun `the mouse wheel scrolls Home`() {
        val inputFavorites: List<Launchable> = createScrollableApps()
        val inputLazyListState: LazyListState = LazyListState()
        composeRule.setHomeFavoriteRows(
            favorites = inputFavorites,
            itemActions = createLauncherItemActions(),
            lazyListState = inputLazyListState
        )
        assertMouseWheelScrolls(lazyListState = inputLazyListState, firstFavoriteLabel = inputFavorites.first().name)
    }

    @Test
    fun `the mouse wheel scrolls the App List`() {
        val inputApps: List<Launchable> = createScrollableApps()
        val inputLazyListState: LazyListState = LazyListState()
        composeRule.setLauncherAppListContent(
            itemActions = createLauncherItemActions(),
            appList = listOf(LaunchableGroup.InitialGroup(label = "A", items = inputApps)),
            lazyListState = inputLazyListState
        )
        assertMouseWheelScrolls(lazyListState = inputLazyListState, firstFavoriteLabel = inputApps.first().name)
    }

    @Test
    fun `keeps Home's scroll position when notification previews arrive`() {
        val inputFavorites: List<Launchable> = createScrollableApps(count = PREVIEW_SCROLL_APP_COUNT)
        val inputLazyListState: LazyListState = LazyListState()
        var actualHome: LauncherUiState.Home by mutableStateOf(
            createHomeState(
                favorites = inputFavorites,
                lazyListState = inputLazyListState,
                nowMillis = TEST_NOW_EPOCH_MS
            )
        )
        composeRule.setContent {
            LauncherHomeTestContent(
                home = actualHome,
                itemActions = createLauncherItemActions(),
                isPopupSwipeEnabled = false
            )
        }
        composeRule.waitForIdle()
        composeRule.onAllNodesWithText(inputFavorites.first().name).onFirst().performMouseInput {
            moveTo(center)
            scroll(delta = MOUSE_WHEEL_DELTA)
        }
        composeRule.waitForIdle()
        val actualFirstVisibleItemIndex: Int = inputLazyListState.firstVisibleItemIndex
        val actualFirstVisibleItemOffset: Int = inputLazyListState.firstVisibleItemScrollOffset
        assertTrue(actualFirstVisibleItemIndex > 0 || actualFirstVisibleItemOffset > 0)

        composeRule.runOnIdle {
            actualHome = actualHome.copy(notifications = actualHome.notifications.copy(previews = notificationPreviews(inputFavorites)))
        }
        composeRule.waitForIdle()

        assertEquals(actualFirstVisibleItemIndex, inputLazyListState.firstVisibleItemIndex)
        assertEquals(actualFirstVisibleItemOffset, inputLazyListState.firstVisibleItemScrollOffset)
    }

    @Test
    fun `shows working drag handles in Edit Favorites with notification previews`() {
        val inputFavorites: List<Launchable> = listOf(createFavorite(1), createFavorite(2), createFavorite(3))
        val actualMoves: MutableList<Pair<Int, Int>> = mutableListOf()
        composeRule.setHomeFavoriteRows(
            favorites = inputFavorites,
            itemActions = createLauncherItemActions(),
            isEditingFavorites = true,
            notificationPreviews = notificationPreviews(inputFavorites),
            nowMillis = TEST_NOW_EPOCH_MS,
            onFavoriteMoved = { fromIndex: Int, toIndex: Int -> actualMoves += fromIndex to toIndex }
        )
        val reorderLabel: String = getString(R.string.reorder_favorite, inputFavorites.first().name)
        composeRule.onNodeWithContentDescription(reorderLabel).assertIsDisplayed()

        composeRule.onNodeWithContentDescription(reorderLabel).performTouchInput {
            down(center)
            advanceEventTime(50)
            moveBy(delta = Offset(x = 0f, y = DRAG_DISTANCE_PX / 4), delayMillis = 50)
            moveBy(delta = Offset(x = 0f, y = DRAG_DISTANCE_PX / 4), delayMillis = 50)
            moveBy(delta = Offset(x = 0f, y = DRAG_DISTANCE_PX / 4), delayMillis = 50)
            moveBy(delta = Offset(x = 0f, y = DRAG_DISTANCE_PX / 4), delayMillis = 50)
            up()
        }
        composeRule.waitForIdle()

        assertTrue(actualMoves.isNotEmpty())
    }

    private fun notificationPreviews(favorites: List<Launchable>): Map<String, NotificationPreview> = favorites.associate { favorite ->
        favorite.key to NotificationPreview(
            newest = createNotificationSnapshot(packageName = "com.example.preview", postTime = TEST_NOW_EPOCH_MS),
            olderCount = 0
        )
    }

    private fun assertMouseWheelScrolls(lazyListState: LazyListState, firstFavoriteLabel: String) {
        composeRule.waitForIdle()
        val inputInitialItemIndex: Int = lazyListState.firstVisibleItemIndex
        val inputInitialItemOffset: Int = lazyListState.firstVisibleItemScrollOffset
        composeRule.onAllNodesWithText(firstFavoriteLabel).onFirst().performMouseInput {
            moveTo(center)
            scroll(delta = MOUSE_WHEEL_DELTA)
        }
        composeRule.waitForIdle()
        assertTrue(
            lazyListState.firstVisibleItemIndex > inputInitialItemIndex ||
                lazyListState.firstVisibleItemScrollOffset > inputInitialItemOffset
        )
    }

    private fun createScrollableApps(count: Int = SCROLLABLE_APP_COUNT): List<Launchable> = (1..count).map { index: Int ->
        createFavorite(index = index)
    }

    private fun assertHomeFavouriteIgnoresSecondaryClick(isResizing: Boolean = false, isEditingWidgets: Boolean = false) {
        val actualLongPresses: MutableList<Launchable> = mutableListOf()
        composeRule.setHomeFavoriteRows(
            favorites = listOf(testFirstApp),
            itemActions = createLauncherItemActions().copy(onItemLongPress = { item, _ -> actualLongPresses += item }),
            isResizing = isResizing,
            isEditingWidgets = isEditingWidgets
        )
        composeRule.onAllNodesWithText("Alpha").onFirst().performMouseInput { rightClick() }
        composeRule.waitForIdle()
        assertTrue(actualLongPresses.isEmpty())
    }
}
