package core.data.prefs

import core.data.icons.model.DotAppearance
import core.data.icons.model.DotColor
import core.data.icons.model.IconAppearance
import core.data.icons.model.IconStyle
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map

/** The Home Notifications setting: whether Home rows show Notification previews. */
val Flow<Settings>.homeNotificationsEnabled: Flow<Boolean>
    get() = map { settings -> settings.homeNotificationsEnabled }.distinctUntilChanged()

/**
 * How every icon draws from these settings, with [accentColorArgb] the resolved Accent colour.
 * An Accent colour dot carries it in its [DotAppearance.Accent], so a change to it re-resolves
 * icons only while such a dot draws.
 */
fun Settings.iconAppearance(accentColorArgb: Int): IconAppearance = IconAppearance(
    shape = iconShape,
    reshapeOldIcons = reshapeOldIcons,
    style = iconStyle,
    dotAppearance = if (iconStyle == IconStyle.DOTS && dotColor == DotColor.ACCENT) {
        DotAppearance.Accent(accentColorArgb = accentColorArgb)
    } else {
        DotAppearance.Dominant
    }
)

/** The stored [settings] with the [iconAppearance] resolved from that same emission and the resolved Accent colour. */
data class SettingsWithIconAppearance(val settings: Settings, val iconAppearance: IconAppearance)

/**
 * The stored settings with how every icon draws, as a flow: the appearance is derived from the
 * same Settings emission the settings carry, together with the resolved Accent colour, so an
 * icon setting change never resolves with new settings and an old appearance.
 */
fun Flow<Settings>.settingsWithIconAppearance(accentColorArgb: Flow<Int>): Flow<SettingsWithIconAppearance> = combine(
    this,
    accentColorArgb
) { settings, resolvedAccentColorArgb ->
    SettingsWithIconAppearance(
        settings = settings,
        iconAppearance = settings.iconAppearance(accentColorArgb = resolvedAccentColorArgb)
    )
}.distinctUntilChanged()

/** The Show notifications in the App List setting. */
val Flow<Settings>.showNotificationsInAppList: Flow<Boolean>
    get() = map { settings -> settings.showNotificationsInAppList }.distinctUntilChanged()
