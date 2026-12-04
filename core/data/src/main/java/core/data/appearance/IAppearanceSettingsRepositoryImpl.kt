package core.data.appearance

import core.data.room.dao.AppearanceSettingsDao
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.stateIn

class IAppearanceSettingsRepositoryImpl(private val appearanceSettingsDao: AppearanceSettingsDao, scope: CoroutineScope) :
    IAppearanceSettingsRepository {
    private val storedSettings: StateFlow<AppearanceSettings?> = appearanceSettingsDao.observe()
        .distinctUntilChanged()
        .stateIn(scope = scope, started = SharingStarted.Eagerly, initialValue = null)

    override val appearanceSettings: Flow<AppearanceSettings> = storedSettings.filterNotNull()

    override val latestAppearanceSettings: AppearanceSettings?
        get() = storedSettings.value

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
