package core.data.notifications

/**
 * Runs a Notification's open, dismiss and action requests for every surface of the launcher.
 *
 * The handler keeps no state: a surface owns the Notifications it shows as Sent, and each call
 * reports its own reply's result back to it, so no other surface sees that reply or its message.
 */
interface INotificationActionHandler {
    /** Sends [key]'s content intent. */
    suspend fun open(key: String)

    /** Cancels the clearable Notification [key]. */
    suspend fun dismiss(key: String)

    /**
     * Runs [key]'s action [index], filling [replyText] into its RemoteInput, and reports what the
     * reply did so the calling surface shows Sent or its own couldn't-send message.
     */
    suspend fun runAction(key: String, index: Int, replyText: String? = null): NotificationActionResult
}

/** What a Notification action reported about the reply it carried. */
enum class NotificationActionResult {
    /** The action carried no reply, so the surface shows nothing. */
    NoReply,

    /** The inline reply was delivered, so the surface shows Sent. */
    ReplySent,

    /** The inline reply could not be delivered, so the surface shows its couldn't-send message. */
    ReplyFailed
}
