package core.data.prefs

import core.data.icons.model.IconShape
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map

/** The Home Notifications setting: whether Home rows show Notification previews. */
val Flow<Settings>.homeNotificationsEnabled: Flow<Boolean>
    get() = map { settings -> settings.homeNotificationsEnabled }.distinctUntilChanged()

/** The Icon shape setting: the outline every icon draws in. */
val Flow<Settings>.iconShape: Flow<IconShape>
    get() = map { settings -> settings.iconShape }.distinctUntilChanged()

/** The Show notifications in the App List setting. */
val Flow<Settings>.showNotificationsInAppList: Flow<Boolean>
    get() = map { settings -> settings.showNotificationsInAppList }.distinctUntilChanged()
