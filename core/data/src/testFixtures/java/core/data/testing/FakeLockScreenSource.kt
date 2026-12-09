package core.data.testing

import android.content.ComponentName
import core.data.accessibility.ILockScreenSource
import kotlinx.coroutines.flow.MutableStateFlow

/** An [ILockScreenSource] whose service and touch exploration state a test sets and which counts lock requests. */
class FakeLockScreenSource(isServiceEnabled: Boolean = false, isTouchExplorationEnabled: Boolean = false) : ILockScreenSource {
    override val serviceComponent: ComponentName = TEST_LOCK_SCREEN_SERVICE_COMPONENT
    override val isServiceEnabled: MutableStateFlow<Boolean> = MutableStateFlow(isServiceEnabled)
    override val isTouchExplorationEnabled: MutableStateFlow<Boolean> = MutableStateFlow(isTouchExplorationEnabled)

    /** The number of lock requests made of this source. */
    var lockRequestCount: Int = 0
        private set

    private var lockScreen: (() -> Boolean)? = null

    override fun attach(lockScreen: () -> Boolean) {
        this.lockScreen = lockScreen
    }

    override fun detach() {
        lockScreen = null
    }

    override fun requestLock() {
        lockRequestCount++
        lockScreen?.invoke()
    }

    /** Reports the service as enabled or disabled, as the system setting would after a toggle. */
    fun setServiceEnabled(enabled: Boolean) {
        isServiceEnabled.value = enabled
    }

    /** Reports touch exploration as on or off, as a screen reader would after a toggle. */
    fun setTouchExplorationEnabled(enabled: Boolean) {
        isTouchExplorationEnabled.value = enabled
    }
}
