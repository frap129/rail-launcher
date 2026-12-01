package feature.launcher

import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Card
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.hapticfeedback.HapticFeedback
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import core.data.launchables.model.Launchable
import core.data.prefs.RailSide
import core.ui.R as CoreUiR
import core.ui.composables.HomeItem
import core.ui.composables.HomeSuggestionRow
import core.ui.composables.LauncherItemActions
import core.ui.composables.MenuSuggestion
import core.ui.composables.OutlinedText
import core.ui.composables.rememberFavoriteKeys
import core.ui.composables.scrollrail.RailDragHandle
import core.ui.gestures.LocalWidgetSwipeState
import core.ui.gestures.WidgetSwipeState
import core.ui.gestures.homeSwipes
import core.ui.layout.DragHandlePlacement
import core.ui.layout.HomeReorder
import core.ui.layout.dragHandlePlacement
import core.ui.layout.favoritesContentPadding
import core.ui.layout.homeContentPaddingValues
import core.ui.layout.homeEdgePadding
import core.ui.layout.resolveHomeReorder
import core.ui.model.data.FAVORITES_EMPTY_HINT_KEY
import core.ui.model.data.favoriteKey
import core.ui.model.data.suggestionKey
import core.ui.util.consumeTouches
import core.ui.util.performLongPressHaptic
import core.ui.widgets.CappedWidgetArea
import core.ui.widgets.EditMergeState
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

private const val LAUNCHER_HOME_TEST_TAG: String = "launcherHome"
private const val DEFAULT_LAUNCHER_PROMPT_KEY: String = "defaultLauncherPrompt"
private val defaultLauncherPromptPadding: Dp = 16.dp
private val defaultLauncherPromptSpacing: Dp = 8.dp

/** What the default launcher prompt asks Home to request, dismiss or turn off. */
data class DefaultLauncherPromptActions(val onRequestHomeRole: () -> Unit, val onDismiss: () -> Unit, val onTurnOff: () -> Unit)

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
    itemActions: LauncherItemActions,
    folderSummaries: Map<String, String>,
    defaultLauncherPromptActions: DefaultLauncherPromptActions,
    onFavoriteIconSettled: (Launchable) -> Unit,
    onFavoriteMoved: (fromIndex: Int, toIndex: Int) -> Unit,
    onEmptyAreaLongPress: () -> Unit,
    onSwipeUp: () -> Unit,
    isSwipeUpEnabled: Boolean,
    onSwipeDown: () -> Unit,
    isSwipeDownEnabled: Boolean,
    isResizing: Boolean,
    isEditingWidgets: Boolean,
    isRowFocusEnabled: Boolean,
    isPopupSwipeEnabled: Boolean,
    onResizeOutsideTap: () -> Unit
) {
    val hapticFeedback: HapticFeedback = LocalHapticFeedback.current
    val widgetSwipeState: WidgetSwipeState = remember { WidgetSwipeState() }
    val layout: WidgetAreaLayout = widgetArea.state.layout
    val layoutMode: Boolean = layout is WidgetAreaLayout.Capped
    val menuEnabled: Boolean = widgetArea.actions.menuEnabled
    val interaction: HomeInteraction = HomeInteraction(
        menuEnabled = menuEnabled,
        isResizing = isResizing,
        isEditingWidgets = isEditingWidgets,
        onResizeOutsideTap = onResizeOutsideTap
    )
    BoxWithConstraints(
        modifier = modifier
            .fillMaxSize()
            .safeDrawingPadding()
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
                        FavoritesBottomArea(
                            modifier = Modifier.fillMaxWidth().weight(1f),
                            home = home,
                            railSide = railSide,
                            itemActions = itemActions,
                            folderSummaries = folderSummaries,
                            defaultLauncherPromptActions = defaultLauncherPromptActions,
                            onFavoriteIconSettled = onFavoriteIconSettled,
                            onFavoriteMoved = onFavoriteMoved,
                            onEmptyAreaLongPress = onEmptyAreaLongPress,
                            isRowFocusEnabled = isRowFocusEnabled,
                            isPopupSwipeEnabled = isPopupSwipeEnabled,
                            interaction = interaction
                        )
                    }
                }

                WidgetAreaLayout.Uncapped -> {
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
                            .homeEmptyAreaLongPress(
                                hapticFeedback = hapticFeedback,
                                enabled = menuEnabled && !interaction.isResizing,
                                onLongPress = onEmptyAreaLongPress
                            )
                            .testTag(LAUNCHER_HOME_TEST_TAG),
                        state = home.lazyListState,
                        verticalArrangement = Arrangement.Top,
                        contentPadding = PaddingValues(
                            start = homeEdgePadding,
                            top = homeEdgePadding,
                            end = homeEdgePadding,
                            bottom = homeEdgePadding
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
                            folderSummaries = folderSummaries,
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

private fun Modifier.homeEmptyAreaLongPress(hapticFeedback: HapticFeedback, enabled: Boolean, onLongPress: () -> Unit): Modifier =
    pointerInput(enabled) {
        if (enabled) {
            detectTapGestures(
                onLongPress = {
                    hapticFeedback.performLongPressHaptic()
                    onLongPress()
                }
            )
        }
    }

@Composable
private fun FavoritesBottomArea(
    modifier: Modifier,
    home: LauncherUiState.Home,
    railSide: RailSide,
    itemActions: LauncherItemActions,
    folderSummaries: Map<String, String>,
    defaultLauncherPromptActions: DefaultLauncherPromptActions,
    onFavoriteIconSettled: (Launchable) -> Unit,
    onFavoriteMoved: (fromIndex: Int, toIndex: Int) -> Unit,
    onEmptyAreaLongPress: () -> Unit,
    isRowFocusEnabled: Boolean,
    isPopupSwipeEnabled: Boolean,
    interaction: HomeInteraction
) {
    val hapticFeedback: HapticFeedback = LocalHapticFeedback.current
    val favoriteKeys: List<String> = rememberFavoriteKeys(home.favorites)
    val reorderState: ReorderableLazyListState = rememberHomeReorderState(
        listState = home.lazyListState,
        favoriteKeys = favoriteKeys,
        onMoveFavorite = onFavoriteMoved
    )
    Box(
        modifier = modifier
            .homeEmptyAreaLongPress(
                hapticFeedback = hapticFeedback,
                enabled = interaction.menuEnabled,
                onLongPress = onEmptyAreaLongPress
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
            contentPadding = PaddingValues(start = homeEdgePadding, end = homeEdgePadding, bottom = homeEdgePadding)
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
                folderSummaries = folderSummaries,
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
    folderSummaries: Map<String, String>,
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
                        secondaryText = folderSummaries[favorite.key],
                        notificationPreview = home.notificationPreviews[favorite.key],
                        nowMillis = home.nowMillis,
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
