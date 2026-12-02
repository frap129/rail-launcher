package core.ui.notifications

import androidx.compose.foundation.LocalIndication
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.PressInteraction
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import core.ui.R
import core.ui.composables.LauncherSecondaryText
import core.ui.gestures.previewDismissSwipe

private val secondaryTrailingGap: Dp = 4.dp

/** The labels a row's Notification preview and its TalkBack actions use. */
@Immutable
internal data class NotificationPreviewActionLabels(val open: String, val dismiss: String)

/**
 * A row's Notification [preview] as its row shows it, with the [labels] its line and TalkBack
 * actions use. While not [isInteractive], as during Edit Favorites, the preview is inert.
 */
@Stable
internal data class NotificationPreviewState(
    val preview: NotificationPreviewText,
    val isInteractive: Boolean,
    val labels: NotificationPreviewActionLabels
) {
    /**
     * The TalkBack actions the preview offers its row: opening its newest Notification and
     * dismissing it when it is clearable. An inert preview offers none.
     */
    val accessibilityActions: List<CustomAccessibilityAction>
        get() = if (isInteractive) interactiveAccessibilityActions() else emptyList()

    private fun interactiveAccessibilityActions(): List<CustomAccessibilityAction> = buildList {
        add(
            CustomAccessibilityAction(label = labels.open) {
                preview.onOpen()
                true
            }
        )
        preview.onDismiss?.let { onDismiss ->
            add(
                CustomAccessibilityAction(label = labels.dismiss) {
                    onDismiss()
                    true
                }
            )
        }
    }
}

/** [preview] as its row shows it while [isInteractive], or null when the row has no preview. */
@Composable
internal fun rememberNotificationPreviewState(preview: NotificationPreviewText?, isInteractive: Boolean): NotificationPreviewState? {
    if (preview == null) {
        return null
    }
    return NotificationPreviewState(
        preview = preview,
        isInteractive = isInteractive,
        labels = NotificationPreviewActionLabels(
            open = stringResource(R.string.notification_open),
            dismiss = stringResource(R.string.notification_dismiss)
        )
    )
}

/**
 * A row's Notification preview line: [state]'s text, its age and older count. Tapping the line
 * opens the Notification, swiping it dismisses it, and long-pressing it opens the row's menu.
 * [isBlocked] reports when that menu owns the gesture, and [onPressStart] lets the row clear it.
 * An inert preview stays visible.
 */
@Composable
internal fun NotificationPreviewLine(
    state: NotificationPreviewState,
    onLongPress: () -> Unit,
    isBlocked: () -> Boolean,
    onPressStart: () -> Unit
) {
    val preview: NotificationPreviewText = state.preview
    val isInteractive: Boolean = state.isInteractive
    val previewInteractionSource: MutableInteractionSource = remember { MutableInteractionSource() }
    if (isInteractive) {
        LaunchedEffect(previewInteractionSource) {
            previewInteractionSource.interactions.collect { interaction ->
                if (interaction is PressInteraction.Press) {
                    onPressStart()
                }
            }
        }
    }
    val lineModifier: Modifier = if (isInteractive) {
        Modifier
            .combinedClickable(
                interactionSource = previewInteractionSource,
                indication = LocalIndication.current,
                onClickLabel = state.labels.open,
                onLongClick = onLongPress,
                onClick = preview.onOpen
            )
            .previewDismissSwipe(onDismiss = preview.onDismiss, isBlocked = isBlocked)
    } else {
        Modifier.fillMaxWidth()
    }
    Row(
        modifier = lineModifier,
        horizontalArrangement = Arrangement.spacedBy(secondaryTrailingGap),
        verticalAlignment = Alignment.CenterVertically
    ) {
        LauncherSecondaryText(
            text = preview.content,
            modifier = Modifier.weight(1f, fill = !isInteractive)
        )
        Text(
            text = preview.details,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1,
            softWrap = false
        )
    }
}
