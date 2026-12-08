package core.data.testing

import android.content.ComponentName
import core.data.accessibility.ILockScreenSource
import kotlinx.coroutines.flow.MutableStateFlow

/** An [ILockScreenSource] whose service state a test sets and whose lock action it can attach. */
class FakeLockScreenSource(isServiceEnabled: Boolean = false) : ILockScreenSource {
    override val serviceComponent: ComponentName = TEST_LOCK_SCREEN_SERVICE_COMPONENT
    override val isServiceEnabled: MutableStateFlow<Boolean> = MutableStateFlow(isServiceEnabled)

    private var lockScreen: (() -> Boolean)? = null

    override fun attach(lockScreen: () -> Boolean) {
        this.lockScreen = lockScreen
    }

    override fun detach() {
        lockScreen = null
    }

    override fun requestLock() {
        lockScreen?.invoke()
    }

    /** Reports the service as enabled or disabled, as the system setting would after a toggle. */
    fun setServiceEnabled(enabled: Boolean) {
        isServiceEnabled.value = enabled
    }
}
