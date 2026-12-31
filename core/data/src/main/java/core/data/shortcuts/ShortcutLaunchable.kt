package core.data.shortcuts

import android.content.Context
import android.content.pm.LauncherApps
import android.content.pm.ShortcutInfo
import android.os.UserHandle
import core.data.apps.model.App
import core.data.apps.model.AppProfile
import core.data.icons.model.Icon
import core.data.icons.model.IconAppearance
import core.data.icons.model.badgedFor
import core.data.icons.model.shapedFor
import core.data.launchables.model.Launchable
import core.data.launchables.model.LaunchableAppearance
import core.data.profiles.ProfileInfo
import core.util.openApplicationDetailsSettings

/** A launcher shortcut published by an app in a user profile. */
data class ShortcutLaunchable(
    val packageName: String,
    val shortcutId: String,
    override val profile: UserHandle,
    val shortLabel: String,
    val longLabel: String,
    val isEnabled: Boolean = true,
    /** Whether this is a placeholder for a stored Shortcut the platform cannot resolve yet. */
    override val isPlaceholder: Boolean = false,
    val profileInfo: ProfileInfo? = null,
    override val defaultName: String = longLabel.ifBlank { shortLabel },
    override val name: String = defaultName,
    override val defaultIcon: Icon = Icon.ShortcutIcon(packageName = packageName, shortcutId = shortcutId, profile = profile),
    override val icon: Icon = defaultIcon,
    val badgedLabel: String = defaultName,
    /** The name of the App that publishes this Shortcut when it is a Search result, or null elsewhere. */
    val publisherName: String? = null
) : Launchable() {
    override val key: String = ShortcutKey(packageName = packageName, id = shortcutId, profile = profile).format()

    override val isPaused: Boolean get() = profileInfo?.isQuiet == true

    override val isDisabled: Boolean get() = !isEnabled

    override val supportsCustomIcon: Boolean = true

    override val accessibilityName: String
        get() = accessibilityLabel(
            name = name,
            badgedLabel = badgedLabel,
            isPersonal = profileInfo?.kind?.isPersonal != false
        )

    override fun withCustomization(appearance: LaunchableAppearance): ShortcutLaunchable =
        copy(name = appearance.name, icon = appearance.icon)

    override fun launch(context: Context) {
        val launcherApps: LauncherApps = context.getSystemService(LauncherApps::class.java)
        launcherApps.startShortcut(packageName, shortcutId, null, null, profile)
    }

    fun openAppInfo(context: Context) {
        context.openApplicationDetailsSettings(packageName = packageName, profile = profile)
    }
}

/**
 * This Shortcut with its Profile set, its default icon badged for [profileInfo], and its icon
 * drawn in [iconAppearance], keeping [customIcon] ahead of the badged icon when one is given.
 */
fun ShortcutLaunchable.withResolvedIcon(
    profileInfo: ProfileInfo?,
    iconAppearance: IconAppearance,
    customIcon: Icon? = null
): ShortcutLaunchable {
    val badgedIcon: Icon = if (profileInfo == null) {
        defaultIcon
    } else {
        Icon.ShortcutIcon(packageName = packageName, shortcutId = shortcutId, profile = profile)
            .badgedFor(profile = profileInfo)
    }
    return copy(
        profileInfo = profileInfo,
        defaultIcon = badgedIcon,
        icon = (customIcon ?: badgedIcon).shapedFor(iconAppearance = iconAppearance)
    )
}

/** Resolves [this] Shortcut published by [owner], applying Rail's label fallbacks. */
fun ShortcutInfo.toShortcutLaunchable(
    owner: AppProfile,
    profileInfo: ProfileInfo? = null,
    iconAppearance: IconAppearance = IconAppearance.PLAIN
): ShortcutLaunchable {
    val shortLabel: String = shortLabel?.toString()?.takeIf { label -> label.isNotBlank() } ?: owner.packageName
    val longLabel: String = longLabel?.toString()?.takeIf { label -> label.isNotBlank() } ?: shortLabel
    return ShortcutLaunchable(
        packageName = owner.packageName,
        shortcutId = id,
        profile = owner.profile,
        shortLabel = shortLabel,
        longLabel = longLabel,
        isEnabled = isEnabled
    ).withResolvedIcon(profileInfo = profileInfo, iconAppearance = iconAppearance)
}

/** The placeholder Rail keeps for this stored Shortcut until the platform resolves it. */
fun ShortcutKey.toPlaceholderShortcut(): ShortcutLaunchable = ShortcutLaunchable(
    packageName = packageName,
    shortcutId = id,
    profile = profile,
    shortLabel = packageName,
    longLabel = packageName,
    isPlaceholder = true
)

/**
 * Returns this placeholder with the name, badged label and Profile of the Package representative of
 * its App and Profile in [representatives]. Anything but a placeholder, and a placeholder nothing
 * represents, is returned unchanged.
 */
fun ShortcutLaunchable.representedBy(representatives: Map<AppProfile, App>): ShortcutLaunchable {
    if (!isPlaceholder) {
        return this
    }
    val representative: App = representatives[AppProfile(packageName = packageName, profile = profile)] ?: return this
    return copy(
        shortLabel = representative.name,
        longLabel = representative.name,
        profileInfo = representative.profileInfo,
        defaultName = representative.name,
        name = representative.name,
        badgedLabel = representative.badgedLabel
    )
}
