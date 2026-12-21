package core.data.launchables

import core.data.apps.model.App
import core.data.icons.IIconRepository
import core.data.icons.model.Icon
import core.data.icons.model.IconAppearance
import core.data.icons.model.IconStyle
import core.data.icons.model.shapedFor

/** The Icon pack and Auto-fill icons resolved for a list of Apps, keyed by App key. */
internal data class AppPackIcons(val packIcons: Map<String, Icon>, val autoFilledIcons: Map<String, Icon>)

/**
 * The Icon pack and Auto-fill icons for [apps] under [iconPack], [autoFill] and [iconStyle]: one
 * read of the selected pack's icons, and Auto-fill icons only for the Apps the pack leaves out
 * while [autoFill] is on and the style is Icons, so Dots never colours one.
 */
internal suspend fun IIconRepository.readAppPackIcons(
    apps: List<App>,
    iconPack: String?,
    autoFill: Boolean,
    iconStyle: IconStyle
): AppPackIcons {
    val packIcons: Map<String, Icon> = iconPack
        ?.let { packPackageName -> getAppIcons(packPackageName = packPackageName, apps = apps) }
        .orEmpty()
    val autoFilledIcons: Map<String, Icon> = iconPack
        ?.takeIf { autoFill && iconStyle == IconStyle.ICONS }
        ?.let { packPackageName ->
            val uncoveredApps: List<App> = apps.filter { app -> app.key !in packIcons }
            if (uncoveredApps.isEmpty()) {
                emptyMap()
            } else {
                getAutoFilledAppIcons(currentPackPackageName = packPackageName, apps = uncoveredApps)
            }
        }
        .orEmpty()
    return AppPackIcons(packIcons = packIcons, autoFilledIcons = autoFilledIcons)
}

/** This App's resolved icon: [customIcon] if it has one, then its pack, Auto-fill or default icon, in [iconAppearance]. */
internal fun App.resolveAppIcon(
    customIcon: Icon?,
    packIcons: Map<String, Icon>,
    autoFilledIcons: Map<String, Icon>,
    iconAppearance: IconAppearance
): Icon = (customIcon ?: packIcons[key] ?: autoFilledIcons[key] ?: defaultIcon).shapedFor(iconAppearance = iconAppearance)
