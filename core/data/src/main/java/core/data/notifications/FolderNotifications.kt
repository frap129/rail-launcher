package core.data.notifications

import core.data.popups.PopupContentResolver
import core.data.popups.PopupItem

/** A Folder's members with notifications: their names in item order and the notifications they have. */
data class FolderNotifications(val memberNames: List<String>, val notifications: List<NotificationSnapshot>)

/**
 * Each Folder's members with notifications, keyed by the Folder key, matched by package and
 * Profile exactly as a Pop-up matches its items' notifications.
 */
fun foldersWithNotifications(
    folderMembers: Map<String, List<PopupItem>>,
    notifications: List<NotificationSnapshot>
): Map<String, FolderNotifications> = folderMembers.mapNotNull { (folderKey, items) ->
    val notificationsByMember: Map<String, List<NotificationSnapshot>> =
        PopupContentResolver.itemNotifications(items = items, notifications = notifications)
    if (notificationsByMember.isEmpty()) {
        null
    } else {
        folderKey to FolderNotifications(
            memberNames = items
                .filter { item -> item.launchable.key in notificationsByMember }
                .map { item -> item.launchable.name },
            notifications = notificationsByMember.values.flatten()
        )
    }
}.toMap()
