package core.lifecycle

import android.app.PendingIntent
import android.content.Intent
import android.content.res.Configuration
import android.net.Uri
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.core.app.TaskStackBuilder
import androidx.lifecycle.lifecycleScope
import core.data.homerole.IHomeRoleSource
import core.data.prefs.IPreferencesRepository
import core.data.prefs.Settings
import core.data.profiles.IProfileSource
import core.data.runContained
import core.ui.layout.resolveRequestedOrientation
import core.ui.model.data.LAUNCHER_SCHEME
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import org.koin.android.ext.android.inject
import org.koin.core.parameter.parametersOf

/** The saved-state key of the latest stored Rotate Home choice. */
private const val ROTATE_HOME_STATE_KEY: String = "rotateHome"

open class TemplateActivity : ComponentActivity() {
    private val homeRoleSource: IHomeRoleSource by inject()
    private val profileSource: IProfileSource by inject()
    private val preferencesRepository: IPreferencesRepository by inject()
    private var rotateHome: Boolean? = null

    /** Owns the status bar visibility and follows the settings the window depends on. */
    protected val statusBarController: IStatusBarController by inject { parametersOf(window, lifecycleScope) }

    /** The Dim wallpaper state the system bar icon tone follows. */
    protected val dimWallpaperState: IDimWallpaperState by inject()

    override fun onCreate(savedInstanceState: Bundle?) {
        if (savedInstanceState != null && savedInstanceState.containsKey(ROTATE_HOME_STATE_KEY)) {
            rotateHome = savedInstanceState.getBoolean(ROTATE_HOME_STATE_KEY)
        }
        updateRequestedOrientation(smallestScreenWidthDp = resources.configuration.smallestScreenWidthDp)
        super.onCreate(savedInstanceState)
        observeRotateHome()
        statusBarController.start()
        observeDimWallpaper()
    }

    /** Called when the system bar icon tone may need recomputing, as the Dim wallpaper state changes. */
    protected open fun onSystemBarIconToneChange() = Unit

    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        rotateHome?.let { storedRotateHome: Boolean ->
            outState.putBoolean(ROTATE_HOME_STATE_KEY, storedRotateHome)
        }
    }

    override fun onConfigurationChanged(newConfig: Configuration) {
        super.onConfigurationChanged(newConfig)
        updateRequestedOrientation(smallestScreenWidthDp = newConfig.smallestScreenWidthDp)
        statusBarController.applyVisibility()
    }

    override fun onResume() {
        super.onResume()
        lifecycleScope.launch {
            homeRoleSource.refreshHomeRole()
            profileSource.refreshProfiles()
        }
        statusBarController.applyVisibility()
    }

    override fun onWindowFocusChanged(hasFocus: Boolean) {
        super.onWindowFocusChanged(hasFocus)
        if (hasFocus) {
            statusBarController.applyVisibility()
        }
    }

    private fun observeDimWallpaper() {
        lifecycleScope.launch {
            dimWallpaperState.dimWallpaper.collect {
                runContained(message = "Failed to follow the Dim wallpaper state for the system bar icons") {
                    onSystemBarIconToneChange()
                }
            }
        }
    }

    private fun observeRotateHome() {
        lifecycleScope.launch {
            preferencesRepository.settings
                .map { settings: Settings -> settings.rotateHome }
                .distinctUntilChanged()
                .collect { storedRotateHome: Boolean? ->
                    rotateHome = storedRotateHome
                    updateRequestedOrientation()
                }
        }
    }

    private fun updateRequestedOrientation(smallestScreenWidthDp: Int = resources.configuration.smallestScreenWidthDp) {
        requestedOrientation = resolveRequestedOrientation(
            smallestScreenWidthDp = smallestScreenWidthDp,
            rotateHome = rotateHome,
            sdkInt = Build.VERSION.SDK_INT
        )
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)

        // Resend intent updates as pending intents to fix navigation
        val data: Uri? = intent.data
        if (data?.scheme == LAUNCHER_SCHEME) {
            val pending: PendingIntent? = TaskStackBuilder.create(this).run {
                addNextIntentWithParentStack(intent)
                getPendingIntent(
                    0,
                    PendingIntent.FLAG_UPDATE_CURRENT.or(PendingIntent.FLAG_IMMUTABLE)
                )
            }
            pending?.send()
        }
    }
}
