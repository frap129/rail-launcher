package feature.launcher

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.hapticfeedback.HapticFeedback
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.test.SemanticsNodeInteraction
import androidx.compose.ui.test.TouchInjectionScope
import androidx.compose.ui.test.click
import androidx.compose.ui.test.doubleClick
import androidx.compose.ui.test.junit4.ComposeContentTestRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import core.data.launchables.model.Launchable
import core.data.launchables.model.LaunchableGroup
import core.data.launchables.model.RecentlyInstalledSection
import core.data.notifications.NotificationIdentity
import core.data.notifications.NotificationPreview
import core.data.prefs.FloatingButtonCorner
import core.data.prefs.RailSide
import core.data.prefs.ScrubEdges
import core.data.prefs.SearchEngine
import core.data.search.SearchResult
import core.ui.GroupMark
import core.ui.IHomeIconsDrawn
import core.ui.composables.AppListRowState
import core.ui.composables.LAUNCHER_ROW_TEST_MODIFIER
import core.ui.composables.LauncherItemActions
import core.ui.composables.rowTestBackgroundColor
import core.ui.composables.scrollrail.RailBounds
import core.ui.composables.setLauncherRowTestContent
import core.ui.gestures.EmptyAreaActions
import core.ui.layout.HomeEditMode
import core.ui.layout.HomeHeightState
import core.ui.notifications.NotificationPreviews
import core.ui.popups.PopupButtonAnchor
import core.ui.popups.PopupPlacementAnchor
import core.ui.popups.PopupRowAnchor
import core.ui.search.ContactRowAction
import core.ui.search.SearchOptions
import core.ui.testing.createAppListRowState
import core.ui.testing.createLauncherItemActions
import core.ui.testing.createResolvedAppearance
import core.ui.testing.createTestAppList
import core.ui.theme.LocalResolvedAppearance
import core.ui.widgets.MediaPlayerUiState
import core.ui.widgets.ResizeState
import core.ui.widgets.WidgetAreaActions
import core.ui.widgets.WidgetAreaLayout
import core.ui.widgets.WidgetAreaState
import core.ui.widgets.WidgetAreaUi
import core.ui.widgets.widgetAreaActions
import feature.launcher.widgets.WidgetAreaViewModel
import feature.launcher.widgets.createWidgetAreaViewModelMock
import io.mockk.every
import io.mockk.mockk
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.flowOf
import org.junit.Assert.assertEquals

/** The empty-area actions a launcher-content test composes without counting double taps. */
internal val defaultEmptyAreaActions: EmptyAreaActions = EmptyAreaActions(onDoubleTap = {})

internal const val FLOATING_BUTTON_SWIPE_DRAG_DP: Float = 120f
internal const val FLOATING_BUTTON_SWIPE_BELOW_THRESHOLD_DP: Float = 80f
internal const val FLOATING_BUTTON_SWIPE_STEP_DELAY_MILLIS: Long = 50L

/** Swipes up on the Floating button past the shared swipe threshold. */
internal fun ComposeContentTestRule.swipeUpFloatingButton() {
    onNodeWithTag(FLOATING_BUTTON_TEST_TAG).performTouchInput { dragFloatingButton(steps = 2) }
    waitForIdle()
}

/**
 * Drags on the Floating button from [start] (its center when null) by [drag] dp in [steps] equal
 * moves after an optional [holdMillis], then returns to the start when [returnToStart] is set.
 */
internal fun TouchInjectionScope.dragFloatingButton(
    start: Offset? = null,
    drag: Offset = Offset(x = 0f, y = -FLOATING_BUTTON_SWIPE_DRAG_DP),
    steps: Int = 1,
    holdMillis: Long = 0L,
    returnToStart: Boolean = false
) {
    down(position = start ?: center)
    advanceEventTime(holdMillis)
    val dragPx: Offset = Offset(x = drag.x.dp.toPx(), y = drag.y.dp.toPx())
    repeat(steps) {
        moveBy(
            delta = Offset(x = dragPx.x / steps, y = dragPx.y / steps),
            delayMillis = FLOATING_BUTTON_SWIPE_STEP_DELAY_MILLIS
        )
    }
    if (returnToStart) {
        moveBy(delta = -dragPx, delayMillis = FLOATING_BUTTON_SWIPE_STEP_DELAY_MILLIS)
    }
    up()
}

/** Composes [content] with the Appearance AppTheme provides, for launcher content tests. */
@Composable
internal fun ProvideLauncherTestAppearance(wallpaperScrimAlpha: Float = 0f, content: @Composable () -> Unit) {
    CompositionLocalProvider(
        LocalResolvedAppearance provides createResolvedAppearance(wallpaperScrimAlpha = wallpaperScrimAlpha),
        content = content
    )
}

/** Sets the whole launcher content for [viewModel], wiring the callbacks a test does not exercise. */
fun ComposeContentTestRule.setLauncherContent(
    viewModel: LauncherViewModel,
    onItemLaunch: (Launchable) -> Unit = {},
    onRowTap: (Launchable, PopupPlacementAnchor?) -> Unit = { _, _ -> },
    onOpenAgenda: () -> Unit = {},
    onRequestHomeRole: () -> Unit = {},
    onItemOpenPopup: (Launchable, PopupRowAnchor?) -> Unit = { _, _ -> },
    onItemAnchorChanged: (Launchable, PopupRowAnchor) -> Unit = { _, _ -> },
    onCopyCalculatorRow: (String) -> Unit = {},
    onOpenSearchRow: (SearchResult.ExternalRow) -> Unit = {},
    onContactRowAction: (SearchResult.ContactRow, ContactRowAction) -> Unit = { _, _ -> },
    onOpenSearchSettings: () -> Unit = {},
    onOpenFloatingButtonSettings: () -> Unit = {},
    isResizing: Boolean = false,
    isEditingWidgets: Boolean = false,
    homeEditMode: () -> HomeEditMode = { HomeEditMode.None },
    showRail: Boolean = false,
    wallpaperScrimAlpha: Float = 0f,
    widgetAreaLayout: () -> WidgetAreaLayout = { WidgetAreaLayout.Uncapped },
    mediaPlayer: () -> MediaPlayerUiState = { MediaPlayerUiState.Hidden },
    isArmed: Boolean = true,
    scrubEdges: ScrubEdges = ScrubEdges.BOTH,
    homeHeightState: HomeHeightState = HomeHeightState()
) {
    val mockHomeIconsDrawn: IHomeIconsDrawn = mockk(relaxed = true)
    setContent {
        ProvideLauncherTestAppearance(wallpaperScrimAlpha = wallpaperScrimAlpha) {
            val layout: WidgetAreaLayout = widgetAreaLayout()
            val currentMediaPlayer: MediaPlayerUiState = mediaPlayer()
            val mediaPlayerState: MutableStateFlow<MediaPlayerUiState> = remember { MutableStateFlow(currentMediaPlayer) }
            SideEffect { mediaPlayerState.value = currentMediaPlayer }
            val mockWidgetAreaViewModel: WidgetAreaViewModel = remember(layout, mediaPlayerState) {
                createWidgetAreaViewModelMock(
                    createTestWidgetAreaUi(
                        state = WidgetAreaState(isLoaded = true, layout = layout, listState = LazyListState())
                    ),
                    mediaPlayerState = mediaPlayerState
                )
            }
            Box(modifier = Modifier.fillMaxSize().background(rowTestBackgroundColor)) {
                val railBounds: RailBounds = remember { RailBounds() }
                LauncherContent(
                    modifier = Modifier.fillMaxSize(),
                    viewModel = viewModel,
                    widgetViewModel = mockWidgetAreaViewModel,
                    railBounds = railBounds,
                    railSide = RailSide.DEFAULT,
                    scrubEdges = scrubEdges,
                    showRail = showRail,
                    homeHeightState = homeHeightState,
                    onItemLaunch = onItemLaunch,
                    onRowTap = onRowTap,
                    onOpenAgenda = onOpenAgenda,
                    onRequestHomeRole = onRequestHomeRole,
                    onItemOpenPopup = onItemOpenPopup,
                    onItemAnchorChanged = onItemAnchorChanged,
                    onFloatingButtonAnchorChanged = {},
                    onCopyCalculatorRow = onCopyCalculatorRow,
                    onOpenSearchRow = onOpenSearchRow,
                    onContactRowAction = onContactRowAction,
                    onOpenSearchSettings = onOpenSearchSettings,
                    onOpenFloatingButtonSettings = onOpenFloatingButtonSettings,
                    homeIconsDrawn = mockHomeIconsDrawn,
                    isResizing = isResizing,
                    isEditingWidgets = isEditingWidgets,
                    homeEditMode = homeEditMode(),
                    isDoubleTapToSleepArmed = isArmed
                )
                if (showRail) {
                    val railItems: List<GroupMark> by viewModel.railItems.collectAsState()
                    LauncherRail(
                        railItems = railItems,
                        uiState = { viewModel.uiState.value },
                        railBounds = railBounds,
                        railSide = RailSide.DEFAULT,
                        scrubEdges = scrubEdges,
                        showRail = true,
                        isCardOpen = { false },
                        railHaptics = false,
                        onRailTouched = {},
                        onRailPreview = viewModel::onRailPreview,
                        onRailReleased = viewModel::onRailReleased,
                        onRailScrubChanged = {},
                        onRailDoubleTapped = viewModel::onDoubleTapToSleep,
                        isArmed = isArmed
                    )
                }
            }
        }
    }
}

/** A relaxed [LauncherViewModel] exposing [inputUiState] and empty Favorites, as launcher-content tests compose it. */
fun createLauncherViewModelMock(inputUiState: MutableStateFlow<LauncherUiState>): LauncherViewModel {
    val mockLauncherViewModel: LauncherViewModel = mockk(relaxed = true)
    every { mockLauncherViewModel.uiState } returns inputUiState
    every { mockLauncherViewModel.privateSpaceSettingsIntent } returns MutableStateFlow(null)
    every { mockLauncherViewModel.favorites } returns flowOf(emptyList())
    every { mockLauncherViewModel.listStartOffsetPx } returns 0
    every { mockLauncherViewModel.listEndOffsetPx } returns 0
    return mockLauncherViewModel
}

/** Sets the launcher App List content in a lazy list over the contrasting test background. */
fun ComposeContentTestRule.setLauncherAppListContent(
    itemActions: LauncherItemActions,
    appList: List<LaunchableGroup.Listed> = createTestAppList(),
    lazyListState: LazyListState = LazyListState(),
    folderSummaryLines: Map<String, String> = emptyMap(),
    emptyAreaActions: EmptyAreaActions = defaultEmptyAreaActions,
    notifications: NotificationPreviews = NotificationPreviews()
) {
    setLauncherRowTestContent { modifier ->
        LauncherAppListTestContent(
            modifier = modifier,
            appList = appList,
            lazyListState = lazyListState,
            topOffset = 0.dp,
            rowState = createAppListRowState(),
            itemActions = itemActions,
            folderSummaryLines = folderSummaryLines,
            emptyAreaActions = emptyAreaActions,
            notifications = notifications
        )
    }
}

/** Sets Home Favorites, optionally blocked as widget editing and resizing do. */
fun ComposeContentTestRule.setHomeFavoriteRows(
    favorites: List<Launchable>,
    itemActions: LauncherItemActions = createLauncherItemActions(),
    isResizing: Boolean = false,
    isEditingWidgets: Boolean = false,
    isEditingFavorites: Boolean = false,
    isPopupSwipeEnabled: Boolean = false,
    folderSummaryLines: Map<String, String> = emptyMap(),
    notificationPreviews: Map<String, NotificationPreview> = emptyMap(),
    sentNotifications: Set<NotificationIdentity> = emptySet(),
    nowMillis: Long = 0L,
    onFavoriteMoved: (fromIndex: Int, toIndex: Int) -> Unit = { _, _ -> },
    emptyAreaActions: EmptyAreaActions = defaultEmptyAreaActions,
    lazyListState: LazyListState = LazyListState()
) {
    val home: LauncherUiState.Home = createHomeState(
        favorites = favorites,
        isEditingFavorites = isEditingFavorites,
        folderSummaryLines = folderSummaryLines,
        notificationPreviews = notificationPreviews,
        sentNotifications = sentNotifications,
        nowMillis = nowMillis,
        lazyListState = lazyListState
    )
    setContent {
        LauncherHomeTestContent(
            modifier = LAUNCHER_ROW_TEST_MODIFIER,
            home = home,
            itemActions = itemActions,
            isPopupSwipeEnabled = isPopupSwipeEnabled,
            isResizing = isResizing,
            isEditingWidgets = isEditingWidgets,
            onFavoriteMoved = onFavoriteMoved,
            emptyAreaActions = emptyAreaActions
        )
    }
}

/** A Home state showing [favorites] and [suggestions], as Home tests compose it. */
fun createHomeState(
    favorites: List<Launchable>,
    suggestions: List<Launchable> = emptyList(),
    lazyListState: LazyListState = LazyListState(),
    isDefaultLauncherPromptShown: Boolean = false,
    isEditingFavorites: Boolean = false,
    notificationPreviews: Map<String, NotificationPreview> = emptyMap(),
    sentNotifications: Set<NotificationIdentity> = emptySet(),
    nowMillis: Long = 0L,
    folderSummaryLines: Map<String, String> = emptyMap(),
    floatingButton: FloatingButtonUi? = null,
    isFloatingButtonOn: Boolean = floatingButton != null,
    floatingButtonSwipeUp: FloatingButtonUi? = null,
    floatingButtonCorner: FloatingButtonCorner? = null,
    floatingButtonVerticalOffsetDp: Int = 0
): LauncherUiState.Home = LauncherUiState.Home(
    lazyListState = lazyListState,
    favorites = favorites,
    isFavoritesLoaded = true,
    suggestions = suggestions,
    isSwipeUpEnabled = false,
    isSwipeDownEnabled = false,
    isFloatingButtonOn = isFloatingButtonOn,
    isEditingFavorites = isEditingFavorites,
    isDefaultLauncherPromptShown = isDefaultLauncherPromptShown,
    notifications = NotificationPreviews(
        previews = notificationPreviews,
        sentNotifications = sentNotifications,
        nowMillis = nowMillis
    ),
    folderSummaryLines = folderSummaryLines,
    floatingButton = floatingButton,
    floatingButtonSwipeUp = floatingButtonSwipeUp,
    floatingButtonCorner = floatingButtonCorner,
    floatingButtonVerticalOffsetDp = floatingButtonVerticalOffsetDp
)

/** An App List state browsing [groups], as App List tests compose it. */
fun createAppListBrowsingState(
    groups: List<LaunchableGroup.Listed> = emptyList(),
    recentlyInstalled: RecentlyInstalledSection? = null,
    lazyListState: LazyListState = LazyListState(),
    isEditingFavorites: Boolean = false,
    notifications: NotificationPreviews = NotificationPreviews(),
    folderSummaryLines: Map<String, String> = emptyMap()
): LauncherUiState.AppList.Browsing = LauncherUiState.AppList.Browsing(
    groups = groups,
    recentlyInstalled = recentlyInstalled,
    lazyListState = lazyListState,
    isEditingFavorites = isEditingFavorites,
    notifications = notifications,
    folderSummaryLines = folderSummaryLines
)

/** A Search state showing [results], as Search tests compose it. */
fun createSearchState(
    query: String = "",
    results: List<SearchResult> = emptyList(),
    topResult: SearchResult? = results.firstOrNull(),
    isShowingSuggestions: Boolean = false,
    isBottomAnchored: Boolean = false,
    autoLaunchResult: SearchResult.LaunchableResult? = null,
    options: SearchOptions = SearchOptions(
        openSearchOnSwipeUp = true,
        searchSuggestions = true,
        searchWebSuggestions = false,
        searchContacts = false,
        searchCalculatorRow = true,
        searchEngine = SearchEngine.None
    )
): LauncherUiState.Search = LauncherUiState.Search(
    query = query,
    results = results,
    topResult = topResult,
    isShowingSuggestions = isShowingSuggestions,
    isBottomAnchored = isBottomAnchored,
    autoLaunchResult = autoLaunchResult,
    options = options
)

/** A loaded, uncapped Widget Area with no widgets, unless a test supplies other state or callbacks. */
fun createTestWidgetAreaUi(
    state: WidgetAreaState = WidgetAreaState(isLoaded = true, layout = WidgetAreaLayout.Uncapped, listState = LazyListState()),
    mediaPlayer: MediaPlayerUiState = MediaPlayerUiState.Hidden,
    resize: ResizeState? = null,
    actions: WidgetAreaActions = widgetAreaActions(),
    scrollToPlaceId: Long? = null
): WidgetAreaUi = WidgetAreaUi(
    state = state,
    resize = resize,
    editDraft = null,
    mediaPlayer = mediaPlayer,
    scrollToPlaceId = scrollToPlaceId,
    actions = actions
)

/** The default launcher prompt callbacks for tests that do not exercise every action. */
fun createDefaultLauncherPromptActions(
    onRequestHomeRole: () -> Unit = {},
    onDismiss: () -> Unit = {},
    onTurnOff: () -> Unit = {}
): DefaultLauncherPromptActions = DefaultLauncherPromptActions(
    onRequestHomeRole = onRequestHomeRole,
    onDismiss = onDismiss,
    onTurnOff = onTurnOff
)

/** Home composed with the test Widget Area and the callbacks tests do not exercise. */
@Composable
fun LauncherHomeTestContent(
    home: LauncherUiState.Home,
    itemActions: LauncherItemActions,
    isPopupSwipeEnabled: Boolean,
    modifier: Modifier = Modifier,
    isResizing: Boolean = false,
    isEditingWidgets: Boolean = false,
    isRowFocusEnabled: Boolean = true,
    onFavoriteIconSettled: (Launchable) -> Unit = {},
    onFavoriteMoved: (fromIndex: Int, toIndex: Int) -> Unit = { _, _ -> },
    emptyAreaActions: EmptyAreaActions = defaultEmptyAreaActions,
    defaultLauncherPromptActions: DefaultLauncherPromptActions = createDefaultLauncherPromptActions(),
    layout: WidgetAreaLayout = WidgetAreaLayout.Uncapped,
    widgetAreaState: WidgetAreaState = WidgetAreaState(isLoaded = true, layout = layout, listState = LazyListState()),
    mediaPlayer: MediaPlayerUiState = MediaPlayerUiState.Hidden,
    resize: ResizeState? = null,
    widgetAreaActions: WidgetAreaActions = widgetAreaActions(),
    scrollToPlaceId: Long? = null,
    onScrolledToPlace: () -> Unit = {},
    railSide: RailSide = RailSide.DEFAULT,
    scrubEdges: ScrubEdges = ScrubEdges.BOTH,
    showRail: Boolean = true,
    homeHeightState: HomeHeightState = HomeHeightState(),
    layoutDirection: LayoutDirection = LayoutDirection.Ltr,
    isHomeVisible: Boolean = true,
    homeEditMode: HomeEditMode = HomeEditMode.None,
    onOpenFloatingButtonSettings: () -> Unit = {},
    onFloatingButtonAnchorChanged: (PopupButtonAnchor) -> Unit = {},
    onSwipeUp: () -> Unit = {},
    isSwipeUpEnabled: Boolean = false,
    onFloatingButtonSearch: () -> Unit = {},
    onFloatingButtonAppList: () -> Unit = {},
    onFloatingButtonAgenda: () -> Unit = {},
    hapticFeedback: HapticFeedback? = null
) {
    val widgetArea: WidgetAreaUi = remember(
        layout,
        widgetAreaState,
        mediaPlayer,
        resize,
        widgetAreaActions,
        scrollToPlaceId,
        onScrolledToPlace
    ) {
        createTestWidgetAreaUi(
            state = widgetAreaState,
            mediaPlayer = mediaPlayer,
            resize = resize,
            scrollToPlaceId = scrollToPlaceId,
            actions = widgetAreaActions.copy(onScrolledToPlace = onScrolledToPlace)
        )
    }
    val content: @Composable () -> Unit = {
        LauncherHome(
            modifier = modifier,
            home = home,
            widgetArea = widgetArea,
            railSide = railSide,
            scrubEdges = scrubEdges,
            showRail = showRail,
            homeHeightState = homeHeightState,
            itemActions = itemActions,
            defaultLauncherPromptActions = defaultLauncherPromptActions,
            onFavoriteIconSettled = onFavoriteIconSettled,
            onFavoriteMoved = onFavoriteMoved,
            emptyAreaActions = emptyAreaActions,
            onSwipeUp = onSwipeUp,
            isSwipeUpEnabled = isSwipeUpEnabled,
            onSwipeDown = {},
            isSwipeDownEnabled = false,
            isResizing = isResizing,
            isEditingWidgets = isEditingWidgets,
            isRowFocusEnabled = isRowFocusEnabled,
            isPopupSwipeEnabled = isPopupSwipeEnabled,
            onResizeOutsideTap = {},
            isHomeVisible = isHomeVisible,
            homeEditMode = homeEditMode,
            floatingButtonActions = FloatingButtonActions(
                onOpenSearch = onFloatingButtonSearch,
                onOpenAppList = onFloatingButtonAppList,
                onOpenAgenda = onFloatingButtonAgenda,
                onOpenSettings = onOpenFloatingButtonSettings
            ),
            onFloatingButtonAnchorChanged = onFloatingButtonAnchorChanged
        )
    }
    val resolvedHapticFeedback: HapticFeedback = hapticFeedback ?: LocalHapticFeedback.current
    ProvideLauncherTestAppearance {
        CompositionLocalProvider(
            LocalLayoutDirection provides layoutDirection,
            LocalHapticFeedback provides resolvedHapticFeedback
        ) {
            content()
        }
    }
}

/** The App List composed for tests, with [rowState] and [itemActions] shared by its rows. */
@Composable
fun LauncherAppListTestContent(
    appList: List<LaunchableGroup.Listed>,
    lazyListState: LazyListState,
    topOffset: Dp,
    rowState: AppListRowState,
    itemActions: LauncherItemActions,
    modifier: Modifier = Modifier.fillMaxSize(),
    recentlyInstalled: RecentlyInstalledSection? = null,
    railSide: RailSide = RailSide.END,
    showRail: Boolean = true,
    folderSummaryLines: Map<String, String> = emptyMap(),
    emptyAreaActions: EmptyAreaActions = defaultEmptyAreaActions,
    notifications: NotificationPreviews = NotificationPreviews()
) {
    ProvideLauncherTestAppearance {
        LauncherAppList(
            modifier = modifier,
            appList = appList,
            recentlyInstalled = recentlyInstalled,
            lazyListState = lazyListState,
            rowState = rowState,
            itemActions = itemActions,
            folderSummaryLines = folderSummaryLines,
            topOffset = topOffset,
            bottomOffset = 0.dp,
            railSide = railSide,
            showRail = showRail,
            emptyAreaActions = emptyAreaActions,
            notifications = notifications
        )
    }
}

/** Counts the taps a row runs and the empty-area double taps that leak past it. */
class RowGestureRecorder {
    var tapCount: Int = 0
        private set
    var emptyAreaDoubleTapCount: Int = 0
        private set
    val emptyAreaActions: EmptyAreaActions = EmptyAreaActions(onDoubleTap = { emptyAreaDoubleTapCount++ })

    fun recordTap() {
        tapCount++
    }
}

/** Asserts [row] runs a single tap but a double tap on it never reaches the empty area. */
fun ComposeContentTestRule.assertRowTakesDoubleTap(row: () -> SemanticsNodeInteraction, recorder: RowGestureRecorder) {
    row().performTouchInput { click() }
    runOnIdle { assertEquals(1, recorder.tapCount) }
    row().performTouchInput { doubleClick() }
    runOnIdle { assertEquals(0, recorder.emptyAreaDoubleTapCount) }
}
