package core.data.testing

import core.data.appearance.AccentColor
import core.data.appearance.AppearanceSettings
import core.data.appearance.DimLevel
import core.data.appearance.FontId
import core.data.appearance.IAppearanceSettingsRepository
import core.data.appearance.IconSize
import core.data.appearance.TextColor
import core.data.appearance.TextSize
import core.data.appearance.ThemeMode
import core.data.appearance.customAccentColorArgb
import io.mockk.coEvery
import io.mockk.every
import io.mockk.mockk
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map

/** A MockK [IAppearanceSettingsRepository] exposing [settings] and storing successful writes in it. */
fun createAppearanceSettingsRepositoryMock(
    settings: AppearanceSettings = AppearanceSettings(),
    settingsFlow: MutableStateFlow<AppearanceSettings> = MutableStateFlow(settings),
    accentColorArgbFlow: Flow<Int> = settingsFlow.map { storedSettings ->
        storedSettings.customAccentColorArgb ?: TEST_MATERIAL_YOU_ACCENT_COLOR_ARGB
    }.distinctUntilChanged()
): IAppearanceSettingsRepository {
    val mockAppearanceSettingsRepository: IAppearanceSettingsRepository = mockk()
    every { mockAppearanceSettingsRepository.appearanceSettings } returns settingsFlow
    every { mockAppearanceSettingsRepository.accentColorArgb } returns accentColorArgbFlow
    every { mockAppearanceSettingsRepository.latestAppearanceSettings } answers { settingsFlow.value }
    coEvery { mockAppearanceSettingsRepository.setThemeMode(any()) } coAnswers {
        val themeMode: ThemeMode = firstArg()
        settingsFlow.value = settingsFlow.value.copy(themeMode = themeMode)
    }
    coEvery { mockAppearanceSettingsRepository.setTextColor(any()) } coAnswers {
        val textColor: TextColor = firstArg()
        settingsFlow.value = settingsFlow.value.copy(textColor = textColor)
    }
    coEvery { mockAppearanceSettingsRepository.setTextSize(any()) } coAnswers {
        val textSize: TextSize = firstArg()
        settingsFlow.value = settingsFlow.value.copy(textSize = textSize)
    }
    coEvery { mockAppearanceSettingsRepository.setIconSize(any()) } coAnswers {
        val iconSize: IconSize = firstArg()
        settingsFlow.value = settingsFlow.value.copy(iconSize = iconSize)
    }
    coEvery { mockAppearanceSettingsRepository.setHideStatusBar(any()) } coAnswers {
        val hideStatusBar: Boolean = firstArg()
        settingsFlow.value = settingsFlow.value.copy(hideStatusBar = hideStatusBar)
    }
    coEvery { mockAppearanceSettingsRepository.setDimLevel(any()) } coAnswers {
        val dimLevel: DimLevel = firstArg()
        settingsFlow.value = settingsFlow.value.copy(dimLevel = dimLevel)
    }
    coEvery { mockAppearanceSettingsRepository.setFont(any()) } coAnswers {
        val fontId: FontId = firstArg()
        settingsFlow.value = settingsFlow.value.copy(fontId = fontId)
    }
    coEvery { mockAppearanceSettingsRepository.setTwoFontMode(any()) } coAnswers {
        val enabled: Boolean = firstArg()
        settingsFlow.value = settingsFlow.value.copy(twoFontMode = enabled)
    }
    coEvery { mockAppearanceSettingsRepository.setDecorativeFont(any()) } coAnswers {
        val fontId: FontId = firstArg()
        settingsFlow.value = settingsFlow.value.copy(decorativeFontId = fontId)
    }
    coEvery { mockAppearanceSettingsRepository.setDecorativeFont(null) } coAnswers {
        settingsFlow.value = settingsFlow.value.copy(decorativeFontId = null)
    }
    coEvery { mockAppearanceSettingsRepository.setAccentColor(any()) } coAnswers {
        val accentColor: AccentColor = firstArg()
        settingsFlow.value = settingsFlow.value.withAccentColor(accentColor)
    }
    coEvery { mockAppearanceSettingsRepository.reset() } coAnswers { settingsFlow.value = AppearanceSettings() }
    return mockAppearanceSettingsRepository
}
