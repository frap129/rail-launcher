package core.data.notifications

import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged

/** The visible notifications while [isEnabled], or none while the consumer's setting is off. */
fun Flow<List<NotificationSnapshot>>.notificationsWhileEnabled(isEnabled: Flow<Boolean>): Flow<List<NotificationSnapshot>> =
    combine(this, isEnabled) { notifications, enabled ->
        if (enabled) notifications else emptyList()
    }.distinctUntilChanged()
