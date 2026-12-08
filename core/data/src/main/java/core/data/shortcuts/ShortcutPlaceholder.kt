package core.data.shortcuts

import android.os.UserHandle
import core.data.profiles.ProfileInfo

/** The Profiles Rail sees, and which of them are Paused. */
data class ShortcutProfiles(val users: Set<UserHandle>, val quietProfiles: Set<UserHandle>)

/** The [ShortcutProfiles] of [profiles]: every Profile Rail sees, and the Paused ones. */
fun List<ProfileInfo>.toShortcutProfiles(): ShortcutProfiles = ShortcutProfiles(
    users = mapTo(mutableSetOf()) { profile -> profile.user },
    quietProfiles = filter { profile -> profile.isQuiet }.mapTo(mutableSetOf()) { profile -> profile.user }
)

/**
 * Whether [key] shows as a Shortcut placeholder: its Profile is still seen and either a Restore
 * marked it or its Profile is Paused.
 */
fun isShortcutPlaceholder(key: ShortcutKey, markedKeys: Set<String>, profiles: ShortcutProfiles): Boolean =
    key.profile in profiles.users && (key.format() in markedKeys || key.profile in profiles.quietProfiles)
