package core.lifecycle

import core.data.appearance.AppearanceSettings
import core.data.appearance.IAppearanceSettingsRepository
import core.data.runContained
import core.ui.model.data.LauncherSystemBars
import core.ui.model.data.shouldHideStatusBar
import core.util.launchLogged
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map

private const val STATUS_BAR_REVEAL_MILLIS: Long = 2_000L

class IStatusBarControllerImpl(
    private val windowStatusBar: IWindowStatusBar,
    private val appearanceSettingsRepository: IAppearanceSettingsRepository,
    private val launcherSystemBars: LauncherSystemBars,
    private val coroutineScope: CoroutineScope
) : IStatusBarController {
    private var hideStatusBar: Boolean = false
    private var isLauncherShown: Boolean = false
    private var useDarkIcons: Boolean = false
    private var revealJob: Job? = null

    override fun start() {
        coroutineScope.launchLogged(message = "Failed to follow the Appearance settings for the status bar") {
            appearanceSettingsRepository.appearanceSettings
                .map { settings: AppearanceSettings -> settings.hideStatusBar }
                .distinctUntilChanged()
                .collect { storedHideStatusBar: Boolean ->
                    runContained(message = "Failed to apply the Hide status bar setting") {
                        hideStatusBar = storedHideStatusBar
                        applyVisibility()
                    }
                }
        }
        coroutineScope.launchLogged(message = "Failed to follow Home and the App List for the status bar") {
            launcherSystemBars.isHomeOrAppListShown.collect {
                runContained(message = "Failed to apply the shown launcher surface to the status bar") {
                    applyVisibility()
                }
            }
        }
        coroutineScope.launchLogged(message = "Failed to reveal the status bar") {
            launcherSystemBars.statusBarReveals.collect {
                runContained(message = "Failed to apply a status bar reveal") {
                    revealStatusBar()
                }
            }
        }
    }

    override fun setLauncherShown(isLauncherShown: Boolean) {
        this.isLauncherShown = isLauncherShown
        applyVisibility()
    }

    override fun setDarkIcons(useDarkIcons: Boolean) {
        this.useDarkIcons = useDarkIcons
        windowStatusBar.setDarkIcons(useDarkIcons = useDarkIcons)
    }

    override fun applyVisibility() {
        revealJob?.cancel()
        if (isStatusBarHidden()) {
            windowStatusBar.showTransientBarsOnSwipe()
            windowStatusBar.hideStatusBar()
        } else {
            windowStatusBar.showStatusBar()
        }
    }

    private fun revealStatusBar() {
        if (!isStatusBarHidden()) {
            return
        }
        windowStatusBar.showStatusBar()
        windowStatusBar.setDarkIcons(useDarkIcons = useDarkIcons)
        revealJob?.cancel()
        revealJob = coroutineScope.launchLogged(message = "Failed to hide the revealed status bar") {
            delay(STATUS_BAR_REVEAL_MILLIS)
            if (isStatusBarHidden()) {
                windowStatusBar.hideStatusBar()
            }
        }
    }

    private fun isStatusBarHidden(): Boolean = shouldHideStatusBar(
        hideStatusBar = hideStatusBar,
        isLauncherShown = isLauncherShown,
        isHomeOrAppListShown = launcherSystemBars.isHomeOrAppListShown.value
    )
}
