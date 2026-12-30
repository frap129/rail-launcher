package core.data.prefs

import kotlinx.coroutines.flow.Flow

/** The Floating button settings stored in Room, defaulting to off with no Tap or Swipe-up action, no chosen corner and no vertical offset. */
interface IFloatingButtonSettingsRepository {
    val settings: Flow<FloatingButtonSettings>

    suspend fun setEnabled(enabled: Boolean)

    /**
     * Stores [action] for [slot], pins any Shortcut it names and releases the previous Shortcut
     * once no stored place still needs it.
     */
    suspend fun setAction(slot: FloatingButtonActionSlot, action: TapAction)

    /** Clears each action whose Launchable key is in [keys], releasing any Shortcut no place still needs. */
    suspend fun clearActionTargets(keys: Set<String>)

    /** Stores the physical [corner] the Floating button sits in. */
    suspend fun setCorner(corner: FloatingButtonCorner)

    /** Stores the Floating button's vertical offset of [offsetDp] above its default bottom position. */
    suspend fun setVerticalOffset(offsetDp: Int)
}
