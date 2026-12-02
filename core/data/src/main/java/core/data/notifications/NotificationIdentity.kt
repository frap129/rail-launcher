package core.data.notifications

/** The identity of one Notification post: [key] names the Notification and [postTime] the post under it. */
data class NotificationIdentity(val key: String, val postTime: Long)

/** This Notification's post identity; a newer post under the same key is a different identity. */
val NotificationSnapshot.identity: NotificationIdentity get() = NotificationIdentity(key = key, postTime = postTime)
