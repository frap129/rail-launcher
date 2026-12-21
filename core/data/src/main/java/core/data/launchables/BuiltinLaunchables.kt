package core.data.launchables

import core.data.R
import core.data.icons.model.Icon
import core.data.launchables.model.RailLaunchable

private const val RAIL_SETTINGS_NAME: String = "Rail Settings"
private const val RAIL_SETTINGS_DEEPLINK: String = "rail-launcher://settings/main"

/** Rail's built-in Settings Launchable. */
internal fun railSettingsLaunchable(): RailLaunchable = RailLaunchable(
    defaultName = RAIL_SETTINGS_NAME,
    defaultIcon = Icon.RailIcon(R.drawable.settings_icon),
    deeplink = RAIL_SETTINGS_DEEPLINK
)
