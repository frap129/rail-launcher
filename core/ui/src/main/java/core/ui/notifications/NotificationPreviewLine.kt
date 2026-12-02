package core.ui.notifications

import androidx.compose.foundation.LocalIndication
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.PressInteraction
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import compose.icons.FontAwesomeIcons
import compose.icons.fontawesomeicons.Solid
import compose.icons.fontawesomeicons.solid.Reply
import core.ui.R
import core.ui.composables.LauncherSecondaryText
import core.ui.gestures.previewDismissSwipe

private val notificationReplyIconSize: Dp = 16.dp
private val secondaryTrailingGap: Dp = 4.dp
private val replyFieldTopPadding: Dp = 4.dp

/** The preview's open reply field, shared by its line, its reply affordance and the row's TalkBack actions. */
@Stable
internal class NotificationPreviewReplyState {
    var isReplying: Boolean by mutableStateOf(false)
        private set

    fun toggleReplyField() {
        isReplying = !isReplying
    }

    fun openReplyField() {
        isReplying = true
    }
}

/** The labels a row's Notification preview and its TalkBack actions use. */
@Immutable
internal data class NotificationPreviewActionLabels(val open: String, val dismiss: String, val reply: String)

/**
 * A row's Notification [preview] as its row shows it: the [labels] its line and TalkBack actions
 * use, and the [replyState] of its reply field, or null when it offers no reply. While not
 * [isInteractive], as during Edit Favorites, the preview is inert.
 */
@Stable
internal data class NotificationPreviewState(
    val preview: NotificationPreviewUi,
    val isInteractive: Boolean,
    val labels: NotificationPreviewActionLabels,
    val replyState: NotificationPreviewReplyState?
) {
    /**
     * The TalkBack actions the preview offers its row: opening its newest Notification, dismissing
     * it when it is clearable, and opening the reply field. An inert preview offers none.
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
        replyState?.let { state ->
            add(
                CustomAccessibilityAction(label = labels.reply) {
                    state.openReplyField()
                    true
                }
            )
        }
    }
}

/** [preview] as its row shows it while [isInteractive], or null when the row has no preview. */
@Composable
internal fun rememberNotificationPreviewState(preview: NotificationPreviewUi?, isInteractive: Boolean): NotificationPreviewState? {
    if (preview == null) {
        return null
    }
    val reply: NotificationPreviewReply? = preview.reply?.takeIf { isInteractive }
    return NotificationPreviewState(
        preview = preview,
        isInteractive = isInteractive,
        labels = NotificationPreviewActionLabels(
            open = stringResource(R.string.notification_open),
            dismiss = stringResource(R.string.notification_dismiss),
            reply = stringResource(R.string.notification_reply)
        ),
        replyState = reply?.let { remember(reply.identity) { NotificationPreviewReplyState() } }
    )
}

/**
 * A row's Notification preview line: [state]'s text, its age and older count, and, while its reply
 * field is open, the field or its Sent label. Tapping the line opens the Notification, swiping it
 * dismisses it, and long-pressing it opens the row's menu. [isBlocked] reports when that menu owns
 * the gesture, and [onPressStart] lets the row clear it. An inert preview stays visible.
 */
@Composable
internal fun NotificationPreviewLine(
    state: NotificationPreviewState,
    onLongPress: () -> Unit,
    isBlocked: () -> Boolean,
    onPressStart: () -> Unit
) {
    val preview: NotificationPreviewUi = state.preview
    val isInteractive: Boolean = state.isInteractive
    val replyState: NotificationPreviewReplyState? = state.replyState
    val previewInteractionSource: MutableInteractionSource = remember { MutableInteractionSource() }
    val reply: NotificationPreviewReply? = preview.reply.takeIf { isInteractive }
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
    Column {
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
        if (replyState?.isReplying == true && reply != null) {
            key(reply.identity) {
                if (reply.isSent) {
                    NotificationSentLabel()
                } else {
                    NotificationReplyField(
                        modifier = Modifier.padding(top = replyFieldTopPadding),
                        onSend = reply.onSend,
                        requestFocus = true
                    )
                }
            }
        }
    }
}

/** [state]'s reply affordance, a trailing button beside its row's name and line, shown only while it offers a reply. */
@Composable
internal fun NotificationPreviewReplyButton(state: NotificationPreviewState, modifier: Modifier = Modifier) {
    val replyState: NotificationPreviewReplyState = state.replyState ?: return
    val label: String = state.labels.reply
    IconButton(modifier = modifier.semantics { contentDescription = label }, onClick = replyState::toggleReplyField) {
        Icon(
            modifier = Modifier.size(notificationReplyIconSize),
            imageVector = FontAwesomeIcons.Solid.Reply,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}
