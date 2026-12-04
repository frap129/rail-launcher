package core.ui.model.data

import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.receiveAsFlow

/**
 * The launcher's system bar state, owned by the activity that draws the status bar.
 *
 * The launcher reports whether Home or the App List is shown, so the activity hides the status
 * bar only there and never while Search, a Pop-up or another destination covers it, and whether
 * the App List or Search draws the Wallpaper scrim, so the system bar icons can follow the dim.
 * A hold on the launcher asks for a brief status bar reveal, conflated so a reveal never queues
 * behind an earlier one.
 */
class LauncherSystemBars {
    private val mutableIsHomeOrAppListShown: MutableStateFlow<Boolean> = MutableStateFlow(false)
    private val mutableIsDimmedSurfaceShown: MutableStateFlow<Boolean> = MutableStateFlow(false)
    private val revealChannel: Channel<Unit> = Channel(Channel.CONFLATED)

    /** Whether Home or the App List is shown with no Pop-up covering it. */
    val isHomeOrAppListShown: StateFlow<Boolean> = mutableIsHomeOrAppListShown

    /** Whether the App List or Search is shown with its Wallpaper scrim drawn. */
    val isDimmedSurfaceShown: StateFlow<Boolean> = mutableIsDimmedSurfaceShown

    /** The brief status bar reveals the launcher asks for. */
    val statusBarReveals: Flow<Unit> = revealChannel.receiveAsFlow()

    fun setHomeOrAppListShown(isHomeOrAppListShown: Boolean) {
        mutableIsHomeOrAppListShown.value = isHomeOrAppListShown
    }

    fun setDimmedSurfaceShown(isDimmedSurfaceShown: Boolean) {
        mutableIsDimmedSurfaceShown.value = isDimmedSurfaceShown
    }

    /** Asks the activity to reveal the status bar briefly. */
    fun revealStatusBar() {
        revealChannel.trySend(Unit)
    }
}
