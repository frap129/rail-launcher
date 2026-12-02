package core.ui.notifications

import androidx.compose.runtime.Immutable
import core.data.notifications.NotificationIdentity
import core.data.notifications.NotificationPreview

/**
 * The Notification state a launcher surface's rows show: each row's newest preview keyed by its
 * Launchable key, the Notification identities whose inline reply that surface delivered, and the
 * clock their ages are read at.
 */
@Immutable
data class NotificationPreviews(
    val previews: Map<String, NotificationPreview> = emptyMap(),
    val sentNotifications: Set<NotificationIdentity> = emptySet(),
    val nowMillis: Long = 0L
)
