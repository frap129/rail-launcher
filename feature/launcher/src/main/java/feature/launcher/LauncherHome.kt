package feature.launcher

import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.absolutePadding
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.wrapContentSize
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Card
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedback
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.roundToIntRect
import compose.icons.FontAwesomeIcons
import compose.icons.fontawesomeicons.Solid
import compose.icons.fontawesomeicons.solid.Plus
import core.data.launchables.model.Launchable
import core.data.prefs.FloatingButtonCorner
import core.data.prefs.RailSide
import core.data.prefs.ScrubEdges
import core.ui.R as CoreUiR
import core.ui.composables.HomeItem
import core.ui.composables.HomeSuggestionRow
import core.ui.composables.LaunchableIcon
import core.ui.composables.LauncherItemActions
import core.ui.composables.MenuSuggestion
import core.ui.composables.OutlinedText
import core.ui.composables.rememberFavoriteKeys
import core.ui.composables.scrollrail.RailDragHandle
import core.ui.composables.unavailableAlpha
import core.ui.gestures.EmptyAreaActions
import core.ui.gestures.LocalWidgetSwipeState
import core.ui.gestures.WidgetSwipeState
import core.ui.gestures.emptyAreaGestures
import core.ui.gestures.homeSwipes
import core.ui.gestures.swipeUpAction
import core.ui.layout.DragHandlePlacement
import core.ui.layout.FloatingButtonContentHeight
import core.ui.layout.HomeEditMode
import core.ui.layout.HomeHeightState
import core.ui.layout.HomeReorder
import core.ui.layout.HomeScrollHoldEffect
import core.ui.layout.clampFloatingButtonOffsetDp
import core.ui.layout.dragHandlePlacement
import core.ui.layout.favoritesContentPadding
import core.ui.layout.floatingButtonAlignment
import core.ui.layout.floatingButtonCorner
import core.ui.layout.floatingButtonEdgeInset
import core.ui.layout.floatingButtonInset
import core.ui.layout.floatingButtonSize
import core.ui.layout.homeBottomPadding
import core.ui.layout.homeContentPaddingValues
import core.ui.layout.homeEdgePadding
import core.ui.layout.homeSafeDrawingPadding
import core.ui.layout.resolveHomeReorder
import core.ui.model.data.FAVORITES_EMPTY_HINT_KEY
import core.ui.model.data.favoriteKey
import core.ui.model.data.suggestionKey
import core.ui.popups.PopupButtonAnchor
import core.ui.theme.LaunchableIconMetrics
import core.ui.theme.LocalResolvedAppearance
import core.ui.theme.ResolvedAppearance
import core.ui.util.consumeTouches
import core.ui.util.performLongPressHaptic
import core.ui.widgets.CappedWidgetArea
import core.ui.widgets.EditMergeState
import core.ui.widgets.FloatingButtonFixedChoice
import core.ui.widgets.RESIZE_DIMMED_ALPHA
import core.ui.widgets.WIDGET_AREA_OFFSET_KEY
import core.ui.widgets.WidgetAreaLayout
import core.ui.widgets.WidgetAreaResizeAutoScroll
import core.ui.widgets.WidgetAreaScrollToPlaceEffect
import core.ui.widgets.WidgetAreaTopOffsetSpacer
import core.ui.widgets.WidgetAreaUi
import core.ui.widgets.uncappedListPrefix
import core.ui.widgets.widgetAreaItems
import kotlin.math.roundToInt
import sh.calvin.reorderable.ReorderableItem
import sh.calvin.reorderable.ReorderableLazyListState
import sh.calvin.reorderable.rememberReorderableLazyListState

internal const val LAUNCHER_HOME_TEST_TAG: String = "launcherHome"
internal const val FLOATING_BUTTON_TEST_TAG: String = "floatingButton"
private const val DEFAULT_LAUNCHER_PROMPT_KEY: String = "defaultLauncherPrompt"
private val defaultLauncherPromptPadding: Dp = 16.dp
private val defaultLauncherPromptSpacing: Dp = 8.dp
private val floatingButtonIconPadding: Dp = 12.dp
private val floatingButtonContentIconSize: Dp = 24.dp
private val floatingButtonShadowElevation: Dp = 3.dp
private val floatingButtonIconMetrics: LaunchableIconMetrics = LaunchableIconMetrics(
    slot = floatingButtonSize,
    padding = floatingButtonIconPadding
)

/** What the default launcher prompt asks Home to request, dismiss or turn off. */
data class DefaultLauncherPromptActions(val onRequestHomeRole: () -> Unit, val onDismiss: () -> Unit, val onTurnOff: () -> Unit)

/** What the Floating button asks Home to run: one of its fixed choices or its settings. */
data class FloatingButtonActions(
    val onOpenSearch: () -> Unit,
    val onOpenAppList: () -> Unit,
    val onOpenAgenda: () -> Unit,
    val onOpenSettings: () -> Unit
) {
    /** Runs the action of [choice]. */
    fun open(choice: FloatingButtonFixedChoice) {
        when (choice) {
            FloatingButtonFixedChoice.OpenSearch -> onOpenSearch()
            FloatingButtonFixedChoice.OpenAppList -> onOpenAppList()
            FloatingButtonFixedChoice.OpenAgenda -> onOpenAgenda()
        }
    }
}

private data class HomeInteraction(
    val menuEnabled: Boolean,
    val isResizing: Boolean,
    val isEditingWidgets: Boolean,
    val onResizeOutsideTap: () -> Unit
)

@Composable
fun LauncherHome(
    modifier: Modifier = Modifier,
    home: LauncherUiState.Home,
    widgetArea: WidgetAreaUi,
    railSide: RailSide,
    scrubEdges: ScrubEdges,
    showRail: Boolean,
    homeHeightState: HomeHeightState,
    itemActions: LauncherItemActions,
    defaultLauncherPromptActions: DefaultLauncherPromptActions,
    onFavoriteIconSettled: (Launchable) -> Unit,
    onFavoriteMoved: (fromIndex: Int, toIndex: Int) -> Unit,
    emptyAreaActions: EmptyAreaActions,
    onSwipeUp: () -> Unit,
    isSwipeUpEnabled: Boolean,
    onSwipeDown: () -> Unit,
    isSwipeDownEnabled: Boolean,
    isResizing: Boolean,
    isEditingWidgets: Boolean,
    isRowFocusEnabled: Boolean,
    isPopupSwipeEnabled: Boolean,
    onResizeOutsideTap: () -> Unit,
    isHomeVisible: Boolean,
    homeEditMode: HomeEditMode,
    floatingButtonActions: FloatingButtonActions,
    onFloatingButtonAnchorChanged: (PopupButtonAnchor) -> Unit
) {
    val widgetSwipeState: WidgetSwipeState = remember { WidgetSwipeState() }
    val layout: WidgetAreaLayout = widgetArea.state.layout
    val layoutMode: Boolean = layout is WidgetAreaLayout.Capped
    val menuEnabled: Boolean = widgetArea.actions.menuEnabled
    val resolvedAppearance: ResolvedAppearance = LocalResolvedAppearance.current
    val interaction: HomeInteraction = HomeInteraction(
        menuEnabled = menuEnabled,
        isResizing = isResizing,
        isEditingWidgets = isEditingWidgets,
        onResizeOutsideTap = onResizeOutsideTap
    )
    val isEditingSurface: Boolean = home.isEditingFavorites || isResizing || isEditingWidgets || homeEditMode != HomeEditMode.None
    val shownFloatingButton: FloatingButtonUi? = home.floatingButton?.takeIf { isHomeVisible && !isEditingSurface }
    key(layout) {
        HomeScrollHoldEffect(
            listState = home.lazyListState,
            isFloatingButtonOn = home.isFloatingButtonOn,
            isEditingSurface = isEditingSurface,
            isResizing = isResizing
        )
    }
    BoxWithConstraints(
        modifier = modifier
            .fillMaxSize()
            .homeSafeDrawingPadding(hideStatusBar = resolvedAppearance.hideStatusBar)
            .homeSwipes(
                isSwipeUpEnabled = isSwipeUpEnabled,
                isSwipeDownEnabled = isSwipeDownEnabled,
                widgetSwipeState = widgetSwipeState,
                onSwipeUp = onSwipeUp,
                onSwipeDown = onSwipeDown
            )
    ) {
        val homeHeightDp: Int = maxHeight.value.roundToInt()
        LaunchedEffect(homeHeightDp) {
            if (homeHeightDp > 0) {
                widgetArea.actions.onHomeHeight(homeHeightDp)
            }
        }
        LaunchedEffect(layoutMode) {
            home.lazyListState.scrollToItem(0)
        }
        CompositionLocalProvider(LocalWidgetSwipeState provides widgetSwipeState) {
            when (layout) {
                is WidgetAreaLayout.Capped -> {
                    val cappedHeight: Dp = (maxHeight * layout.fraction).coerceAtLeast(0.dp)
                    Column(modifier = Modifier.fillMaxSize()) {
                        CappedWidgetArea(
                            ui = widgetArea,
                            maxHeight = cappedHeight,
                            railSide = railSide,
                            modifier = Modifier.fillMaxWidth()
                        )
                        BoxWithConstraints(
                            modifier = Modifier
                                .fillMaxWidth()
                                .weight(1f)
                        ) {
                            val favoritesHeightDp: Int = maxHeight.value.roundToInt()
                            HomeFloatingButtonLayout(
                                contentHeightDp = favoritesHeightDp,
                                homeHeightDp = homeHeightDp,
                                home = home,
                                shownFloatingButton = shownFloatingButton,
                                railSide = railSide,
                                scrubEdges = scrubEdges,
                                showRail = showRail,
                                itemActions = itemActions,
                                floatingButtonActions = floatingButtonActions,
                                onFloatingButtonAnchorChanged = onFloatingButtonAnchorChanged,
                                homeHeightState = homeHeightState
                            ) { contentBottomPadding: Dp ->
                                FavoritesBottomArea(
                                    modifier = Modifier.fillMaxSize(),
                                    home = home,
                                    railSide = railSide,
                                    itemActions = itemActions,
                                    defaultLauncherPromptActions = defaultLauncherPromptActions,
                                    onFavoriteIconSettled = onFavoriteIconSettled,
                                    onFavoriteMoved = onFavoriteMoved,
                                    emptyAreaActions = emptyAreaActions,
                                    isRowFocusEnabled = isRowFocusEnabled,
                                    isPopupSwipeEnabled = isPopupSwipeEnabled,
                                    interaction = interaction,
                                    bottomPadding = contentBottomPadding
                                )
                            }
                        }
                    }
                }

                WidgetAreaLayout.Uncapped -> {
                    HomeFloatingButtonLayout(
                        contentHeightDp = homeHeightDp,
                        homeHeightDp = homeHeightDp,
                        home = home,
                        shownFloatingButton = shownFloatingButton,
                        railSide = railSide,
                        scrubEdges = scrubEdges,
                        showRail = showRail,
                        itemActions = itemActions,
                        floatingButtonActions = floatingButtonActions,
                        onFloatingButtonAnchorChanged = onFloatingButtonAnchorChanged,
                        homeHeightState = homeHeightState
                    ) { contentBottomPadding: Dp ->
                        val placeIds: List<Long> = widgetArea.state.placeIds
                        val widgetAreaListPrefix: Int = widgetArea.uncappedListPrefix +
                            if (home.isDefaultLauncherPromptShown) 1 else 0
                        val favoriteKeys: List<String> = rememberFavoriteKeys(home.favorites)
                        val reorderState: ReorderableLazyListState = rememberHomeReorderState(
                            listState = home.lazyListState,
                            favoriteKeys = favoriteKeys,
                            onMoveFavorite = onFavoriteMoved,
                            placeIds = placeIds,
                            onMovePlace = widgetArea.actions.onMovePlace
                        )
                        val mergeState: EditMergeState = remember { EditMergeState() }
                        WidgetAreaScrollToPlaceEffect(
                            ui = widgetArea,
                            listState = home.lazyListState,
                            listPrefix = widgetAreaListPrefix
                        )
                        LazyColumn(
                            modifier = Modifier
                                .fillMaxSize()
                                .pointerInput(interaction.isResizing) {
                                    if (interaction.isResizing) {
                                        detectTapGestures(onTap = { interaction.onResizeOutsideTap() })
                                    }
                                }
                                .emptyAreaGestures(
                                    actions = emptyAreaActions,
                                    enabled = menuEnabled && !interaction.isResizing
                                )
                                .testTag(LAUNCHER_HOME_TEST_TAG),
                            state = home.lazyListState,
                            verticalArrangement = Arrangement.Top,
                            contentPadding = PaddingValues(
                                start = homeEdgePadding,
                                top = homeEdgePadding,
                                end = homeEdgePadding,
                                bottom = contentBottomPadding
                            )
                        ) {
                            defaultLauncherPromptItem(
                                home = home,
                                railSide = railSide,
                                actions = defaultLauncherPromptActions
                            )
                            item(key = WIDGET_AREA_OFFSET_KEY) {
                                WidgetAreaTopOffsetSpacer(ui = widgetArea)
                            }
                            widgetAreaItems(
                                ui = widgetArea,
                                reorderableState = reorderState,
                                mergeState = mergeState,
                                railSide = railSide
                            )
                            favoriteItems(
                                home = home,
                                railSide = railSide,
                                itemActions = itemActions,
                                reorderableState = reorderState,
                                onFavoriteIconSettled = onFavoriteIconSettled,
                                blockInteraction = interaction.isResizing || interaction.isEditingWidgets,
                                onBlockedGestureEnd = if (interaction.isResizing) interaction.onResizeOutsideTap else null,
                                isRowFocusEnabled = isRowFocusEnabled,
                                isPopupSwipeEnabled = isPopupSwipeEnabled
                            )
                        }
                        WidgetAreaResizeAutoScroll(
                            ui = widgetArea,
                            listState = home.lazyListState,
                            listPrefix = widgetAreaListPrefix
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun BoxScope.HomeFloatingButtonLayout(
    contentHeightDp: Int,
    homeHeightDp: Int,
    home: LauncherUiState.Home,
    shownFloatingButton: FloatingButtonUi?,
    railSide: RailSide,
    scrubEdges: ScrubEdges,
    showRail: Boolean,
    itemActions: LauncherItemActions,
    floatingButtonActions: FloatingButtonActions,
    onFloatingButtonAnchorChanged: (PopupButtonAnchor) -> Unit,
    homeHeightState: HomeHeightState,
    content: @Composable (contentBottomPadding: Dp) -> Unit
) {
    var floatingButtonAnchor: PopupButtonAnchor? by remember { mutableStateOf(null) }
    val isRtl: Boolean = LocalLayoutDirection.current == LayoutDirection.Rtl
    val orientation: Int = LocalConfiguration.current.orientation
    val floatingButtonOffsetDp: Int = clampFloatingButtonOffsetDp(
        offsetDp = home.floatingButtonVerticalOffsetDp,
        contentHeightDp = contentHeightDp
    )
    val contentBottomPadding: Dp = homeBottomPadding(
        isFloatingButtonOn = home.isFloatingButtonOn,
        verticalOffsetDp = floatingButtonOffsetDp,
        contentHeightDp = contentHeightDp
    )
    LaunchedEffect(contentHeightDp, homeHeightDp, orientation) {
        homeHeightState.setFloatingButtonContentHeight(
            FloatingButtonContentHeight(
                contentHeightDp = contentHeightDp,
                homeHeightDp = homeHeightDp,
                orientation = orientation
            )
        )
    }
    content(contentBottomPadding)
    shownFloatingButton?.let { floatingButton: FloatingButtonUi ->
        val buttonCorner: FloatingButtonCorner = floatingButtonCorner(
            chosenCorner = home.floatingButtonCorner,
            railSide = railSide,
            isRtl = isRtl
        )
        val edgeInset: Dp = floatingButtonEdgeInset(
            corner = buttonCorner,
            railSide = railSide,
            showRail = showRail,
            scrubEdges = scrubEdges,
            isRtl = isRtl
        )
        val updateFloatingButtonAnchor: (PopupButtonAnchor) -> Unit = { anchor ->
            if (floatingButtonAnchor != anchor) {
                floatingButtonAnchor = anchor
                onFloatingButtonAnchorChanged(anchor)
            }
        }
        LauncherFloatingButton(
            button = floatingButton,
            swipeUp = home.floatingButtonSwipeUp,
            onAction = { action ->
                when (action) {
                    is FloatingButtonUi.Target -> itemActions.onItemTap(action.launchable, floatingButtonAnchor)
                    is FloatingButtonUi.FixedChoice -> floatingButtonActions.open(choice = action.choice)
                    FloatingButtonUi.Placeholder -> floatingButtonActions.onOpenSettings()
                }
            },
            onOpenSettings = floatingButtonActions.onOpenSettings,
            onAnchorChanged = updateFloatingButtonAnchor,
            modifier = Modifier
                .align(floatingButtonAlignment(corner = buttonCorner))
                .absolutePadding(
                    left = if (buttonCorner.isOnLeft) edgeInset else 0.dp,
                    right = if (buttonCorner.isOnLeft) 0.dp else edgeInset,
                    bottom = floatingButtonInset + floatingButtonOffsetDp.dp
                )
        )
    }
}

@Composable
private fun describeFloatingButtonAction(button: FloatingButtonUi): String = when (button) {
    is FloatingButtonUi.Target -> button.launchable.accessibilityName
    is FloatingButtonUi.FixedChoice -> stringResource(button.choice.label)
    FloatingButtonUi.Placeholder -> stringResource(R.string.floating_button_settings)
}

@Composable
private fun LauncherFloatingButton(
    button: FloatingButtonUi,
    swipeUp: FloatingButtonUi?,
    onAction: (FloatingButtonUi) -> Unit,
    onOpenSettings: () -> Unit,
    onAnchorChanged: (PopupButtonAnchor) -> Unit,
    modifier: Modifier = Modifier
) {
    val hapticFeedback: HapticFeedback = LocalHapticFeedback.current
    val settingsLabel: String = stringResource(R.string.floating_button_settings)
    val description: String = when (button) {
        is FloatingButtonUi.Target -> stringResource(
            R.string.floating_button_action_description,
            describeFloatingButtonAction(button)
        )

        is FloatingButtonUi.FixedChoice -> stringResource(
            R.string.floating_button_fixed_choice_description,
            describeFloatingButtonAction(button)
        )

        FloatingButtonUi.Placeholder -> stringResource(R.string.floating_button_placeholder_description)
    }
    val swipeUpAccessibilityAction: CustomAccessibilityAction? = swipeUp?.let { action ->
        CustomAccessibilityAction(
            label = stringResource(R.string.floating_button_swipe_up_action_description, describeFloatingButtonAction(action))
        ) {
            onAction(action)
            true
        }
    }
    val onSwipeUpCallback: (() -> Unit)? = swipeUp?.let { action -> { onAction(action) } }
    val onLongClick: () -> Unit = {
        hapticFeedback.performLongPressHaptic()
        onOpenSettings()
    }
    Surface(
        modifier = modifier
            .wrapContentSize(align = Alignment.BottomCenter, unbounded = true)
            .size(floatingButtonSize)
            .clip(CircleShape)
            .combinedClickable(
                role = Role.Button,
                onClick = { onAction(button) },
                onLongClickLabel = settingsLabel,
                onLongClick = onLongClick
            )
            .swipeUpAction(onSwipeUp = onSwipeUpCallback)
            .semantics(mergeDescendants = true) {
                contentDescription = description
                customActions = listOfNotNull(
                    CustomAccessibilityAction(label = settingsLabel) {
                        onOpenSettings()
                        true
                    },
                    swipeUpAccessibilityAction
                )
            }
            .testTag(FLOATING_BUTTON_TEST_TAG),
        shape = CircleShape,
        color = MaterialTheme.colorScheme.surfaceContainerHigh,
        contentColor = MaterialTheme.colorScheme.onSurface,
        shadowElevation = floatingButtonShadowElevation
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .onGloballyPositioned { coordinates ->
                    onAnchorChanged(PopupButtonAnchor(bounds = coordinates.boundsInRoot().roundToIntRect()))
                },
            contentAlignment = Alignment.Center
        ) {
            when (button) {
                is FloatingButtonUi.Target -> LaunchableIcon(
                    launchable = button.launchable,
                    modifier = Modifier.alpha(button.launchable.unavailableAlpha()),
                    contentDescription = null,
                    metrics = floatingButtonIconMetrics
                )

                is FloatingButtonUi.FixedChoice -> FloatingButtonGlyph(imageVector = button.choice.icon)

                FloatingButtonUi.Placeholder -> FloatingButtonGlyph(imageVector = FontAwesomeIcons.Solid.Plus)
            }
        }
    }
}

@Composable
private fun FloatingButtonGlyph(imageVector: ImageVector) {
    Icon(
        imageVector = imageVector,
        contentDescription = null,
        modifier = Modifier.size(floatingButtonContentIconSize)
    )
}

@Composable
private fun DefaultLauncherPrompt(railSide: RailSide, actions: DefaultLauncherPromptActions, modifier: Modifier = Modifier) {
    Card(
        modifier = modifier
            .padding(
                horizontal = homeEdgePadding,
                vertical = defaultLauncherPromptSpacing
            )
            .padding(homeContentPaddingValues(railSide = railSide))
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(defaultLauncherPromptPadding),
            verticalArrangement = Arrangement.spacedBy(defaultLauncherPromptSpacing)
        ) {
            Text(
                text = stringResource(R.string.default_launcher_prompt_title),
                style = MaterialTheme.typography.titleMedium,
                modifier = Modifier.semantics { heading() }
            )
            Text(
                text = stringResource(R.string.default_launcher_prompt_body),
                style = MaterialTheme.typography.bodyMedium
            )
            TextButton(onClick = actions.onRequestHomeRole, modifier = Modifier.align(Alignment.End)) {
                Text(stringResource(CoreUiR.string.set_rail_as_home))
            }
            TextButton(onClick = actions.onDismiss, modifier = Modifier.align(Alignment.End)) {
                Text(stringResource(R.string.dismiss_default_launcher_prompt))
            }
            TextButton(onClick = actions.onTurnOff, modifier = Modifier.align(Alignment.End)) {
                Text(stringResource(R.string.turn_off_default_launcher_prompt))
            }
        }
    }
}

private fun LazyListScope.defaultLauncherPromptItem(home: LauncherUiState.Home, railSide: RailSide, actions: DefaultLauncherPromptActions) {
    if (!home.isDefaultLauncherPromptShown) {
        return
    }
    item(key = DEFAULT_LAUNCHER_PROMPT_KEY) {
        DefaultLauncherPrompt(railSide = railSide, actions = actions, modifier = Modifier.fillMaxWidth())
    }
}

@Composable
private fun FavoritesBottomArea(
    modifier: Modifier,
    home: LauncherUiState.Home,
    railSide: RailSide,
    itemActions: LauncherItemActions,
    defaultLauncherPromptActions: DefaultLauncherPromptActions,
    onFavoriteIconSettled: (Launchable) -> Unit,
    onFavoriteMoved: (fromIndex: Int, toIndex: Int) -> Unit,
    emptyAreaActions: EmptyAreaActions,
    isRowFocusEnabled: Boolean,
    isPopupSwipeEnabled: Boolean,
    interaction: HomeInteraction,
    bottomPadding: Dp
) {
    val favoriteKeys: List<String> = rememberFavoriteKeys(home.favorites)
    val reorderState: ReorderableLazyListState = rememberHomeReorderState(
        listState = home.lazyListState,
        favoriteKeys = favoriteKeys,
        onMoveFavorite = onFavoriteMoved
    )
    Box(
        modifier = modifier
            .emptyAreaGestures(
                actions = emptyAreaActions,
                enabled = interaction.menuEnabled
            )
            .then(
                if (interaction.isResizing) {
                    Modifier.consumeTouches(onGestureEnd = interaction.onResizeOutsideTap)
                } else if (interaction.isEditingWidgets) {
                    Modifier.consumeTouches()
                } else {
                    Modifier
                }
            )
    ) {
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .alpha(if (interaction.isResizing || interaction.isEditingWidgets) RESIZE_DIMMED_ALPHA else 1f)
                .testTag(LAUNCHER_HOME_TEST_TAG),
            state = home.lazyListState,
            verticalArrangement = Arrangement.Top,
            contentPadding = PaddingValues(start = homeEdgePadding, end = homeEdgePadding, bottom = bottomPadding)
        ) {
            defaultLauncherPromptItem(
                home = home,
                railSide = railSide,
                actions = defaultLauncherPromptActions
            )
            favoriteItems(
                home = home,
                railSide = railSide,
                itemActions = itemActions,
                reorderableState = reorderState,
                onFavoriteIconSettled = onFavoriteIconSettled,
                isRowFocusEnabled = isRowFocusEnabled,
                isPopupSwipeEnabled = isPopupSwipeEnabled,
                blockInteraction = interaction.isResizing || interaction.isEditingWidgets
            )
        }
    }
}

@Composable
private fun rememberHomeReorderState(
    listState: LazyListState,
    favoriteKeys: List<String>,
    onMoveFavorite: (Int, Int) -> Unit,
    placeIds: List<Long> = emptyList(),
    onMovePlace: (Int, Int) -> Unit = { _, _ -> }
): ReorderableLazyListState = rememberReorderableLazyListState(listState) { from, to ->
    when (val reorder = resolveHomeReorder(from.key, to.key, placeIds, favoriteKeys)) {
        is HomeReorder.Place -> onMovePlace(reorder.fromIndex, reorder.toIndex)
        is HomeReorder.Favorite -> onMoveFavorite(reorder.fromIndex, reorder.toIndex)
        null -> Unit
    }
}

private fun LazyListScope.favoriteItems(
    home: LauncherUiState.Home,
    railSide: RailSide,
    itemActions: LauncherItemActions,
    reorderableState: ReorderableLazyListState,
    onFavoriteIconSettled: (Launchable) -> Unit,
    isRowFocusEnabled: Boolean,
    isPopupSwipeEnabled: Boolean,
    blockInteraction: Boolean = false,
    onBlockedGestureEnd: (() -> Unit)? = null
) {
    if (!home.isFavoritesLoaded) {
        // Home is waiting for its Favorites, so it shows no hint that could flash before they arrive.
        return
    }
    if (home.favorites.isEmpty()) {
        item(key = FAVORITES_EMPTY_HINT_KEY) {
            OutlinedText(
                text = stringResource(R.string.favorites_empty_hint),
                modifier = Modifier
                    .fillMaxWidth()
                    .favoritesContentPadding(railSide = railSide),
                style = MaterialTheme.typography.titleMedium
            )
        }
    } else {
        items(home.favorites, key = { favorite -> favoriteKey(favorite.key) }) { favorite ->
            val dragHandlePlacement: DragHandlePlacement = railSide.dragHandlePlacement()
            ReorderableItem(
                state = reorderableState,
                key = favoriteKey(favorite.key),
                enabled = home.isEditingFavorites
            ) { _ ->
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = if (blockInteraction) {
                        Modifier.consumeTouches(onGestureEnd = onBlockedGestureEnd)
                    } else {
                        Modifier
                    }
                ) {
                    if (home.isEditingFavorites && dragHandlePlacement.isBeforeContent) {
                        RailDragHandle(
                            railSide = railSide,
                            contentDescription = stringResource(R.string.reorder_favorite, favorite.name),
                            modifier = Modifier.draggableHandle()
                        )
                    }
                    HomeItem(
                        item = favorite,
                        isEditingFavorites = home.isEditingFavorites,
                        isFavorite = true,
                        isRowFocusEnabled = isRowFocusEnabled && !blockInteraction,
                        isPopupSwipeEnabled = isPopupSwipeEnabled,
                        itemActions = itemActions,
                        menuSuggestion = MenuSuggestion.None,
                        folderSummaryLine = home.folderSummaryLines[favorite.key],
                        notifications = home.notifications,
                        onIconSettled = { onFavoriteIconSettled(favorite) },
                        modifier = Modifier
                            .weight(1f)
                            .then(
                                if (home.isEditingFavorites) {
                                    Modifier
                                } else {
                                    Modifier.favoritesContentPadding(railSide = railSide)
                                }
                            )
                    )
                    if (home.isEditingFavorites && !dragHandlePlacement.isBeforeContent) {
                        RailDragHandle(
                            railSide = railSide,
                            contentDescription = stringResource(R.string.reorder_favorite, favorite.name),
                            modifier = Modifier.draggableHandle()
                        )
                    }
                }
            }
        }
    }
    items(home.suggestions, key = { suggestion -> suggestionKey(suggestion.key) }) { suggestion ->
        HomeSuggestionRow(
            suggestion = suggestion,
            railSide = railSide,
            itemActions = itemActions,
            isPopupSwipeEnabled = isPopupSwipeEnabled,
            isRowFocusEnabled = isRowFocusEnabled && !blockInteraction
        )
    }
}
