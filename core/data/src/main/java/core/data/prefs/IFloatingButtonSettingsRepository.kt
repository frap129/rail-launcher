package core.data.prefs

import kotlinx.coroutines.flow.Flow

/** The Floating button settings stored in Room, defaulting to off with no Tap action. */
interface IFloatingButtonSettingsRepository {
    val settings: Flow<FloatingButtonSettings>

    suspend fun setEnabled(enabled: Boolean)

    suspend fun setTapAction(action: TapAction)
}
