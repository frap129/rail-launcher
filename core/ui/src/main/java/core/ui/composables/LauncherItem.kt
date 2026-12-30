package core.ui.composables

import androidx.compose.foundation.Image
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Icon
import androidx.compose.material3.LocalTextStyle
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedback
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntRect
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.roundToIntRect
import compose.icons.FontAwesomeIcons
import compose.icons.fontawesomeicons.Regular
import compose.icons.fontawesomeicons.Solid
import compose.icons.fontawesomeicons.regular.Star
import compose.icons.fontawesomeicons.solid.ChevronRight
import compose.icons.fontawesomeicons.solid.Star
import core.data.apps.model.App
import core.data.folders.Folder
import core.data.launchables.model.Launchable
import core.data.notifications.identity
import core.data.prefs.RailSide
import core.ui.R
import core.ui.gestures.claimsEmptyAreaTouches
import core.ui.layout.minTouchTargetSize
import core.ui.notifications.NotificationPreviewLine
import core.ui.notifications.NotificationPreviewReplyButton
import core.ui.notifications.NotificationPreviewState
import core.ui.notifications.NotificationPreviewUi
import core.ui.notifications.NotificationPreviews
import core.ui.notifications.NotificationReply
import core.ui.notifications.notificationPreviewUi
import core.ui.notifications.rememberNotificationPreviewState
import core.ui.popups.PopupPlacementAnchor
import core.ui.popups.PopupRow
import core.ui.popups.PopupRowAnchor
import core.ui.popups.popupSwipe
import core.ui.theme.LaunchableIconMetrics
import core.ui.theme.launchableIconMetrics
import core.ui.util.performLongPressHaptic

private val favoriteStarSize: Dp = 28.dp
private val favoriteStarOutlineSize: Dp = 36.dp
private val folderSummaryChevronSize: Dp = 16.dp

/** The test tag on a Folder row's summary chevron. */
const val FOLDER_SUMMARY_CHEVRON_TEST_TAG: String = "folderSummaryChevron"

@Immutable
data class LauncherItemActions(
    val onItemTap: (Launchable, PopupPlacementAnchor?) -> Unit,
    val onItemLongPress: (Launchable, MenuSuggestion) -> Unit,
    val onToggleFavorite: (Launchable) -> Unit,
    val onItemOpenPopup: (Launchable, PopupRowAnchor) -> Unit,
    val onItemAnchorChanged: (Launchable, PopupRowAnchor) -> Unit,
    /** Opens the Notification [key] a row's preview shows. */
    val onOpenNotification: (String) -> Unit,
    /** Dismisses the Notification [key] a row's preview shows. */
    val onDismissNotification: (String) -> Unit,
    /** Sends [reply] through the Notification's action from a row's preview. */
    val onReplyNotification: (NotificationReply) -> Unit,
    val privateSpaceActions: PrivateSpaceActions,
    val railBounds: () -> Rect?,
    val railSide: RailSide
)

private class PopupRowAnchorHolder {
    var anchor: PopupRowAnchor? = null
}

private class LongPressGate {
    var isFired: Boolean = false
}

private fun List<Launchable>.favoriteKeys(): List<String> = map { launchable -> launchable.key }

@Composable
private fun joinedLauncherItemDescription(label: String, detail: String): String =
    stringResource(R.string.launcher_item_description, label, detail)

@Composable
internal fun launcherItemDescription(label: String, detail: String? = null, announcement: String? = null): String? {
    val parts: List<String> = listOfNotNull(detail, announcement)
    if (parts.isEmpty()) {
        return null
    }
    var description: String = label
    for (part in parts) {
        description = joinedLauncherItemDescription(label = description, detail = part)
    }
    return description
}

internal fun Modifier.contentDescriptionSemantics(description: String?, mergeDescendants: Boolean = false): Modifier =
    if (description == null) {
        this
    } else {
        semantics(mergeDescendants = mergeDescendants) { contentDescription = description }
    }

@Composable
fun rememberFavoriteKeys(favorites: List<Launchable>): List<String> = remember(favorites) { favorites.favoriteKeys() }

@Composable
internal fun rememberFavoriteKeySet(favorites: List<Launchable>): Set<String> = remember(favorites) { favorites.favoriteKeys().toHashSet() }

@Composable
fun LauncherItem(
    item: Launchable,
    isEditingFavorites: Boolean,
    isFavorite: Boolean,
    isRowFocusEnabled: Boolean,
    isPopupSwipeEnabled: Boolean,
    popupRow: PopupRow,
    itemActions: LauncherItemActions,
    secondaryText: String? = null,
    /** The Notification previews its rows show; the row takes the one keyed by its Launchable key. */
    notifications: NotificationPreviews = NotificationPreviews(),
    accessibilityAnnouncement: String? = null,
    menuSuggestion: MenuSuggestion = MenuSuggestion.None,
    onIconSettled: (() -> Unit)? = null,
    modifier: Modifier = Modifier,
    isInteractive: Boolean = true
) {
    val hapticFeedback: HapticFeedback = LocalHapticFeedback.current
    val density: Float = LocalDensity.current.density
    val iconMetrics: LaunchableIconMetrics = launchableIconMetrics()
    val layoutDirection: LayoutDirection = LocalLayoutDirection.current
    val openPopupLabel: String = stringResource(R.string.open_popup)
    val currentItem: Launchable by rememberUpdatedState(item)
    val currentItemActions: LauncherItemActions by rememberUpdatedState(itemActions)
    val currentMenuSuggestion: MenuSuggestion by rememberUpdatedState(menuSuggestion)
    val anchorHolder: PopupRowAnchorHolder = remember { PopupRowAnchorHolder() }
    val longPressGate: LongPressGate = remember { LongPressGate() }
    val openRow: () -> Unit = { currentItemActions.onItemTap(currentItem, anchorHolder.anchor) }
    val openLongPressMenu: () -> Unit = remember {
        {
            longPressGate.isFired = true
            currentItemActions.onItemLongPress(currentItem, currentMenuSuggestion)
            hapticFeedback.performLongPressHaptic()
        }
    }
    val canLongPressRow: Boolean = isInteractive && !isEditingFavorites
    val canOpenPopup: Boolean = canLongPressRow && (item is Folder || (isPopupSwipeEnabled && item is App))
    val canSwipePopup: Boolean = isPopupSwipeEnabled && canOpenPopup
    val canFocusRow: Boolean = isRowFocusEnabled && canLongPressRow
    val notificationPreview: NotificationPreviewUi? = notifications.previews[item.key]?.let { preview ->
        notificationPreviewUi(
            preview = preview,
            nowMillis = notifications.nowMillis,
            isReplySent = preview.newest.identity in notifications.sentNotifications,
            onOpen = { itemActions.onOpenNotification(preview.newest.key) },
            onDismiss = { itemActions.onDismissNotification(preview.newest.key) },
            onReply = itemActions.onReplyNotification
        )
    }
    // A Notification preview replaces the Folder summary, so only a shown summary draws its chevron.
    val isFolderSummaryShown: Boolean = item is Folder && secondaryText != null && notificationPreview == null
    val previewState: NotificationPreviewState? = rememberNotificationPreviewState(
        preview = notificationPreview,
        isInteractive = canLongPressRow
    )
    val rowDetails: String? = launcherItemDescription(
        label = item.accessibilityName,
        detail = notificationPreview?.announcement ?: secondaryText,
        announcement = accessibilityAnnouncement
    ).takeIf { !isEditingFavorites }
    // A Row focus row without details still announces its own name, so TalkBack hears it.
    val rowDescription: String? = rowDetails ?: item.accessibilityName.takeIf { canFocusRow }
    val accessibilityActions: List<CustomAccessibilityAction> = buildList {
        if (canOpenPopup) {
            add(
                CustomAccessibilityAction(label = openPopupLabel) {
                    val anchor: PopupRowAnchor? = anchorHolder.anchor
                    if (anchor == null) {
                        false
                    } else {
                        currentItemActions.onItemOpenPopup(currentItem, anchor)
                        true
                    }
                }
            )
        }
        previewState?.let { state -> addAll(state.accessibilityActions) }
    }
    val rowAlpha: Float = item.unavailableAlpha()
    CompositionLocalProvider(LocalTextStyle provides MaterialTheme.typography.titleMedium) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.Start,
            modifier = modifier
                .fillMaxWidth()
                .then(
                    if (isInteractive) {
                        Modifier
                            .claimsEmptyAreaTouches()
                            .alpha(rowAlpha)
                            .rowHoverAndFocusIndicator(isRowFocusEnabled = canFocusRow)
                    } else {
                        Modifier.alpha(rowAlpha)
                    }
                )
                .then(if (canFocusRow) Modifier.tracksRowFocus(onOpen = openRow) else Modifier)
                .then(if (canLongPressRow) Modifier.longPressMenuOnSecondaryClick(onLongPress = openLongPressMenu) else Modifier)
                .pointerInput(canLongPressRow) {
                    if (canLongPressRow) {
                        detectTapGestures(
                            onPress = { longPressGate.isFired = false },
                            onTap = { openRow() },
                            onLongPress = { openLongPressMenu() }
                        )
                    }
                }
                .popupSwipe(
                    enabled = canSwipePopup,
                    railSide = itemActions.railSide,
                    railBounds = itemActions.railBounds,
                    isSwipeBlocked = { longPressGate.isFired },
                    onSwipeOpen = {
                        anchorHolder.anchor?.let { anchor -> currentItemActions.onItemOpenPopup(currentItem, anchor) }
                    }
                )
                .onGloballyPositioned { coordinates ->
                    val bounds: Rect = coordinates.boundsInRoot()
                    val roundedBounds: IntRect = bounds.roundToIntRect()
                    val iconCenterPx: Float = iconMetrics.centerOffset.value * density
                    val iconCenterX: Float = if (layoutDirection == LayoutDirection.Rtl) {
                        bounds.right - iconCenterPx
                    } else {
                        bounds.left + iconCenterPx
                    }
                    val anchor: PopupRowAnchor = PopupRowAnchor(
                        row = popupRow,
                        rowTop = roundedBounds.top,
                        rowBottom = roundedBounds.bottom,
                        iconCenter = Offset(x = iconCenterX, y = bounds.top + iconCenterPx)
                    )
                    anchorHolder.anchor = anchor
                    if (isInteractive) {
                        currentItemActions.onItemAnchorChanged(currentItem, anchor)
                    }
                }
                .contentDescriptionSemantics(
                    description = rowDescription,
                    mergeDescendants = rowDetails != null
                )
                .then(
                    if (accessibilityActions.isEmpty()) {
                        Modifier
                    } else {
                        Modifier.semantics { customActions = accessibilityActions }
                    }
                )
        ) {
            if (isEditingFavorites) {
                FavoriteToggleStar(
                    isFavorite = isFavorite,
                    onClick = { currentItemActions.onToggleFavorite(currentItem) }
                )
            }
            LaunchableIcon(
                launchable = item,
                contentDescription = if (rowDescription == null) item.accessibilityName else null,
                onIconSettled = onIconSettled
            )
            Column(modifier = Modifier.weight(1f)) {
                OutlinedText(
                    text = item.name
                )
                if (previewState != null) {
                    NotificationPreviewLine(
                        state = previewState,
                        onLongPress = openLongPressMenu,
                        isBlocked = { longPressGate.isFired },
                        onPressStart = { longPressGate.isFired = false }
                    )
                } else if (secondaryText != null) {
                    LauncherSecondaryText(
                        text = secondaryText,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            }
            previewState?.let { state ->
                NotificationPreviewReplyButton(state = state, modifier = Modifier.align(Alignment.Bottom))
            }
            if (isFolderSummaryShown) {
                Icon(
                    modifier = Modifier
                        .size(folderSummaryChevronSize)
                        .testTag(FOLDER_SUMMARY_CHEVRON_TEST_TAG),
                    imageVector = FontAwesomeIcons.Solid.ChevronRight,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}

@Composable
private fun FavoriteToggleStar(isFavorite: Boolean, onClick: () -> Unit) {
    val label: String = stringResource(if (isFavorite) R.string.remove_from_favorites else R.string.add_to_favorites)
    val imageVector: ImageVector = if (isFavorite) FontAwesomeIcons.Solid.Star else FontAwesomeIcons.Regular.Star
    Box(
        modifier = Modifier
            .size(minTouchTargetSize)
            .clickable(onClick = onClick)
            .semantics { contentDescription = label },
        contentAlignment = Alignment.Center
    ) {
        Image(
            modifier = Modifier.size(favoriteStarOutlineSize),
            imageVector = imageVector,
            colorFilter = ColorFilter.tint(MaterialTheme.colorScheme.surfaceContainerLowest),
            contentDescription = null
        )
        Image(
            modifier = Modifier.size(favoriteStarSize),
            imageVector = imageVector,
            colorFilter = ColorFilter.tint(MaterialTheme.colorScheme.onSurface),
            contentDescription = null
        )
    }
}
