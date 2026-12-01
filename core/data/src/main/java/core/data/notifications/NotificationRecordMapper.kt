package core.data.notifications

import android.app.Notification
import android.app.NotificationManager
import android.os.Bundle
import android.service.notification.NotificationListenerService.Ranking
import android.service.notification.NotificationListenerService.RankingMap
import android.service.notification.StatusBarNotification
import androidx.core.app.NotificationCompat

private val ONGOING_FLAGS: Int = Notification.FLAG_ONGOING_EVENT or Notification.FLAG_FOREGROUND_SERVICE
private val SILENT_IMPORTANCES: IntRange = NotificationManager.IMPORTANCE_MIN..NotificationManager.IMPORTANCE_LOW

/** Reads the platform notification into the source-agnostic record, classified by [rankingMap]. */
fun StatusBarNotification.toNotificationRecord(rankingMap: RankingMap?, previousTraits: NotificationTraits? = null): NotificationRecord =
    toNotificationRecord(importance = rankingMap.importanceOf(key = key), previousTraits = previousTraits)

/**
 * Reads the platform notification into the source-agnostic record, classifying it by its [importance].
 * An unranked importance keeps [previousTraits]' silence; a new notification without one is not silent.
 */
internal fun StatusBarNotification.toNotificationRecord(importance: Int, previousTraits: NotificationTraits? = null): NotificationRecord {
    val extras: Bundle = notification.extras
    val messages: List<String> = NotificationCompat.MessagingStyle
        .extractMessagingStyleFromNotification(notification)
        ?.messages
        ?.mapNotNull { message -> message.text?.toString()?.takeIf { text -> text.isNotBlank() } }
        .orEmpty()
    return NotificationRecord(
        key = key,
        packageName = packageName,
        profile = user,
        postTime = postTime,
        title = extras.getCharSequence(Notification.EXTRA_TITLE)?.toString().orEmpty(),
        text = extras.getCharSequence(Notification.EXTRA_TEXT)?.toString().orEmpty(),
        bigText = extras.getCharSequence(Notification.EXTRA_BIG_TEXT)?.toString().orEmpty(),
        messages = messages,
        isClearable = isClearable,
        actions = notification.actions.orEmpty().map { action -> action.toNotificationAction() },
        isGroupSummary = notification.flags and Notification.FLAG_GROUP_SUMMARY != 0,
        groupKey = groupKey,
        traits = NotificationTraits(
            isOngoing = notification.flags and ONGOING_FLAGS != 0,
            isSilent = when (importance) {
                NotificationManager.IMPORTANCE_UNSPECIFIED -> previousTraits?.isSilent ?: false
                else -> importance in SILENT_IMPORTANCES
            },
            isMediaStyle = extras.containsKey(Notification.EXTRA_MEDIA_SESSION)
        )
    )
}

fun StatusBarNotification.toNotificationHandle(): NotificationHandle = NotificationHandle(
    contentIntent = notification.contentIntent,
    isAutoCancel = notification.flags and Notification.FLAG_AUTO_CANCEL != 0,
    actions = notification.actions.orEmpty().toList()
)

/** The system importance of [key]'s notification, or [NotificationManager.IMPORTANCE_UNSPECIFIED] without a ranking. */
internal fun RankingMap?.importanceOf(key: String): Int {
    val ranking: Ranking = Ranking()
    return if (this != null && getRanking(key, ranking)) ranking.importance else NotificationManager.IMPORTANCE_UNSPECIFIED
}

private fun Notification.Action.toNotificationAction(): NotificationAction = NotificationAction(
    label = title?.toString().orEmpty(),
    hasRemoteInput = remoteInputs?.isNotEmpty() == true
)
