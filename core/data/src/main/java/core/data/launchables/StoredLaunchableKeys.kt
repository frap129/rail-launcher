package core.data.launchables

import core.data.apps.model.App
import core.data.launches.LaunchCountRecord
import core.data.profiles.ProfileToken
import core.data.profiles.toProfileToken
import core.data.shortcuts.ShortcutKey
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.first

/** The Profile token of a stored Launchable or Shortcut key, or null when [key] carries none. */
internal fun String.profileToken(): ProfileToken? {
    val shortcut: ShortcutKey? = ShortcutKey.parse(this)
    if (shortcut != null) {
        return shortcut.profile.toProfileToken()
    }
    if (ShortcutKey.hasPrefix(this)) {
        return null
    }
    val token: String = substringAfterLast('_')
    return token.takeIf { value -> ShortcutKey.isProfileToken(value) }?.let { value -> ProfileToken(value) }
}

/**
 * Whether [key] belongs to a Profile whose keys Rail keeps: a Locked Profile, or a Private Space
 * whose Apps are not listed yet.
 */
fun LaunchableState.isKeptKey(key: String): Boolean = key.profileToken() in keptKeys

/** The key [key] resolves to: its own key, or the remaining activity's key after an Activity-alias swap. */
fun LaunchableState.resolvedKey(key: String): String = launchableFor(key = key)?.key ?: key

/** Whether the stored [storedKey] resolves to [targetKey], by exact key or by an Activity-alias swap. */
fun LaunchableState.resolvesTo(storedKey: String, targetKey: String): Boolean = resolvedKey(key = storedKey) == targetKey

/** The keys in [candidates] resolving to [targetKey], with no fallback when none do. */
fun LaunchableState.resolvingStoredKeys(candidates: List<String>, targetKey: String): List<String> =
    candidates.filter { candidate -> resolvesTo(storedKey = candidate, targetKey = targetKey) }

/**
 * The keys in [candidates] resolving to [targetKey], or [targetKey] itself when none do, so a
 * write with no stored row yet lands under the current key while reads of a swapped owner keep
 * finding the stored one. Callers pass every stored owner key of their kind.
 */
fun LaunchableState.storedKeysResolvingTo(candidates: List<String>, targetKey: String): List<String> =
    resolvingStoredKeys(candidates = candidates, targetKey = targetKey).ifEmpty { listOf(targetKey) }

/**
 * The one stored key among [candidates] a write for [targetKey] uses: [targetKey] itself when it
 * is stored, else the first stored key resolving to it, else [targetKey] so a first write lands
 * under the current key. Writes that must choose among stored candidates (preferences, Pop-up
 * owners and Widget owners) go through here; writes that only ask whether any stored key
 * resolves to the target use [resolvingStoredKeys] instead.
 */
fun LaunchableState.storedWriteKey(candidates: List<String>, targetKey: String): String =
    candidates.firstOrNull { candidate -> candidate == targetKey }
        ?: resolvingStoredKeys(candidates = candidates, targetKey = targetKey).firstOrNull()
        ?: targetKey

/** The launch counts of [launchCounts] grouped by the resolved key each stored key resolves to. */
fun LaunchableState.launchCountsByResolvedKey(launchCounts: List<LaunchCountRecord>): Map<String, List<LaunchCountRecord>> =
    launchCounts.groupBy { record -> resolvedKey(key = record.key) }

/** The package and Profile token an App activity key was stored under. */
internal data class StoredAppKey(val packageName: String, val profileToken: ProfileToken)

/** The package and Profile an App belongs to as a [StoredAppKey]. */
internal fun App.storedAppKey(): StoredAppKey = StoredAppKey(packageName = packageName, profileToken = profile.toProfileToken())

/**
 * [this] as the package and Profile token of a stored App activity key, or null when [this] is not
 * one: a package-level key, a Shortcut key, a Folder key or a deeplink never resolves this way.
 */
internal fun String.storedAppKey(): StoredAppKey? {
    if (ShortcutKey.hasPrefix(this)) {
        return null
    }
    val token: ProfileToken = profileToken() ?: return null
    val component: String = substringBeforeLast('_')
    val packageName: String = component.substringBefore('/')
    val activityName: String = component.substringAfter('/', missingDelimiterValue = "")
    if (!component.contains('/') || packageName.isBlank() || activityName.isBlank()) {
        return null
    }
    return StoredAppKey(packageName = packageName, profileToken = token)
}

/** The first loaded state of [this], awaiting it while the Launchables are still loading. */
internal suspend fun StateFlow<LaunchableState>.awaitLoadedLaunchableState(): LaunchableState =
    first { state -> state.readiness != LaunchableReadiness.Loading }

/**
 * These entries with each Launchable key in [resolutions] replaced by its resolved key. Entries
 * are grouped by [identityOf] applied to their Launchable key, so an entry kind keyed by more
 * than the Launchable key (a per-pack Custom icon choice, also keyed by its Icon pack) resolves
 * per identity against an exact entry for the resolved key, decided by [merge].
 */
internal fun <T> List<T>.withActivityAliasSwapResolvedKeys(
    resolutions: Map<String, String>,
    keyOf: (T) -> String,
    identityOf: (T, String) -> String = { _, launchableKey -> launchableKey },
    merge: (current: T, stored: T, resolvedKey: String) -> T
): List<T> {
    if (resolutions.isEmpty()) {
        return this
    }
    val resolvedByIdentity: MutableMap<String, T> = mutableMapOf()
    for (item in this) {
        resolvedByIdentity[identityOf(item, keyOf(item))] = item
    }
    for (item in this) {
        val resolvedKey: String = resolutions[keyOf(item)] ?: continue
        val identity: String = identityOf(item, resolvedKey)
        val current: T = resolvedByIdentity[identity] ?: item
        resolvedByIdentity[identity] = merge(current, item, resolvedKey)
    }
    return resolvedByIdentity.values.toList()
}

/**
 * The one Activity-alias swap rule over [apps], used by both the Launchable State lookup and the
 * resolution build: a stored App activity key whose component no longer exists resolves to the
 * single remaining launcher activity of the same package and Profile. The Apps are indexed once,
 * so each lookup is a key check and a map read.
 */
internal class ActivityAliasSwaps(apps: List<App>) {
    private val appKeys: Set<String> = apps.mapTo(mutableSetOf()) { app -> app.key }
    private val appsByStoredAppKey: Map<StoredAppKey, List<App>> = apps.groupBy { app -> app.storedAppKey() }

    /**
     * The key [storedKey] resolves to, or null when it is not an App activity key, its activity
     * still exists, or zero or several activities of its package and Profile remain.
     */
    fun resolutionFor(storedKey: String): String? {
        val identity: StoredAppKey = storedKey.storedAppKey() ?: return null
        if (storedKey in appKeys) {
            return null
        }
        return appsByStoredAppKey[identity]?.singleOrNull()?.key
    }

    /** The keys in [storedKeys] that resolve by a swap, each mapped to the key it resolves to. */
    fun resolutionsFor(storedKeys: Set<String>): Map<String, String> = storedKeys.mapNotNull { storedKey ->
        resolutionFor(storedKey = storedKey)?.let { resolvedKey -> storedKey to resolvedKey }
    }.toMap()
}
