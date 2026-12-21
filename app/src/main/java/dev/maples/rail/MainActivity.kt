package dev.maples.rail

import android.app.WallpaperManager
import android.content.Intent
import android.content.res.Configuration
import android.content.res.Resources
import android.graphics.Color
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.view.KeyEvent
import android.view.KeyboardShortcutGroup
import android.view.Menu
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.lifecycleScope
import core.data.appearance.TextColor
import core.data.configuration.isSystemDark
import core.lifecycle.HomePressState
import core.lifecycle.LauncherIntentHandler
import core.lifecycle.LauncherKeyHandler
import core.lifecycle.LauncherSignals
import core.lifecycle.TemplateActivity
import core.lifecycle.createKeyboardShortcutGroup
import core.lifecycle.isSearchEntry
import core.ui.App
import core.ui.layout.HomeEditState
import core.ui.model.data.Destination
import core.ui.model.data.KeyboardHelpEntry
import core.ui.model.data.LauncherInputState
import core.ui.model.data.OpenedFileRequest
import core.ui.model.data.resolveKeyboardHelpEntryLabel
import core.ui.widgets.AppWidgetResults
import core.util.ConflatedEventChannel
import feature.launcher.launcherDestination
import feature.launcher.onboarding.onboardingDestination
import feature.settings.settingsDestination
import feature.settings.themeEditorDestination
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.koin.android.ext.android.inject

class MainActivity : TemplateActivity() {
    /**
     * Holds Destination objects for all navigable screens in the app.
     * This list is consumed by NavHost to add the defined routes to
     * the NavGraph.
     *
     * @property destinations a list of [core.ui.model.data.Destination]
     */
    private val destinations: List<Destination> = listOf(
        launcherDestination,
        onboardingDestination,
        settingsDestination,
        themeEditorDestination
    )

    /**
     * Delivers launcher signals to the UI so a re-selection shows Home
     * scrolled to the top and the Search entry opens Search.
     *
     * @property launcherSignals the activity-owned [core.lifecycle.LauncherSignals] queue
     */
    private val launcherSignals: LauncherSignals = LauncherSignals()

    private val openedFileRequests: ConflatedEventChannel<OpenedFileRequest> = ConflatedEventChannel()

    private val homePressState: HomePressState = HomePressState()

    private val launcherIntentHandler: LauncherIntentHandler = LauncherIntentHandler(
        onSignal = launcherSignals::signal,
        onOpenFile = openedFileRequests::send,
        homePressState = homePressState
    )

    private val launcherInputState: LauncherInputState by inject()

    private val homeEditState: HomeEditState by inject()

    private val wallpaperManager: WallpaperManager by lazy {
        WallpaperManager.getInstance(applicationContext)
    }

    private var isWallpaperBacked: Boolean = launcherDestination.isWallpaperBacked
    private var isLauncherShown: Boolean = true

    private val launcherKeyHandler: LauncherKeyHandler = LauncherKeyHandler(
        isLauncherShown = { isLauncherShown },
        inputState = launcherInputState,
        homeEditState = homeEditState,
        onBack = { onBackPressedDispatcher.onBackPressed() },
        onSignal = launcherSignals::signal
    )

    // Replaced by App's reported tone before a non-wallpaper destination is shown.
    private var isSurfaceDark: Boolean = true
    private var textColor: TextColor = TextColor.DEFAULT
    private var wallpaperColorHints: Int? by mutableStateOf(null)
    private var hasReceivedWallpaperColors: Boolean = false

    private val wallpaperColorsListener = WallpaperManager.OnColorsChangedListener { colors, which ->
        if ((which and WallpaperManager.FLAG_SYSTEM) != 0) {
            hasReceivedWallpaperColors = true
            wallpaperColorHints = colors?.colorHints
            updateSystemBarIconAppearance()
        }
    }

    private val appWidgetResults: AppWidgetResults by inject()

    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge(
            statusBarStyle = wallpaperFollowingSystemBarStyle(),
            navigationBarStyle = wallpaperFollowingSystemBarStyle()
        )
        updateSystemBarIconAppearance()

        super.onCreate(savedInstanceState)

        launcherIntentHandler.restore(savedInstanceState = savedInstanceState)
        launcherIntentHandler.handle(intent = intent, isNewIntent = false)

        observeWallpaperColors()
        statusBarController.setLauncherShown(isLauncherShown = isLauncherShown)
        setContent {
            App(
                destinations = destinations,
                homeRoute = launcherDestination.route,
                onboardingRoute = onboardingDestination.route,
                launcherSignals = launcherSignals.events,
                openedFileRequests = openedFileRequests.flow,
                onOpenedFileHandled = launcherIntentHandler::onFileOpenHandled,
                wallpaperColorHints = wallpaperColorHints,
                onDestinationChanged = ::onDestinationChanged
            )
        }
    }

    override fun onConfigurationChanged(newConfig: Configuration) {
        super.onConfigurationChanged(newConfig)
        updateSystemBarIconAppearance()
        // The activity callback runs before view-tree config dispatch, where androidx
        // EdgeToEdge re-runs its setup and re-enables the contrast scrim.
        window.decorView.post { window.isNavigationBarContrastEnforced = false }
    }

    override fun onDestroy() {
        wallpaperManager.removeOnColorsChangedListener(wallpaperColorsListener)
        super.onDestroy()
    }

    override fun onPause() {
        super.onPause()
        homePressState.onPause()
    }

    override fun onResume() {
        super.onResume()
        homePressState.onResume()
    }

    override fun onUserLeaveHint() {
        super.onUserLeaveHint()
        homePressState.onUserLeaveHint()
    }

    override fun onStop() {
        super.onStop()
        homePressState.onStop()
    }

    override fun onWindowFocusChanged(hasFocus: Boolean) {
        super.onWindowFocusChanged(hasFocus)
        homePressState.onWindowFocusChanged(hasFocus = hasFocus)
    }

    override fun onNewIntent(intent: Intent) {
        setIntent(intent)
        launcherIntentHandler.handle(intent = intent, isNewIntent = true)
        // Only the Search entry skips TemplateActivity's pending-intent resend.
        if (!intent.isSearchEntry()) {
            super.onNewIntent(intent)
        }
    }

    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        launcherIntentHandler.save(outState = outState)
    }

    override fun onKeyDown(keyCode: Int, event: KeyEvent): Boolean =
        launcherKeyHandler.onKeyDown(keyCode = keyCode, event = event) || super.onKeyDown(keyCode, event)

    override fun dispatchKeyEvent(event: KeyEvent): Boolean {
        // Compose consumes Tab for focus traversal before onKeyDown sees it, so Tab goes to the key handler first.
        val isTabDown: Boolean = event.action == KeyEvent.ACTION_DOWN && event.keyCode == KeyEvent.KEYCODE_TAB
        if (isTabDown && launcherKeyHandler.onKeyDown(keyCode = event.keyCode, event = event)) {
            return true
        }
        return super.dispatchKeyEvent(event)
    }

    override fun onProvideKeyboardShortcuts(data: MutableList<KeyboardShortcutGroup>, menu: Menu?, deviceId: Int) {
        super.onProvideKeyboardShortcuts(data, menu, deviceId)
        data += createKeyboardShortcutGroup(
            label = getString(R.string.app_name),
            resolveLabel = { entry: KeyboardHelpEntry ->
                resolveKeyboardHelpEntryLabel(entry = entry, resources = resources)
            }
        )
    }

    private fun observeWallpaperColors() {
        wallpaperManager.addOnColorsChangedListener(wallpaperColorsListener, Handler(Looper.getMainLooper()))
        // getWallpaperColors can block while the system extracts colors, so keep it off the
        // main thread; SystemBarStyle.auto covers the first frames until the hints arrive.
        lifecycleScope.launch {
            val colorHints: Int? = withContext(Dispatchers.IO) {
                wallpaperManager.getWallpaperColors(WallpaperManager.FLAG_SYSTEM)?.colorHints
            }
            // A listener callback that landed while the read was in flight is fresher.
            if (!hasReceivedWallpaperColors) {
                wallpaperColorHints = colorHints
                updateSystemBarIconAppearance()
            }
        }
    }

    private fun onDestinationChanged(route: String?, isWallpaperBacked: Boolean, isSurfaceDark: Boolean, textColor: TextColor) {
        isLauncherShown = route == launcherDestination.route
        this.isWallpaperBacked = isWallpaperBacked
        this.isSurfaceDark = isSurfaceDark
        this.textColor = textColor
        updateSystemBarIconAppearance()
        statusBarController.setLauncherShown(isLauncherShown = isLauncherShown)
    }

    private fun shouldUseDarkSystemBarIconsForCurrentDestination(resources: Resources): Boolean = shouldUseDarkSystemBarIcons(
        isWallpaperBacked = isWallpaperBacked,
        isSurfaceDark = isSurfaceDark,
        textColor = textColor,
        wallpaperColorHints = wallpaperColorHints,
        isNightMode = resources.configuration.isSystemDark,
        dimWallpaper = dimWallpaperState.dimWallpaper.value
    )

    override fun onSystemBarIconToneChange() {
        updateSystemBarIconAppearance()
    }

    private fun updateSystemBarIconAppearance() {
        statusBarController.setDarkIcons(
            useDarkIcons = shouldUseDarkSystemBarIconsForCurrentDestination(resources)
        )
    }

    private fun wallpaperFollowingSystemBarStyle(): SystemBarStyle =
        SystemBarStyle.auto(Color.TRANSPARENT, Color.TRANSPARENT) { resources ->
            !shouldUseDarkSystemBarIconsForCurrentDestination(resources)
        }

    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        appWidgetResults.onActivityResult(requestCode = requestCode, resultCode = resultCode)
        super.onActivityResult(requestCode, resultCode, data)
    }
}
