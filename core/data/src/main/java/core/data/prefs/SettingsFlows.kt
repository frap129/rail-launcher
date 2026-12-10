package core.data.prefs

import core.data.icons.model.IconAppearance
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map

/** The Home Notifications setting: whether Home rows show Notification previews. */
val Flow<Settings>.homeNotificationsEnabled: Flow<Boolean>
    get() = map { settings -> settings.homeNotificationsEnabled }.distinctUntilChanged()

/** How every icon draws: the Icon shape outline and whether Reshape old icons plates older icons in it. */
val Settings.iconAppearance: IconAppearance
    get() = IconAppearance(shape = iconShape, reshapeOldIcons = reshapeOldIcons)

/** How every icon draws, as a flow: the Icon shape and Reshape old icons settings together. */
val Flow<Settings>.iconAppearance: Flow<IconAppearance>
    get() = map { settings -> settings.iconAppearance }.distinctUntilChanged()

/** The Show notifications in the App List setting. */
val Flow<Settings>.showNotificationsInAppList: Flow<Boolean>
    get() = map { settings -> settings.showNotificationsInAppList }.distinctUntilChanged()
