package core.data.shortcuts

import android.os.UserHandle
import core.data.profiles.IProfileSource
import core.data.room.dao.RestoredShortcutDao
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
 * placeholder until the platform resolves it as a live Shortcut.
 */
@OptIn(ExperimentalCoroutinesApi::class)
class IStandaloneShortcutSourceImpl(
    private val standaloneShortcutDao: StandaloneShortcutDao,
    private val restoredShortcutDao: RestoredShortcutDao,
    private val shortcutSource: IShortcutSource,
    private val profileSource: IProfileSource
) : IStandaloneShortcutSource {
    override val shortcuts: Flow<StandaloneShortcuts> = flow {
        val resolvedShortcuts: MutableMap<ShortcutKey, ShortcutLaunchable> = mutableMapOf()
        combine(
            standaloneShortcutDao.observeAll(),
            profileSource.profiles.map { profiles ->
                profiles.filter { profile -> profile.isQuiet }.mapTo(mutableSetOf()) { profile -> profile.user }
            },
            restoredShortcutDao.observeKeys()
        ) { records, quietProfiles, restoredKeys -> Triple(records, quietProfiles, restoredKeys.toSet()) }
            .flatMapLatest { (records, quietProfiles, restoredKeys) ->
                val storedShortcuts: List<StoredShortcut> = records.mapNotNull { record ->
                    ShortcutKey.parse(record.key)?.let { key ->
                        StoredShortcut(key = key, storedKey = record.key, isRestored = record.key in restoredKeys)
                    }
                }
                val keys: Set<ShortcutKey> = storedShortcuts.mapTo(mutableSetOf()) { stored -> stored.key }
                resolvedShortcuts.keys.retainAll(keys)
                shortcutSource.resolve(keys).map { resolution ->
                    resolution.shortcuts.forEach { (key, shortcut) -> resolvedShortcuts[key] = shortcut }
                    resolution.goneKeys.forEach { key -> resolvedShortcuts.remove(key) }
                    resolveStoredShortcuts(
                        storedShortcuts = storedShortcuts,
                        resolution = resolution,
                        quietProfiles = quietProfiles,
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
        quietProfiles: Set<UserHandle>,
        resolvedShortcuts: Map<ShortcutKey, ShortcutLaunchable>
    ): StandaloneShortcuts {
        val launchables: MutableList<ShortcutLaunchable> = mutableListOf()
        val unresolvedKeys: MutableSet<String> = mutableSetOf()
        storedShortcuts.forEach { stored ->
            val key: ShortcutKey = stored.key
            val shortcut: ShortcutLaunchable? = resolution.shortcuts[key] ?: key.placeholderShortcut(
                quietProfiles = quietProfiles,
                isRestored = stored.isRestored,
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
        quietProfiles: Set<UserHandle>,
        isRestored: Boolean,
        resolvedShortcuts: Map<ShortcutKey, ShortcutLaunchable>
    ): ShortcutLaunchable? {
        if (!isRestored && profile !in quietProfiles) {
            return null
        }
        return resolvedShortcuts[this] ?: toPlaceholderShortcut()
    }
}

private data class StoredShortcut(val key: ShortcutKey, val storedKey: String, val isRestored: Boolean)
