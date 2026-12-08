package core.data.accessibility

import android.content.ComponentName
import kotlinx.coroutines.flow.Flow

/**
 * The framework source behind Double-tap to sleep: it reports whether the user enabled Rail's
 * screen-lock accessibility service and sends that service the lock requests.
 */
interface ILockScreenSource {
    /** The ComponentName of Rail's screen-lock accessibility service, as the system lists it in accessibility settings. */
    val serviceComponent: ComponentName

    /** Whether the user enabled Rail's accessibility service, updating when they toggle it in system settings. */
    val isServiceEnabled: Flow<Boolean>

    /** Connects [lockScreen], which the running accessibility service calls to lock the screen. */
    fun attach(lockScreen: () -> Boolean)

    /** Disconnects the lock action, so later lock requests do nothing. */
    fun detach()

    /** Asks the connected accessibility service to lock the screen. */
    fun requestLock()
}
