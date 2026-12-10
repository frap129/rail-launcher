package core.data.appearance

import android.content.Context
import android.content.pm.ActivityInfo
import android.content.res.Configuration
import core.data.configuration.CONFIG_ASSETS_PATHS
import core.data.configuration.configurationChanges
import core.data.configuration.isSystemDark
import core.data.room.dao.AppearanceSettingsDao
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.stateIn

/** The configuration changes that can change the Material You Accent colour: the night mode or the wallpaper colours. */
private const val ACCENT_CONFIGURATION_CHANGES: Int = ActivityInfo.CONFIG_UI_MODE or CONFIG_ASSETS_PATHS

class IAppearanceSettingsRepositoryImpl(context: Context, private val appearanceSettingsDao: AppearanceSettingsDao, scope: CoroutineScope) :
    IAppearanceSettingsRepository {
    private val appContext: Context = context.applicationContext
    private val storedSettings: StateFlow<AppearanceSettings?> = appearanceSettingsDao.observe()
        .distinctUntilChanged()
        .stateIn(scope = scope, started = SharingStarted.Eagerly, initialValue = null)
    private val configurations: StateFlow<Configuration> = appContext.configurationChanges(changeMask = ACCENT_CONFIGURATION_CHANGES)
        .stateIn(scope = scope, started = SharingStarted.Eagerly, initialValue = Configuration(appContext.resources.configuration))

    override val appearanceSettings: Flow<AppearanceSettings> = storedSettings.filterNotNull()

    override val latestAppearanceSettings: AppearanceSettings?
        get() = storedSettings.value

    override val accentColorArgb: Flow<Int> = combine(
        storedSettings.filterNotNull(),
        configurations
    ) { settings, configuration ->
        val isSystemDark: Boolean = configuration.isSystemDark
        settings.resolveAccentColorArgb(context = appContext, isSystemDark = isSystemDark)
    }
        .distinctUntilChanged()

    override suspend fun setThemeMode(themeMode: ThemeMode) {
        appearanceSettingsDao.update { settings -> settings.copy(themeMode = themeMode) }
    }

    override suspend fun setTextColor(textColor: TextColor) {
        appearanceSettingsDao.update { settings -> settings.copy(textColor = textColor) }
    }

    override suspend fun setTextSize(textSize: TextSize) {
        appearanceSettingsDao.update { settings -> settings.copy(textSize = textSize) }
    }

    override suspend fun setIconSize(iconSize: IconSize) {
        appearanceSettingsDao.update { settings -> settings.copy(iconSize = iconSize) }
    }

    override suspend fun setHideStatusBar(hideStatusBar: Boolean) {
        appearanceSettingsDao.update { settings -> settings.copy(hideStatusBar = hideStatusBar) }
    }

    override suspend fun setDimLevel(dimLevel: DimLevel) {
        appearanceSettingsDao.update { settings -> settings.copy(dimLevel = dimLevel) }
    }

    override suspend fun setFont(fontId: FontId) {
        appearanceSettingsDao.update { settings -> settings.copy(fontId = fontId) }
    }

    override suspend fun setTwoFontMode(enabled: Boolean) {
        appearanceSettingsDao.update { settings -> settings.copy(twoFontMode = enabled) }
    }

    override suspend fun setDecorativeFont(fontId: FontId?) {
        appearanceSettingsDao.update { settings -> settings.copy(decorativeFontId = fontId) }
    }

    override suspend fun setAccentColor(accentColor: AccentColor) {
        appearanceSettingsDao.update { settings -> settings.withAccentColor(accentColor) }
    }

    override suspend fun reset() {
        appearanceSettingsDao.upsert(AppearanceSettings())
    }
}
