package core.data.testing

import android.os.UserHandle
import core.data.icons.model.Icon
import core.data.icons.model.IconShape
import core.data.icons.model.IconStyle
import core.data.prefs.Settings
import core.data.profiles.ProfileInfo
import core.data.shortcuts.ShortcutLaunchable

const val FIRST_SHORTCUT_ID: String = "first"
const val SECOND_SHORTCUT_ID: String = "second"
const val FIRST_PACKAGE_NAME: String = "com.example.first"
const val SECOND_PACKAGE_NAME: String = "com.example.second"
const val THIRD_PACKAGE_NAME: String = "com.example.third"

/** The default icon of a Shortcut with [shortcutId] published as [packageName] in [profile]. */
fun createShortcutIcon(
    packageName: String,
    shortcutId: String = FIRST_SHORTCUT_ID,
    profile: UserHandle = createUserHandle(userId = PERSONAL_USER_ID)
): Icon.ShortcutIcon = Icon.ShortcutIcon(packageName = packageName, shortcutId = shortcutId, profile = profile)

/** A Shortcut with test labels and [profile]. */
fun createShortcut(
    packageName: String,
    profile: UserHandle = createUserHandle(userId = PERSONAL_USER_ID),
    shortcutId: String = FIRST_SHORTCUT_ID,
    shortLabel: String = "Shortcut",
    longLabel: String = shortLabel,
    isEnabled: Boolean = true,
    profileInfo: ProfileInfo? = null
): ShortcutLaunchable = ShortcutLaunchable(
    packageName = packageName,
    shortcutId = shortcutId,
    profile = profile,
    shortLabel = shortLabel,
    longLabel = longLabel,
    isEnabled = isEnabled,
    profileInfo = profileInfo
)

/** An Icon appearance [settings] case and the literal [expectedIcon] it draws for a base Shortcut icon. */
data class ShortcutAppearanceCase(val settings: Settings, val expectedIcon: Icon)

/**
 * The ordered Icon appearance cases Shortcut icon tests share: a non-default Icon shape, another
 * shape, Reshape old icons on and the Dots Icon style, so each live change is covered.
 */
fun shortcutAppearanceCases(baseIcon: Icon): List<ShortcutAppearanceCase> = listOf(
    ShortcutAppearanceCase(
        settings = createSettings(iconShape = IconShape.CIRCLE),
        expectedIcon = Icon.ShapedIcon(icon = baseIcon, shape = IconShape.CIRCLE)
    ),
    ShortcutAppearanceCase(
        settings = createSettings(iconShape = IconShape.SQUARE),
        expectedIcon = Icon.ShapedIcon(icon = baseIcon, shape = IconShape.SQUARE)
    ),
    ShortcutAppearanceCase(
        settings = createSettings(iconShape = IconShape.SQUARE, reshapeOldIcons = true),
        expectedIcon = Icon.ReshapedIcon(icon = baseIcon, shape = IconShape.SQUARE)
    ),
    ShortcutAppearanceCase(
        settings = createSettings(iconShape = IconShape.SQUARE, reshapeOldIcons = true, iconStyle = IconStyle.DOTS),
        expectedIcon = Icon.DotIcon.DominantDotIcon(icon = baseIcon)
    )
)
