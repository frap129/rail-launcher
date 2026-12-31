package core.data.testing

import android.content.ComponentName
import android.os.UserHandle
import core.data.apps.model.App
import core.data.icons.model.Icon
import core.data.launchables.LaunchableReadiness
import core.data.launchables.LaunchableState
import core.data.launchables.model.Launchable
import core.data.launchables.model.LaunchableGroup
import core.data.launchables.model.RailLaunchable
import core.data.launchables.toLaunchableGroups
import core.data.profiles.ProfileInfo
import core.data.profiles.ProfileKind
import core.data.profiles.ProfileToken
import core.data.profiles.toProfileToken
import java.util.Locale

private const val TEST_APP_USER_ID: Int = 0
private const val TEST_APP_NAME: String = "App"
private const val TEST_APP_PACKAGE_NAME: String = "com.example.app"

/** A package name used for private Apps in tests. */
const val PRIVATE_PACKAGE_NAME: String = "com.example.private"

/** The App name shared by menu and Settings row tests. */
const val APP_NAME: String = "Maps"

/** The custom Launchable name shared by customization, backup and Theme tests. */
const val TEST_CUSTOM_NAME: String = "Custom name"

/** The Rail Settings Builtin group used across launcher tests. */
fun createBuiltinGroup(): LaunchableGroup.Builtin = LaunchableGroup.Builtin(items = listOf(createRailLaunchable("Rail Settings")))

/** The App List groups [names] form in [locale], with the Rail Settings Builtin group and no Private Space. */
fun createAppListGroups(locale: Locale, names: List<String>): List<LaunchableGroup> = names.map { name -> createRailLaunchable(name) }
    .toLaunchableGroups(builtinGroup = createBuiltinGroup(), locale = locale)

/** A Rail Launchable with a predictable key for tests. */
fun createRailLaunchable(name: String, deeplink: String = "rail://$name"): RailLaunchable = RailLaunchable(
    defaultName = name,
    defaultIcon = Icon.RailIcon(resId = 0),
    deeplink = deeplink
)

/** A paused Gmail App in the Work profile. */
fun createPausedWorkApp(): App = createApp(
    name = "Gmail",
    packageName = "com.example.gmail",
    profileInfo = createProfileInfo(userId = WORK_USER_ID, kind = ProfileKind.Work, isQuiet = true),
    badgedLabel = "Work Gmail"
)

/** A copy of this App whose Profile is in quiet mode when [isQuiet], or out of it. */
fun App.withQuiet(isQuiet: Boolean): App = copy(profileInfo = profileInfo.copy(isQuiet = isQuiet))

/** An installed App with a predictable activity and key for tests, optionally renamed to [customName]. */
fun createApp(
    name: String = TEST_APP_NAME,
    packageName: String = TEST_APP_PACKAGE_NAME,
    profileInfo: ProfileInfo = createProfileInfo(userId = TEST_APP_USER_ID),
    badgedLabel: String = name,
    customName: String = name,
    firstInstallTime: Long = 0L,
    lastUpdateTime: Long = 0L,
    isRemovable: Boolean = true,
    isSystemApp: Boolean = false,
    isSuspended: Boolean = false
): App = App(
    defaultName = name,
    profileInfo = profileInfo,
    componentName = ComponentName(packageName, "$packageName.MainActivity"),
    badgedLabel = badgedLabel,
    name = customName,
    isPackageRepresentative = true,
    firstInstallTime = firstInstallTime,
    lastUpdateTime = lastUpdateTime,
    isRemovable = isRemovable,
    isSystemApp = isSystemApp,
    isSuspended = isSuspended
)

/** A copy of this App as it stands after an Activity-alias swap, enabled under its package's AliasActivity. */
fun App.afterActivityAliasSwap(): App = copy(
    componentName = ComponentName(packageName, "$packageName.AliasActivity")
)

/** The stored key format used before Apps were keyed by launcher activity: package name and Profile. */
fun App.packageLevelKey(): String = "${packageName}_$profile"

/** A private App in a Private Space Profile. */
fun createPrivateApp(
    name: String = "Secret",
    packageName: String = PRIVATE_PACKAGE_NAME,
    badgedLabel: String = "Private $name",
    firstInstallTime: Long = 0L
): App = createApp(
    name = name,
    packageName = packageName,
    profileInfo = createProfileInfo(userId = PRIVATE_USER_ID, kind = ProfileKind.Private),
    badgedLabel = badgedLabel,
    firstInstallTime = firstInstallTime
)

/** The Launchable State resolved from [groups] and [folders]. */
fun createLaunchableState(
    groups: List<LaunchableGroup>,
    folders: List<Launchable> = emptyList(),
    readiness: LaunchableReadiness = LaunchableReadiness.AppListReady,
    keptKeys: Set<ProfileToken> = emptySet(),
    retainedKeys: Set<String> = emptySet(),
    hiddenKeys: Set<String> = emptySet(),
    profileUsers: Set<UserHandle> = emptySet()
): LaunchableState = LaunchableState(
    groups = groups,
    launchables = groups.filterIsInstance<LaunchableGroup.Listed>().flatMap { group -> group.items } + folders,
    readiness = readiness,
    keptKeys = keptKeys,
    retainedKeys = retainedKeys,
    hiddenKeys = hiddenKeys,
    profileUsers = profileUsers
)

/** A Launchable State holding [launchables] in one Initial group, plus [folders]. */
fun createLoadedLaunchableState(
    launchables: List<Launchable>,
    folders: List<Launchable> = emptyList(),
    label: String = "A",
    readiness: LaunchableReadiness = LaunchableReadiness.AppListReady,
    keptKeys: Set<ProfileToken> = emptySet(),
    retainedKeys: Set<String> = emptySet(),
    hiddenKeys: Set<String> = emptySet(),
    profileUsers: Set<UserHandle> = emptySet()
): LaunchableState = createLaunchableState(
    groups = listOf(LaunchableGroup.InitialGroup(label = label, items = launchables)),
    folders = folders,
    readiness = readiness,
    keptKeys = keptKeys,
    retainedKeys = retainedKeys,
    hiddenKeys = hiddenKeys,
    profileUsers = profileUsers
)

/** The Launchable State while [app]'s Private Space is Locked: no Apps are listed and its keys are kept. */
fun createLockedPrivateAppState(app: App): LaunchableState = createLoadedLaunchableState(
    launchables = emptyList(),
    keptKeys = setOf(app.profile.toProfileToken())
)
