package core.data.accessibility

import android.content.ComponentName
import android.content.ContentResolver
import android.content.Context
import android.database.ContentObserver
import android.os.Handler
import android.os.Looper
import android.provider.Settings
import android.view.accessibility.AccessibilityManager
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import timber.log.Timber

/** The accessibility secure setting's value while accessibility is off, which is also its default when unset. */
private const val ACCESSIBILITY_SETTING_OFF: Int = 0

/** The accessibility secure setting's value while accessibility is on. */
private const val ACCESSIBILITY_SETTING_ON: Int = 1

/** Separates the flattened ComponentNames the enabled accessibility services setting stores. */
private const val ENABLED_SERVICES_SEPARATOR: Char = ':'

class ILockScreenSourceImpl(context: Context, override val serviceComponent: ComponentName) : ILockScreenSource {
    private val appContext: Context = context.applicationContext
    private val accessibilityManager: AccessibilityManager = appContext.getSystemService(AccessibilityManager::class.java)

    @Volatile
    private var lockScreen: (() -> Boolean)? = null

    override val isTouchExplorationEnabled: Flow<Boolean> = callbackFlow {
        val listener: AccessibilityManager.TouchExplorationStateChangeListener =
            AccessibilityManager.TouchExplorationStateChangeListener { isEnabled -> trySend(isEnabled) }
        accessibilityManager.addTouchExplorationStateChangeListener(listener)
        trySend(accessibilityManager.isTouchExplorationEnabled)
        awaitClose { accessibilityManager.removeTouchExplorationStateChangeListener(listener) }
    }

    override val isServiceEnabled: Flow<Boolean> = callbackFlow {
        val observer: ContentObserver = object : ContentObserver(Handler(Looper.getMainLooper())) {
            override fun onChange(selfChange: Boolean) {
                trySend(readIsServiceEnabled())
            }
        }
        val resolver: ContentResolver = appContext.contentResolver
        resolver.registerContentObserver(Settings.Secure.getUriFor(Settings.Secure.ACCESSIBILITY_ENABLED), false, observer)
        resolver.registerContentObserver(
            Settings.Secure.getUriFor(Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES),
            false,
            observer
        )
        trySend(readIsServiceEnabled())
        awaitClose { resolver.unregisterContentObserver(observer) }
    }.distinctUntilChanged()

    override fun attach(lockScreen: () -> Boolean) {
        this.lockScreen = lockScreen
    }

    override fun detach() {
        lockScreen = null
    }

    override fun requestLock() {
        val lock: (() -> Boolean) = lockScreen ?: run {
            Timber.w("Rail's screen-lock accessibility service is not connected")
            return
        }
        if (!lock()) {
            Timber.w("Could not lock the screen")
        }
    }

    /** Whether the system lists [serviceComponent] among the enabled accessibility services. */
    private fun readIsServiceEnabled(): Boolean {
        val resolver: ContentResolver = appContext.contentResolver
        val accessibilitySetting: Int =
            Settings.Secure.getInt(resolver, Settings.Secure.ACCESSIBILITY_ENABLED, ACCESSIBILITY_SETTING_OFF)
        if (accessibilitySetting != ACCESSIBILITY_SETTING_ON) {
            return false
        }
        val enabledServices: String =
            Settings.Secure.getString(resolver, Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES).orEmpty()
        return enabledServices.split(ENABLED_SERVICES_SEPARATOR)
            .mapNotNull(ComponentName::unflattenFromString)
            .any { enabled -> enabled == serviceComponent }
    }
}
