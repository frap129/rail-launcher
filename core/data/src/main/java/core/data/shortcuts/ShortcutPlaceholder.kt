package core.data.shortcuts

import android.os.UserHandle

/** The Profiles Rail sees, and which of them are Paused. */
data class ShortcutProfiles(val users: Set<UserHandle>, val quietProfiles: Set<UserHandle>)

/**
 * Whether [key] shows as a Shortcut placeholder: its Profile is still seen and either a Restore
 * marked it or its Profile is Paused.
 */
fun isShortcutPlaceholder(key: ShortcutKey, markedKeys: Set<String>, profiles: ShortcutProfiles): Boolean =
    key.profile in profiles.users && (key.format() in markedKeys || key.profile in profiles.quietProfiles)
