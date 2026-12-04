package core.lifecycle

import core.data.appearance.AppearanceSettings
import core.data.appearance.DimLevel
import core.data.appearance.IAppearanceSettingsRepository
import core.ui.model.data.LauncherSystemBars
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn

class IDimWallpaperStateImpl(
    appearanceSettingsRepository: IAppearanceSettingsRepository,
    launcherSystemBars: LauncherSystemBars,
    coroutineScope: CoroutineScope
) : IDimWallpaperState {
    override val dimWallpaper: StateFlow<DimWallpaper> = combine(
        appearanceSettingsRepository.appearanceSettings.map { settings: AppearanceSettings -> settings.dimLevel },
        launcherSystemBars.isDimmedSurfaceShown
    ) { dimLevel: DimLevel, isDimmedSurfaceShown: Boolean ->
        DimWallpaper(dimLevel = dimLevel, isDimmedSurfaceShown = isDimmedSurfaceShown)
    }.stateIn(scope = coroutineScope, started = SharingStarted.Eagerly, initialValue = DimWallpaper())
}
