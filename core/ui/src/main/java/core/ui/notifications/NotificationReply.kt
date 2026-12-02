package core.ui.notifications

import core.data.notifications.NotificationIdentity

/** One inline reply sent through [identity]'s Notification action [actionIndex], carrying its [text]. */
data class NotificationReply(val identity: NotificationIdentity, val actionIndex: Int, val text: String)
