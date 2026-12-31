package core.data.testing

import android.os.UserHandle
import core.data.apps.model.App
import core.data.icons.model.Icon
import core.data.icons.model.IconShape
import core.data.icons.model.IconStyle
import core.data.launchables.LaunchableState
import core.data.launchables.model.Launchable
import core.data.prefs.Settings
import core.data.profiles.ProfileInfo
import core.data.shortcuts.ShortcutKey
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

/** The package, representative name and renamed representative name of Shortcut placeholder tests. */
const val SHORTCUT_PLACEHOLDER_PACKAGE_NAME: String = "com.example.messages"
const val SHORTCUT_PLACEHOLDER_REPRESENTATIVE_NAME: String = "Messages Stub"
const val SHORTCUT_PLACEHOLDER_RENAMED_NAME: String = "Messages Renamed"

/** A Launchables list and the literal name its Shortcut placeholder shows. */
data class ShortcutPlaceholderNameCase(val launchables: List<Launchable>, val expectedName: String)

/** The Shortcut key for a Shortcut placeholder test in [profileInfo]. */
fun createShortcutPlaceholderKey(profileInfo: ProfileInfo = createProfileInfo(userId = PERSONAL_USER_ID)): ShortcutKey = ShortcutKey(
    packageName = SHORTCUT_PLACEHOLDER_PACKAGE_NAME,
    id = FIRST_SHORTCUT_ID,
    profile = profileInfo.user
)

/** A loaded Launchable State holding [launchables] and [folders] with [profileInfo]'s Profile seen. */
fun shortcutPlaceholderState(
    launchables: List<Launchable>,
    folders: List<Launchable> = emptyList(),
    profileInfo: ProfileInfo = createProfileInfo(userId = PERSONAL_USER_ID)
): LaunchableState = createLoadedLaunchableState(
    launchables = launchables,
    folders = folders,
    profileUsers = setOf(profileInfo.user)
)

private val noRepresentativeCase: ShortcutPlaceholderNameCase = ShortcutPlaceholderNameCase(
    launchables = emptyList(),
    expectedName = SHORTCUT_PLACEHOLDER_PACKAGE_NAME
)

/** A Package representative App in [profileInfo] with the system label and an optional [customName]. */
fun createShortcutPlaceholderRepresentative(
    profileInfo: ProfileInfo = createProfileInfo(userId = PERSONAL_USER_ID),
    customName: String = SHORTCUT_PLACEHOLDER_REPRESENTATIVE_NAME
): App = createApp(
    name = SHORTCUT_PLACEHOLDER_REPRESENTATIVE_NAME,
    packageName = SHORTCUT_PLACEHOLDER_PACKAGE_NAME,
    profileInfo = profileInfo,
    customName = customName
)

/** The Shortcut placeholder name cases in order: install, rename, remove, for [profileInfo]. */
fun shortcutPlaceholderNameCases(
    profileInfo: ProfileInfo = createProfileInfo(userId = PERSONAL_USER_ID)
): List<ShortcutPlaceholderNameCase> = listOf(
    ShortcutPlaceholderNameCase(
        launchables = listOf(createShortcutPlaceholderRepresentative(profileInfo = profileInfo)),
        expectedName = SHORTCUT_PLACEHOLDER_REPRESENTATIVE_NAME
    ),
    ShortcutPlaceholderNameCase(
        launchables = listOf(
            createShortcutPlaceholderRepresentative(
                profileInfo = profileInfo,
                customName = SHORTCUT_PLACEHOLDER_RENAMED_NAME
            )
        ),
        expectedName = SHORTCUT_PLACEHOLDER_RENAMED_NAME
    ),
    noRepresentativeCase
)

/** The live Package representative install, rename and removal steps for a Shortcut placeholder in [profileInfo]. */
fun shortcutPlaceholderNameTransition(
    profileInfo: ProfileInfo = createProfileInfo(userId = PERSONAL_USER_ID)
): List<ShortcutPlaceholderNameCase> = listOf(noRepresentativeCase) + shortcutPlaceholderNameCases(profileInfo)
