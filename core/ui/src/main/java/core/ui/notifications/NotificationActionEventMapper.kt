package core.ui.notifications

import core.data.notifications.NotificationActionResult
import core.ui.R as CoreUiR
import core.ui.widgets.WidgetEvent

/** The event a surface runs for a Notification action's result, or null when it shows nothing. */
fun NotificationActionResult.toWidgetEvent(): WidgetEvent? = when (this) {
    NotificationActionResult.ReplyFailed -> WidgetEvent.ShowMessage(message = CoreUiR.string.couldnt_send)
    NotificationActionResult.NoReply, NotificationActionResult.ReplySent -> null
}
