package core.ui.notifications

import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.ui.res.stringResource
import core.data.notifications.NotificationPreview
import core.data.notifications.NotificationSnapshot
import core.ui.R
import core.ui.notifications.notificationAgeLabel

/**
 * A row's rendered notification preview: [content] may ellipsize, while [details] holds the age
 * and older count and must stay visible. [announcement] is the full preview a screen reader speaks
 * with the row, [onOpen] opens the Notification it shows, and [onDismiss] dismisses it, or is null
 * when the Notification is not clearable and so cannot be dismissed.
 */
@Immutable
data class NotificationPreviewText(
    val content: String,
    val details: String,
    val announcement: String,
    val onOpen: () -> Unit,
    val onDismiss: (() -> Unit)?
)

/**
 * The parts of a Home row's notification preview, read at [nowMillis]: the newest Notification's
 * sender or title and text, its age, and how many older Notifications it has. [onOpen] opens that
 * newest Notification and [onDismiss] dismisses it when it is clearable.
 */
@Composable
fun notificationPreviewText(
    preview: NotificationPreview,
    nowMillis: Long,
    onOpen: () -> Unit,
    onDismiss: () -> Unit
): NotificationPreviewText {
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
    return NotificationPreviewText(
        content = content,
        details = details,
        announcement = stringResource(R.string.launcher_item_description, content, details),
        onOpen = onOpen,
        onDismiss = onDismiss.takeIf { newest.isClearable }
    )
}
