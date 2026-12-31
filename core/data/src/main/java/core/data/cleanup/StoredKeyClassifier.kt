package core.data.cleanup

import core.data.apps.model.App
import core.data.apps.model.AppProfile
import core.data.apps.model.packageRepresentatives
import core.data.icons.model.IconAppearance
import core.data.launchables.ILaunchableRepository
import core.data.launchables.LaunchableState
import core.data.launchables.isKeptKey
import core.data.launchables.model.Launchable
import core.data.prefs.IPreferencesRepository
import core.data.prefs.iconAppearance
import core.data.room.dao.ShortcutPlaceholderMarkDao
import core.data.shortcuts.IShortcutSource
import core.data.shortcuts.ShortcutKey
import core.data.shortcuts.ShortcutLaunchable
import core.data.shortcuts.ShortcutProfiles
import core.data.shortcuts.ShortcutResolution
import core.data.shortcuts.isShortcutPlaceholder
import core.data.shortcuts.representedBy
import core.data.shortcuts.toPlaceholderShortcut
import core.data.shortcuts.withResolvedIcon
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.transform

/** What Rail knows about one stored key. */
sealed interface StoredKeyState {
    /** The key resolves to [launchable]; a Shortcut resolves to its [ShortcutLaunchable]. */
    data class Present(val launchable: Launchable) : StoredKeyState

    /** A Kept Profile owns the key, so Rail keeps it until the Profile lists its Apps or is removed. */
    data object Kept : StoredKeyState

    /** The key's App or Profile still exists, but its Shortcut cannot be read right now. */
    data object Unresolved : StoredKeyState

    /** The key's Launchable, Shortcut or Profile no longer exists. */
    data object Stale : StoredKeyState
}

/** The shared classification of stored Launchable and Shortcut keys. */
interface IStoredKeyClassifier {
    /**
     * The state of every key in [keys], updated when the Launchables, Shortcuts or Icon appearance change.
     * Emits null until the Launchables load.
     */
    fun observe(keys: Flow<Set<String>>): Flow<Map<String, StoredKeyState>?>
}

/** Classifies stored keys with the Loaded Launchables, the platform's Shortcut resolution and the Icon appearance. */
@OptIn(ExperimentalCoroutinesApi::class)
class IStoredKeyClassifierImpl(
    private val launchableRepository: ILaunchableRepository,
    private val shortcutSource: IShortcutSource,
    private val shortcutPlaceholderMarkDao: ShortcutPlaceholderMarkDao,
    private val preferencesRepository: IPreferencesRepository
) : IStoredKeyClassifier {
    // Resolves the Shortcut keys once and reclassifies with each Launchable or icon appearance
    // change, so renames, icon settings and Folder edits do not restart the platform query.
    override fun observe(keys: Flow<Set<String>>): Flow<Map<String, StoredKeyState>?> = flow {
        var hasClassified: Boolean = false
        coroutineScope {
            val requestedKeys: Flow<Set<String>> = shareLatestValue(upstream = keys)
            emitAll(
                requestedKeys
                    .map { currentKeys ->
                        currentKeys.mapNotNullTo(mutableSetOf()) { key -> ShortcutKey.parse(key) }
                    }
                    .distinctUntilChanged()
                    .flatMapLatest { shortcutKeys ->
                        combine(
                            launchableRepository.launchableState,
                            requestedKeys,
                            shortcutSource.resolve(shortcutKeys),
                            shortcutPlaceholderMarkDao.observeKeys(),
                            preferencesRepository.iconAppearance
                        ) { state, currentKeys, resolution, markedKeys, iconAppearance ->
                            if (state.isAppListReady) {
                                classify(
                                    state = state,
                                    keys = currentKeys,
                                    resolution = resolution,
                                    markedKeys = markedKeys.toSet(),
                                    iconAppearance = iconAppearance
                                )
                            } else {
                                null
                            }
                        }
                    }
                    .transform { classification ->
                        if (classification != null) {
                            hasClassified = true
                        }
                        if (classification != null || !hasClassified) {
                            emit(classification)
                        }
                    }
                    .distinctUntilChanged()
            )
        }
    }

    private fun classify(
        state: LaunchableState,
        keys: Set<String>,
        resolution: ShortcutResolution,
        markedKeys: Set<String>,
        iconAppearance: IconAppearance
    ): Map<String, StoredKeyState> {
        val installedApps: Set<AppProfile> = state.launchables
            .filterIsInstance<App>()
            .mapTo(mutableSetOf()) { app -> AppProfile(packageName = app.packageName, profile = app.profile) }
        val representatives: Map<AppProfile, App> = state.launchables.packageRepresentatives()
        val profiles: ShortcutProfiles = ShortcutProfiles(users = state.profileUsers, quietProfiles = emptySet())
        return keys.associateWith { key ->
            classifyKey(
                key = key,
                state = state,
                installedApps = installedApps,
                representatives = representatives,
                resolution = resolution,
                markedKeys = markedKeys,
                profiles = profiles,
                iconAppearance = iconAppearance
            )
        }
    }

    private fun classifyKey(
        key: String,
        state: LaunchableState,
        installedApps: Set<AppProfile>,
        representatives: Map<AppProfile, App>,
        resolution: ShortcutResolution,
        markedKeys: Set<String>,
        profiles: ShortcutProfiles,
        iconAppearance: IconAppearance
    ): StoredKeyState {
        if (state.isKeptKey(key)) {
            return StoredKeyState.Kept
        }
        if (key in state.retainedKeys) {
            return StoredKeyState.Unresolved
        }
        val launchable: Launchable? = state.launchableFor(key)
        val shortcutKey: ShortcutKey? = ShortcutKey.parse(key)
        if (shortcutKey != null) {
            val shortcut: ShortcutLaunchable? = resolution.shortcuts[shortcutKey]
            return when {
                launchable != null -> StoredKeyState.Present(launchable = launchable)

                shortcut != null -> StoredKeyState.Present(launchable = shortcut.styledFor(iconAppearance = iconAppearance))

                isShortcutPlaceholder(key = shortcutKey, markedKeys = markedKeys, profiles = profiles) -> StoredKeyState.Present(
                    launchable = shortcutKey.toPlaceholderShortcut()
                        .representedBy(representatives = representatives)
                        .styledFor(iconAppearance = iconAppearance)
                )

                shortcutKey in resolution.goneKeys -> StoredKeyState.Stale

                shortcutKey.toAppProfile() in installedApps -> StoredKeyState.Unresolved

                else -> StoredKeyState.Stale
            }
        }
        return if (launchable == null) StoredKeyState.Stale else StoredKeyState.Present(launchable = launchable)
    }
}

private fun ShortcutLaunchable.styledFor(iconAppearance: IconAppearance): ShortcutLaunchable =
    withResolvedIcon(profileInfo = profileInfo, iconAppearance = iconAppearance)
