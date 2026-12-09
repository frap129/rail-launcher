package core.data.accessibility

import core.data.prefs.Settings
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.map

/**
 * What Double-tap to sleep reads before it locks: whether its setting is on, whether Rail's
 * screen-lock service is enabled and whether a screen reader's touch exploration takes the gesture.
 */
data class DoubleTapToSleepState(val isEnabled: Boolean, val isServiceEnabled: Boolean, val isTouchExplorationEnabled: Boolean) {
    /** Whether a double tap can lock the screen: the setting is on, the service is enabled and touch exploration is off. */
    val isArmed: Boolean get() = isEnabled && isServiceEnabled && !isTouchExplorationEnabled

    /** Whether the setting is on while the service is off, so the setting shows that it needs setup. */
    val isSetupRequired: Boolean get() = isEnabled && !isServiceEnabled

    companion object {
        /** The state before the stored setting and the service are known: off, so nothing locks or asks for setup. */
        val INITIAL: DoubleTapToSleepState = DoubleTapToSleepState(
            isEnabled = false,
            isServiceEnabled = false,
            isTouchExplorationEnabled = false
        )
    }
}

/** Double-tap to sleep's state from the stored [settings] and this source, updating when any of them changes. */
fun ILockScreenSource.doubleTapToSleepState(settings: Flow<Settings>): Flow<DoubleTapToSleepState> = combine(
    settings.map { storedSettings -> storedSettings.doubleTapToSleep },
    isServiceEnabled,
    isTouchExplorationEnabled,
    ::DoubleTapToSleepState
)
