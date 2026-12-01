package core.data.notifications

import core.data.launchables.model.Launchable
import core.data.popups.PopupContentResolver

/** A Home or App List row's newest Notification and how many older ones it has. */
data class NotificationPreview(val newest: NotificationSnapshot, val olderCount: Int)

/**
 * The newest notification of each Launchable that has one, keyed by the Launchable key.
 * The notifications are matched by package and Profile exactly as a Pop-up matches its owner's.
 */
fun notificationPreviews(launchables: List<Launchable>, notifications: List<NotificationSnapshot>): Map<String, NotificationPreview> =
    launchables.mapNotNull { launchable ->
        val ownerNotifications: List<NotificationSnapshot> = PopupContentResolver.notificationsFor(
            owner = launchable,
            notifications = notifications
        )
        val newest: NotificationSnapshot = ownerNotifications.maxByOrNull { snapshot -> snapshot.postTime }
            ?: return@mapNotNull null
        launchable.key to NotificationPreview(newest = newest, olderCount = ownerNotifications.size - 1)
    }.toMap()
