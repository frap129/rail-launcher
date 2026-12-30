package core.data.prefs

import kotlinx.coroutines.flow.Flow

/** The Floating button settings stored in Room, defaulting to off with no Tap action. */
interface IFloatingButtonSettingsRepository {
    val settings: Flow<FloatingButtonSettings>

    suspend fun setEnabled(enabled: Boolean)

    /**
     * Stores [action], pins any Shortcut it names and releases the previous Shortcut once no
     * stored place still needs it.
     */
    suspend fun setTapAction(action: TapAction)

    /** Clears the Tap action when it names a Launchable whose key is in [keys], releasing any Shortcut no place still needs. */
    suspend fun clearTapTargets(keys: Set<String>)
}
