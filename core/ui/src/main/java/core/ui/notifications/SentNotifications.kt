package core.ui.notifications

import core.data.notifications.NotificationIdentity
import core.data.notifications.NotificationSnapshot
import core.data.notifications.identity
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update

/**
 * The Notifications whose inline reply one launcher surface delivered, which its rows show as
 * Sent. Each surface keeps its own instance.
 */
class SentNotifications {
    private val mutableSentIdentities: MutableStateFlow<Set<NotificationIdentity>> = MutableStateFlow(emptySet())

    /** The Sent Notification identities, changing whenever one is marked or cleared. */
    val sentIdentities: StateFlow<Set<NotificationIdentity>> = mutableSentIdentities.asStateFlow()

    /** Marks [identity]'s Notification as Sent. */
    fun markSent(identity: NotificationIdentity) {
        mutableSentIdentities.update { sent -> sent + identity }
    }

    /** Forgets every Sent Notification, for a surface whose rows closed. */
    fun clearSent() {
        mutableSentIdentities.value = emptySet()
    }
}

/**
 * The Sent Notifications one launcher surface shows: of the [marked] ones, those [shown] still
 * holds. A Notification the surface stopped showing is never shown as Sent again, even if the same
 * post returns, while one marked later is.
 */
data class ShownSentNotifications(val marked: Set<NotificationIdentity> = emptySet(), val shown: Set<NotificationIdentity> = emptySet()) {
    /** The Sent Notifications after [marked] changes or the surface shows [notifications]. */
    fun track(marked: Set<NotificationIdentity>, notifications: Collection<NotificationSnapshot>): ShownSentNotifications {
        val present: Set<NotificationIdentity> = notifications.mapTo(mutableSetOf()) { snapshot -> snapshot.identity }
        val retained: Set<NotificationIdentity> = (shown + (marked - this.marked)).intersect(marked)
        return ShownSentNotifications(marked = marked, shown = retained.intersect(present))
    }
}
