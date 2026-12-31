package core.data.shortcuts

import android.os.UserHandle
import core.data.apps.model.AppProfile
import java.net.URLDecoder
import java.net.URLEncoder
import java.nio.charset.StandardCharsets

private const val KEY_PREFIX: String = "shortcut:"
private const val KEY_SEPARATOR: String = ":"
private const val USER_HANDLE_PREFIX: String = "UserHandle{"
private const val USER_HANDLE_SUFFIX: String = "}"
private const val USER_ID_OFFSET: Int = 100_000

/** The App Profiles that own these stored keys, skipping keys that are not Shortcuts. */
internal fun Iterable<String>.toShortcutAppProfiles(): Set<AppProfile> = mapNotNullTo(mutableSetOf()) { key ->
    ShortcutKey.parse(key)?.toAppProfile()
}

/** The identity of one shortcut published by an app in a user profile. */
data class ShortcutKey(val packageName: String, val id: String, val profile: UserHandle) {
    /** The publishing App's package and Profile. */
    fun toAppProfile(): AppProfile = AppProfile(packageName = packageName, profile = profile)

    /** The stored form: `shortcut:<packageName>:<urlEncoded(id)>:<profile>`. */
    fun format(): String =
        "$KEY_PREFIX$packageName$KEY_SEPARATOR${URLEncoder.encode(id, StandardCharsets.UTF_8.name())}$KEY_SEPARATOR$profile"

    companion object {
        /** Whether [key] is stored as a Shortcut key, even when it is malformed. */
        fun hasPrefix(key: String): Boolean = key.startsWith(KEY_PREFIX)

        /** Whether [value] has the stored `UserHandle{id}` Profile token shape. */
        internal fun isProfileToken(value: String): Boolean = profileUserId(value) != null

        /** Reads a [format]ted key, or null when [key] is malformed. */
        fun parse(key: String): ShortcutKey? {
            if (!key.startsWith(KEY_PREFIX)) {
                return null
            }
            val parts: List<String> = key.removePrefix(KEY_PREFIX).split(KEY_SEPARATOR, limit = 3)
            if (parts.size != 3) {
                return null
            }
            val packageName: String = parts[0]
            val id: String = decodeId(parts[1]) ?: return null
            val profile: UserHandle = parseProfile(parts[2]) ?: return null
            if (packageName.isBlank() || id.isEmpty()) {
                return null
            }
            return ShortcutKey(packageName = packageName, id = id, profile = profile)
        }
        private fun decodeId(encodedId: String): String? = runCatching {
            URLDecoder.decode(encodedId, StandardCharsets.UTF_8.name())
        }.getOrNull()
        private fun parseProfile(value: String): UserHandle? {
            val userId: Int = profileUserId(value) ?: return null
            return UserHandle.getUserHandleForUid(userId * USER_ID_OFFSET)
        }
        private fun profileUserId(value: String): Int? {
            if (!value.startsWith(USER_HANDLE_PREFIX) || !value.endsWith(USER_HANDLE_SUFFIX)) {
                return null
            }
            val digits: String = value.substring(USER_HANDLE_PREFIX.length, value.length - USER_HANDLE_SUFFIX.length)
            if (digits.isEmpty() || !digits.all { character -> character in '0'..'9' }) {
                return null
            }
            return digits.toIntOrNull()
        }
    }
}
