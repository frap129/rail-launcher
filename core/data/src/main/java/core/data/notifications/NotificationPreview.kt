package core.data.notifications

import core.data.folders.Folder
import core.data.launchables.model.Launchable
import core.data.popups.PopupContentResolver

/** A Home or App List row's newest Notification and how many older ones it has. */
data class NotificationPreview(val newest: NotificationSnapshot, val olderCount: Int)

/**
 * The newest notification of each Launchable that has one, keyed by the Launchable key.
 * An App's notifications are matched by package and Profile exactly as a Pop-up matches its owner's;
 * a Folder shows the newest of its [folderNotifications].
 */
fun notificationPreviews(
    launchables: List<Launchable>,
    notifications: List<NotificationSnapshot>,
    folderNotifications: Map<String, FolderNotifications>
): Map<String, NotificationPreview> = launchables.mapNotNull { launchable ->
    val matchedNotifications: List<NotificationSnapshot> = when (launchable) {
        is Folder -> folderNotifications[launchable.key]?.notifications.orEmpty()
        else -> PopupContentResolver.notificationsFor(owner = launchable, notifications = notifications)
    }
    val newest: NotificationSnapshot = matchedNotifications.maxByOrNull { snapshot -> snapshot.postTime }
        ?: return@mapNotNull null
    launchable.key to NotificationPreview(newest = newest, olderCount = matchedNotifications.size - 1)
}.toMap()
