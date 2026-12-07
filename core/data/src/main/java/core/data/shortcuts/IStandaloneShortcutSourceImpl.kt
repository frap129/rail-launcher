package core.data.shortcuts

import core.data.profiles.IProfileSource
import core.data.room.dao.ShortcutPlaceholderMarkDao
import core.data.room.dao.StandaloneShortcutDao
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.map

/**
 * Resolves the stored Standalone shortcut keys through [shortcutSource] as they change.
 *
 * A Shortcut a Restore could not resolve, or a stored key from a Paused Profile, keeps its
 * placeholder until the platform resolves it as a live Shortcut. A key whose Profile Rail no
 * longer sees is never a placeholder.
 */
@OptIn(ExperimentalCoroutinesApi::class)
class IStandaloneShortcutSourceImpl(
    private val standaloneShortcutDao: StandaloneShortcutDao,
    private val shortcutPlaceholderMarkDao: ShortcutPlaceholderMarkDao,
    private val shortcutSource: IShortcutSource,
    private val profileSource: IProfileSource
) : IStandaloneShortcutSource {
    override val shortcuts: Flow<StandaloneShortcuts> = flow {
        val resolvedShortcuts: MutableMap<ShortcutKey, ShortcutLaunchable> = mutableMapOf()
        combine(
            standaloneShortcutDao.observeAll(),
            profileSource.profiles.map { profiles ->
                ShortcutProfiles(
                    users = profiles.mapTo(mutableSetOf()) { profile -> profile.user },
                    quietProfiles = profiles.filter { profile -> profile.isQuiet }.mapTo(mutableSetOf()) { profile -> profile.user }
                )
            },
            shortcutPlaceholderMarkDao.observeKeys()
        ) { records, profiles, markedKeys -> Triple(records, profiles, markedKeys.toSet()) }
            .flatMapLatest { (records, profiles, markedKeys) ->
                val storedShortcuts: List<StoredShortcut> = records.mapNotNull { record ->
                    ShortcutKey.parse(record.key)?.let { key -> StoredShortcut(key = key, storedKey = record.key) }
                }
                val keys: Set<ShortcutKey> = storedShortcuts.mapTo(mutableSetOf()) { stored -> stored.key }
                resolvedShortcuts.keys.retainAll(keys)
                shortcutSource.resolve(keys).map { resolution ->
                    resolution.shortcuts.forEach { (key, shortcut) -> resolvedShortcuts[key] = shortcut }
                    resolution.goneKeys.forEach { key -> resolvedShortcuts.remove(key) }
                    resolveStoredShortcuts(
                        storedShortcuts = storedShortcuts,
                        resolution = resolution,
                        profiles = profiles,
                        markedKeys = markedKeys,
                        resolvedShortcuts = resolvedShortcuts
                    )
                }
            }
            .distinctUntilChanged()
            .collect { shortcuts -> emit(shortcuts) }
    }

    private fun resolveStoredShortcuts(
        storedShortcuts: List<StoredShortcut>,
        resolution: ShortcutResolution,
        profiles: ShortcutProfiles,
        markedKeys: Set<String>,
        resolvedShortcuts: Map<ShortcutKey, ShortcutLaunchable>
    ): StandaloneShortcuts {
        val launchables: MutableList<ShortcutLaunchable> = mutableListOf()
        val unresolvedKeys: MutableSet<String> = mutableSetOf()
        storedShortcuts.forEach { stored ->
            val key: ShortcutKey = stored.key
            val shortcut: ShortcutLaunchable? = resolution.shortcuts[key] ?: key.placeholderShortcut(
                markedKeys = markedKeys,
                profiles = profiles,
                resolvedShortcuts = resolvedShortcuts
            )
            when {
                shortcut != null -> launchables += shortcut
                key !in resolution.goneKeys -> unresolvedKeys += stored.storedKey
            }
        }
        return StandaloneShortcuts(launchables = launchables, unresolvedKeys = unresolvedKeys)
    }

    private fun ShortcutKey.placeholderShortcut(
        markedKeys: Set<String>,
        profiles: ShortcutProfiles,
        resolvedShortcuts: Map<ShortcutKey, ShortcutLaunchable>
    ): ShortcutLaunchable? {
        if (!isShortcutPlaceholder(key = this, markedKeys = markedKeys, profiles = profiles)) {
            return null
        }
        return resolvedShortcuts[this] ?: toPlaceholderShortcut()
    }
}

private data class StoredShortcut(val key: ShortcutKey, val storedKey: String)
