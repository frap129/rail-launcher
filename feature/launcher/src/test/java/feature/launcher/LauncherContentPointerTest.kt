package feature.launcher

import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.click
import androidx.compose.ui.test.doubleClick
import androidx.compose.ui.test.junit4.ComposeContentTestRule
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.longClick
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performMouseInput
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.rightClick
import core.data.folders.Folder
import core.data.launchables.model.Launchable
import core.data.launchables.model.LaunchableGroup
import core.data.notifications.NotificationPreview
import core.data.testing.TEST_NOW_EPOCH_MS
import core.data.testing.TEST_SDK
import core.data.testing.createNotificationSnapshot
import core.ui.composables.MenuSuggestion
import core.ui.composables.getString
import core.ui.gestures.EmptyAreaActions
import core.ui.layout.HomeEditMode
import core.ui.testing.createFavorite
import core.ui.testing.createLauncherItemActions
import core.ui.testing.createLongPressRecordingActions
import core.ui.testing.testFirstApp
import core.ui.widgets.HEADER_TIME_TEXT
import core.ui.widgets.HeaderLineModel
import core.ui.widgets.HeaderTapTarget
import core.ui.widgets.WidgetAreaActions
import core.ui.widgets.WidgetAreaLayout
import core.ui.widgets.WidgetAreaState
import core.ui.widgets.WidgetPlaceModel
import core.ui.widgets.createHeaderModel
import core.ui.widgets.widgetAreaActions
import io.mockk.clearMocks
import io.mockk.verify
import kotlinx.coroutines.flow.MutableStateFlow
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

private const val SCROLLABLE_APP_COUNT: Int = 40
private const val HEADER_PLACE_ID: Long = 1L
private const val HEADER_WIDGET_ID: Long = 1L
private const val STACK_PLACE_ID: Long = 2L
private const val STACK_FIRST_WIDGET_ID: Long = 1L
private const val STACK_SECOND_WIDGET_ID: Long = 2L
private const val STACK_SECOND_TIME_TEXT: String = "13:34"
private const val STACK_HEIGHT_DP: Int = 160
private const val STACK_PAGE_COUNT: Int = 2
private const val GAP_BEYOND_DATE_PX: Float = 100f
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
    fun `long-pressing Home's empty area opens its menu`() {
        var actualLongPressCount: Int = 0
        composeRule.setHomeFavoriteRows(
            favorites = emptyList(),
            emptyAreaActions = EmptyAreaActions(onDoubleTap = {}, onLongPress = { actualLongPressCount++ })
        )

        composeRule.onNodeWithTag(LAUNCHER_HOME_TEST_TAG).performTouchInput { longClick() }

        assertEquals(1, actualLongPressCount)
    }

    @Test
    fun `keeps Home's long press while the double tap is disabled`() {
        var actualLongPressCount: Int = 0
        var actualDoubleTapCount: Int = 0
        composeRule.setHomeFavoriteRows(
            favorites = emptyList(),
            emptyAreaActions = EmptyAreaActions(
                onDoubleTap = { actualDoubleTapCount++ },
                onLongPress = { actualLongPressCount++ },
                isDoubleTapArmed = false
            )
        )

        composeRule.onNodeWithTag(LAUNCHER_HOME_TEST_TAG).performTouchInput { longClick() }
        composeRule.onNodeWithTag(LAUNCHER_HOME_TEST_TAG).performTouchInput { doubleClick() }

        assertEquals(1, actualLongPressCount)
        assertEquals(0, actualDoubleTapCount)
    }

    @Test
    fun `does not run the lock action on a Home empty-area double tap while not armed`() {
        val mockViewModel: LauncherViewModel = createLauncherViewModelMock(
            inputUiState = MutableStateFlow(createHomeState(favorites = emptyList()))
        )
        composeRule.setLauncherContent(viewModel = mockViewModel, isArmed = false)
        clearMocks(mockViewModel, answers = false)

        composeRule.onNodeWithTag(LAUNCHER_HOME_TEST_TAG).performTouchInput { doubleClick() }
        composeRule.waitForIdle()

        verify(exactly = 0) { mockViewModel.onDoubleTapToSleep() }
    }

    @Test
    fun `does not run the lock action on an App List empty-area double tap while not armed`() {
        val mockViewModel: LauncherViewModel = createLauncherViewModelMock(
            inputUiState = MutableStateFlow(createAppListBrowsingState())
        )
        composeRule.setLauncherContent(viewModel = mockViewModel, isArmed = false)
        clearMocks(mockViewModel, answers = false)

        composeRule.onNodeWithTag(APP_LIST_TEST_TAG).performTouchInput { doubleClick() }
        composeRule.waitForIdle()

        verify(exactly = 0) { mockViewModel.onDoubleTapToSleep() }
    }

    @Test
    fun `does not run the lock action on a Search empty-area double tap while editing Widgets`() {
        val mockViewModel: LauncherViewModel = createLauncherViewModelMock(
            inputUiState = MutableStateFlow(createSearchState())
        )
        composeRule.setLauncherContent(viewModel = mockViewModel, homeEditMode = { HomeEditMode.Widgets })
        clearMocks(mockViewModel, answers = false)

        composeRule.onNodeWithTag(SEARCH_RESULTS_TEST_TAG).performTouchInput { doubleClick() }
        composeRule.waitForIdle()

        verify(exactly = 0) { mockViewModel.onDoubleTapToSleep() }
    }

    @Test
    fun `a Favourite row takes a double tap instead of Home's empty area`() {
        val actualRecorder: RowGestureRecorder = RowGestureRecorder()
        composeRule.setHomeFavoriteRows(
            favorites = listOf(testFirstApp),
            itemActions = createLauncherItemActions().copy(onItemTap = { _, _ -> actualRecorder.recordTap() }),
            emptyAreaActions = actualRecorder.emptyAreaActions
        )

        composeRule.assertRowTakesDoubleTap(
            row = { composeRule.onAllNodesWithText("Alpha").onFirst() },
            recorder = actualRecorder
        )
    }

    @Test
    fun `a Folder row takes a double tap instead of Home's empty area`() {
        val actualRecorder: RowGestureRecorder = RowGestureRecorder()
        val inputFolder: Folder = Folder(folderId = 1L, name = "Games")
        composeRule.setHomeFavoriteRows(
            favorites = listOf(inputFolder),
            itemActions = createLauncherItemActions().copy(onItemTap = { _, _ -> actualRecorder.recordTap() }),
            emptyAreaActions = actualRecorder.emptyAreaActions
        )

        composeRule.assertRowTakesDoubleTap(
            row = { composeRule.onAllNodesWithText(inputFolder.name).onFirst() },
            recorder = actualRecorder
        )
    }

    @Test
    fun `a double tap on a non-clickable part of the Header never reaches Home's empty area`() {
        // Arrange
        val actualRecorder: RowGestureRecorder = RowGestureRecorder()
        val inputDateText: String = "Tue 20 Oct"
        val inputHeaderPlace: WidgetPlaceModel = WidgetPlaceModel(
            id = HEADER_PLACE_ID,
            heightDp = null,
            widgets = listOf(
                createHeaderModel(
                    id = HEADER_WIDGET_ID,
                    timeText = HEADER_TIME_TEXT,
                    date = HeaderLineModel(
                        text = inputDateText,
                        spokenText = inputDateText,
                        tapTarget = HeaderTapTarget.None,
                        clickLabel = null
                    )
                )
            )
        )
        setHomeWithWidgetPlaces(
            places = listOf(inputHeaderPlace),
            emptyAreaActions = actualRecorder.emptyAreaActions
        )
        composeRule.waitForIdle()
        val inputHomeBounds: Rect =
            composeRule.onNodeWithTag(LAUNCHER_HOME_TEST_TAG).fetchSemanticsNode().boundsInRoot
        val inputDateBounds: Rect =
            composeRule.onAllNodesWithText(inputDateText, useUnmergedTree = true).onFirst().fetchSemanticsNode().boundsInRoot
        val inputGapPosition: Offset = Offset(
            x = inputDateBounds.right - inputHomeBounds.left + GAP_BEYOND_DATE_PX,
            y = inputDateBounds.center.y - inputHomeBounds.top
        )

        // Act
        composeRule.onNodeWithTag(LAUNCHER_HOME_TEST_TAG).performTouchInput { doubleClick(position = inputGapPosition) }

        // Assert
        assertEquals(0, actualRecorder.emptyAreaDoubleTapCount)
    }

    @Test
    fun `a double tap on the clickable Header time never reaches Home's empty area`() {
        // Arrange
        val actualRecorder: RowGestureRecorder = RowGestureRecorder()
        val actualTapTargets: MutableList<HeaderTapTarget> = mutableListOf()
        val inputHeaderPlace: WidgetPlaceModel = WidgetPlaceModel(
            id = HEADER_PLACE_ID,
            heightDp = null,
            widgets = listOf(
                createHeaderModel(
                    id = HEADER_WIDGET_ID,
                    timeText = HEADER_TIME_TEXT,
                    tapTarget = HeaderTapTarget.SystemAlarms,
                    clickLabel = core.ui.R.string.open_battery_usage
                )
            )
        )
        setHomeWithWidgetPlaces(
            places = listOf(inputHeaderPlace),
            emptyAreaActions = actualRecorder.emptyAreaActions,
            widgetAreaActions = widgetAreaActions().copy(onTapTarget = { target -> actualTapTargets += target })
        )

        // Act
        composeRule.onAllNodesWithText(HEADER_TIME_TEXT, useUnmergedTree = true).onFirst().performTouchInput { doubleClick() }

        // Assert
        assertEquals(0, actualRecorder.emptyAreaDoubleTapCount)
        assertEquals(listOf(HeaderTapTarget.SystemAlarms, HeaderTapTarget.SystemAlarms), actualTapTargets)
    }

    @Test
    fun `a double tap on a Widget Stack page never reaches Home's empty area`() {
        // Arrange
        val actualRecorder: RowGestureRecorder = RowGestureRecorder()
        setHomeWithWidgetPlaces(
            places = listOf(createStackPlace()),
            emptyAreaActions = actualRecorder.emptyAreaActions
        )

        // Act
        composeRule.onAllNodesWithText(HEADER_TIME_TEXT, useUnmergedTree = true).onFirst().performTouchInput { doubleClick() }

        // Assert
        assertEquals(0, actualRecorder.emptyAreaDoubleTapCount)
    }

    @Test
    fun `a double tap on the Widget Stack indicator never reaches Home's empty area`() {
        // Arrange
        val actualRecorder: RowGestureRecorder = RowGestureRecorder()
        setHomeWithWidgetPlaces(
            places = listOf(createStackPlace()),
            emptyAreaActions = actualRecorder.emptyAreaActions
        )
        composeRule.waitForIdle()

        // Act
        composeRule.onNodeWithContentDescription("Page 1 of $STACK_PAGE_COUNT").performTouchInput { doubleClick() }

        // Assert
        assertEquals(0, actualRecorder.emptyAreaDoubleTapCount)
    }

    @Test
    fun `keeps a Widget Stack page single tap and long press inside Home's empty area`() {
        // Arrange
        val actualTapTargets: MutableList<HeaderTapTarget> = mutableListOf()
        val actualHeaderLongPressIds: MutableList<Long> = mutableListOf()
        setHomeWithWidgetPlaces(
            places = listOf(createStackPlace()),
            emptyAreaActions = RowGestureRecorder().emptyAreaActions,
            widgetAreaActions = widgetAreaActions().copy(
                onTapTarget = { target -> actualTapTargets += target },
                onHeaderLongPress = { widgetId -> actualHeaderLongPressIds += widgetId }
            )
        )

        // Act
        composeRule.onAllNodesWithText(HEADER_TIME_TEXT, useUnmergedTree = true).onFirst().performTouchInput { click() }
        composeRule.onAllNodesWithText(HEADER_TIME_TEXT, useUnmergedTree = true).onFirst().performTouchInput { longClick() }

        // Assert
        assertEquals(listOf(HeaderTapTarget.SystemAlarms), actualTapTargets)
        assertEquals(listOf(STACK_FIRST_WIDGET_ID), actualHeaderLongPressIds)
    }

    @Test
    fun `a Favourite row takes a double tap while editing Favorites`() {
        var actualDoubleTapCount: Int = 0
        composeRule.setHomeFavoriteRows(
            favorites = listOf(testFirstApp),
            isEditingFavorites = true,
            emptyAreaActions = EmptyAreaActions(onDoubleTap = { actualDoubleTapCount++ })
        )

        composeRule.onAllNodesWithText("Alpha").onFirst().performTouchInput { doubleClick() }
        composeRule.waitForIdle()

        assertEquals(0, actualDoubleTapCount)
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

    private fun setHomeWithWidgetPlaces(
        places: List<WidgetPlaceModel>,
        emptyAreaActions: EmptyAreaActions,
        widgetAreaActions: WidgetAreaActions = widgetAreaActions()
    ) {
        composeRule.setContent {
            LauncherHomeTestContent(
                home = createHomeState(favorites = emptyList()),
                itemActions = createLauncherItemActions(),
                isPopupSwipeEnabled = false,
                emptyAreaActions = emptyAreaActions,
                widgetAreaState = WidgetAreaState(
                    places = places,
                    isLoaded = true,
                    layout = WidgetAreaLayout.Uncapped,
                    listState = LazyListState()
                ),
                widgetAreaActions = widgetAreaActions
            )
        }
    }

    private fun createStackPlace(): WidgetPlaceModel = WidgetPlaceModel(
        id = STACK_PLACE_ID,
        heightDp = STACK_HEIGHT_DP,
        widgets = listOf(
            createHeaderModel(
                id = STACK_FIRST_WIDGET_ID,
                timeText = HEADER_TIME_TEXT,
                tapTarget = HeaderTapTarget.SystemAlarms,
                clickLabel = core.ui.R.string.open_battery_usage
            ),
            createHeaderModel(
                id = STACK_SECOND_WIDGET_ID,
                timeText = STACK_SECOND_TIME_TEXT,
                tapTarget = HeaderTapTarget.SystemAlarms,
                clickLabel = core.ui.R.string.open_battery_usage
            )
        )
    )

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
