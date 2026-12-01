package core.data.notifications

/** Runs Notification requests through the one [INotificationSource] Rail keeps, reporting each reply's result. */
class INotificationActionHandlerImpl(private val notificationSource: INotificationSource) : INotificationActionHandler {
    override suspend fun open(key: String) {
        notificationSource.open(key)
    }

    override suspend fun dismiss(key: String) {
        notificationSource.dismiss(key)
    }

    override suspend fun runAction(key: String, index: Int, replyText: String?): NotificationActionResult {
        val didRun: Boolean = notificationSource.runAction(key = key, index = index, replyText = replyText)
        if (replyText == null) {
            return NotificationActionResult.NoReply
        }
        return if (didRun) NotificationActionResult.ReplySent else NotificationActionResult.ReplyFailed
    }
}
