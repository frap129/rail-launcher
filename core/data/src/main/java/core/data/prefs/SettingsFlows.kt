package core.data.prefs

import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map

/** The Home Notifications setting: whether Home rows show Notification previews. */
val Flow<Settings>.homeNotificationsEnabled: Flow<Boolean>
    get() = map { settings -> settings.homeNotificationsEnabled }.distinctUntilChanged()

/** The Show notifications in the App List setting. */
val Flow<Settings>.showNotificationsInAppList: Flow<Boolean>
    get() = map { settings -> settings.showNotificationsInAppList }.distinctUntilChanged()
