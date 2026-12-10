package core.data.configuration

import android.content.ComponentCallbacks
import android.content.Context
import android.content.res.Configuration
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow

/**
 * `ActivityInfo.CONFIG_ASSETS_PATHS`, hidden from the SDK: `Configuration.diff` reports it when
 * the system's resources or overlays change, as a wallpaper colour or theme change does.
 */
internal const val CONFIG_ASSETS_PATHS: Int = 0x80000000.toInt()

/** Whether this configuration is in night mode: the system is dark. */
val Configuration.isSystemDark: Boolean
    get() = uiMode and Configuration.UI_MODE_NIGHT_MASK == Configuration.UI_MODE_NIGHT_YES

/**
 * The configurations this Context reports that differ from the previous one by a change in
 * [changeMask]. The callback is registered while the flow is collected and unregistered when the
 * collection stops; a collector resumed unconfined sees each change inside the callback.
 */
internal fun Context.configurationChanges(changeMask: Int): Flow<Configuration> {
    val appContext: Context = applicationContext
    return callbackFlow {
        val lastConfiguration = Configuration(appContext.resources.configuration)
        val callbacks: ComponentCallbacks = object : ComponentCallbacks {
            override fun onConfigurationChanged(newConfiguration: Configuration) {
                val changes: Int = synchronized(lastConfiguration) {
                    lastConfiguration.diff(newConfiguration).also { lastConfiguration.setTo(newConfiguration) }
                }
                if (changes and changeMask != 0) {
                    trySend(Configuration(newConfiguration))
                }
            }

            @Deprecated("Deprecated in Java")
            override fun onLowMemory() = Unit
        }
        appContext.registerComponentCallbacks(callbacks)
        awaitClose { appContext.unregisterComponentCallbacks(callbacks) }
    }
}
