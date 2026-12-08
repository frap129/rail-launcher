package core.lifecycle

import android.accessibilityservice.AccessibilityService
import android.view.accessibility.AccessibilityEvent
import core.data.accessibility.ILockScreenSource
import org.koin.core.component.KoinComponent
import org.koin.core.component.inject

/**
 * Rail's minimal accessibility service: it declares no event types and retrieves no window
 * content. It only locks the screen when [ILockScreenSource] asks.
 */
class LockScreenAccessibilityService :
    AccessibilityService(),
    KoinComponent {
    private val lockScreenSource: ILockScreenSource by inject()

    private val lockScreen: () -> Boolean = {
        performGlobalAction(GLOBAL_ACTION_LOCK_SCREEN)
    }

    override fun onServiceConnected() {
        super.onServiceConnected()
        lockScreenSource.attach(lockScreen = lockScreen)
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent?) = Unit

    override fun onInterrupt() = Unit

    override fun onDestroy() {
        lockScreenSource.detach()
        super.onDestroy()
    }
}
