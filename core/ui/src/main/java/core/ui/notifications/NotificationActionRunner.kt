package core.ui.notifications

import core.data.notifications.INotificationActionHandler
import core.data.notifications.NotificationActionResult
import core.data.notifications.NotificationIdentity
import core.ui.widgets.WidgetEvent

/**
 * Runs [identity]'s Notification action [index] through [this] handler and reports a delivered
 * reply's identity to [onSent], so the calling surface owns that Notification's Sent state, and a
 * failure to [onEvent], so only the surface that sent the reply shows its couldn't-send message.
 */
suspend fun INotificationActionHandler.runNotificationAction(
    identity: NotificationIdentity,
    index: Int,
    replyText: String? = null,
    onSent: (NotificationIdentity) -> Unit,
    onEvent: suspend (WidgetEvent) -> Unit
) {
    val result: NotificationActionResult = runAction(key = identity.key, index = index, replyText = replyText)
    if (result == NotificationActionResult.ReplySent) {
        onSent(identity)
    }
    result.toWidgetEvent()?.let { event -> onEvent(event) }
}
