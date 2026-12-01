package core.ui.notifications

import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.ui.res.stringResource
import core.data.notifications.NotificationPreview
import core.data.notifications.NotificationSnapshot
import core.ui.R
import core.ui.notifications.notificationAgeLabel

/**
 * A Home row's notification preview split for display: [content] may ellipsize, while [details]
 * holds the age and older count and must stay visible. [announcement] is the full preview a
 * screen reader speaks with the row.
 */
@Immutable
data class NotificationPreviewText(val content: String, val details: String, val announcement: String)

/**
 * The parts of a Home row's notification preview, read at [nowMillis]: the newest Notification's
 * sender or title and text, its age, and how many older Notifications it has.
 */
@Composable
fun notificationPreviewText(preview: NotificationPreview, nowMillis: Long): NotificationPreviewText {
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
        announcement = stringResource(R.string.launcher_item_description, content, details)
    )
}
