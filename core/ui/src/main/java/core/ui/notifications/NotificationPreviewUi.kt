package core.ui.notifications

import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.ui.res.stringResource
import core.data.notifications.NotificationIdentity
import core.data.notifications.NotificationPreview
import core.data.notifications.NotificationSnapshot
import core.data.notifications.identity
import core.ui.R
import core.ui.popups.notificationActionLayout

/**
 * A row's rendered notification preview: [content] may ellipsize, while [details] holds the age
 * and older count and must stay visible. [announcement] is the full preview a screen reader speaks
 * with the row, [onOpen] opens the newest Notification, and [onDismiss] dismisses it, or is null
 * when the Notification is not clearable and so cannot be dismissed. [reply] sends its inline
 * reply, or is null when it accepts none.
 */
@Immutable
data class NotificationPreviewUi(
    val content: String,
    val details: String,
    val announcement: String,
    val onOpen: () -> Unit,
    val onDismiss: (() -> Unit)?,
    val reply: NotificationPreviewReply?
)

/**
 * The newest Notification's inline reply: [identity] names the post it replies to, [onSend] sends
 * its reply text, and [isSent] is whether this surface already delivered it.
 */
@Immutable
data class NotificationPreviewReply(val identity: NotificationIdentity, val onSend: (String) -> Unit, val isSent: Boolean)

/**
 * The parts of a row's Notification preview, read at [nowMillis]: the newest Notification's sender
 * or title and text, its age, and how many older Notifications it has. [onOpen] opens that newest
 * Notification, [onDismiss] dismisses it when it is clearable, and [onReply] sends its inline
 * reply when it accepts one. Home and the App List both show their previews through it.
 */
@Composable
fun notificationPreviewUi(
    preview: NotificationPreview,
    nowMillis: Long,
    isReplySent: Boolean,
    onOpen: () -> Unit,
    onDismiss: () -> Unit,
    onReply: (NotificationReply) -> Unit
): NotificationPreviewUi {
    val newest: NotificationSnapshot = preview.newest
    val content: String = when {
        newest.title.isBlank() -> newest.body
        newest.body.isBlank() -> newest.title
        else -> stringResource(R.string.notification_preview_content, newest.title, newest.body)
    }
    val age: String = notificationAgeLabel(postTime = newest.postTime, nowMillis = nowMillis)
    val details: String = if (preview.olderCount > 0) {
        stringResource(R.string.notification_preview_older, age, preview.olderCount)
    } else {
        age
    }
    val replyIndex: Int = notificationActionLayout(actions = newest.actions).replyIndex
    return NotificationPreviewUi(
        content = content,
        details = details,
        announcement = stringResource(R.string.launcher_item_description, content, details),
        onOpen = onOpen,
        onDismiss = onDismiss.takeIf { newest.isClearable },
        reply = replyIndex.takeIf { index -> index >= 0 }?.let { index ->
            NotificationPreviewReply(
                identity = newest.identity,
                onSend = { text ->
                    onReply(NotificationReply(identity = newest.identity, actionIndex = index, text = text))
                },
                isSent = isReplySent
            )
        }
    )
}
