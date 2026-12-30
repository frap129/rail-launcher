package core.data.testing

import core.data.icons.model.DotColor
import core.data.icons.model.IconAppearance
import core.data.icons.model.IconShape
import core.data.icons.model.IconStyle
import core.data.prefs.IPreferencesRepository
import core.data.prefs.LaunchableCustomization
import core.data.prefs.LaunchableCustomizations
import core.data.prefs.LaunchablePackCustomIconRecord
import core.data.prefs.Settings
import core.data.prefs.SettingsWithIconAppearance
import core.data.prefs.homeNotificationsEnabled
import core.data.prefs.settingsWithIconAppearance
import io.mockk.Runs
import io.mockk.coEvery
import io.mockk.every
import io.mockk.just
import io.mockk.mockk
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow

/**
 * The [Settings] a test stores or mocks: Reshape old icons off unless [reshapeOldIcons] opts in,
 * so tests that do not exercise reshaping see icons as they wrote them.
 */
fun createSettings(
    iconPack: String? = null,
    iconShape: IconShape = IconShape.SYSTEM_DEFAULT,
    reshapeOldIcons: Boolean = false,
    iconStyle: IconStyle = IconStyle.ICONS,
    dotColor: DotColor = DotColor.DOMINANT,
    autoFill: Boolean = false
): Settings = Settings(
    iconPack = iconPack,
    iconShape = iconShape,
    reshapeOldIcons = reshapeOldIcons,
    iconStyle = iconStyle,
    dotColor = dotColor,
    autoFill = autoFill
)

/** A MockK [IPreferencesRepository] whose only stub is the plain Icon appearance, for tests that read no other preference. */
fun createPlainIconAppearancePreferencesRepositoryMock(): IPreferencesRepository {
    val mockPreferencesRepository: IPreferencesRepository = mockk()
    every { mockPreferencesRepository.settingsWithIconAppearance } returns MutableStateFlow(
        SettingsWithIconAppearance(settings = createSettings(), iconAppearance = IconAppearance.PLAIN)
    )
    return mockPreferencesRepository
}

/**
 * A MockK [IPreferencesRepository] exposing [customizations], [packCustomIcons], [settingsFlow] and the Home Notifications flow, with successful writes.
 * Its default settings keep Reshape old icons off so tests that do not exercise it see icons as they wrote them.
 */
fun createPreferencesRepositoryMock(
    customizations: List<LaunchableCustomization> = emptyList(),
    packCustomIcons: List<LaunchablePackCustomIconRecord> = emptyList(),
    settings: Settings = createSettings(),
    settingsFlow: Flow<Settings> = MutableStateFlow(settings),
    accentColorArgbFlow: Flow<Int> = MutableStateFlow(value = TEST_MATERIAL_YOU_ACCENT_COLOR_ARGB)
): IPreferencesRepository {
    val mockPreferencesRepository: IPreferencesRepository = mockk()
    every { mockPreferencesRepository.launchableCustomizations } returns MutableStateFlow(
        LaunchableCustomizations(customizations = customizations, packCustomIcons = packCustomIcons)
    )
    every { mockPreferencesRepository.settings } returns settingsFlow
    every { mockPreferencesRepository.settingsWithIconAppearance } returns
        settingsFlow.settingsWithIconAppearance(accentColorArgb = accentColorArgbFlow)
    every { mockPreferencesRepository.homeNotificationsEnabled } returns settingsFlow.homeNotificationsEnabled
    every { mockPreferencesRepository.setItemName(any(), any()) } just Runs
    every { mockPreferencesRepository.setCustomIcon(any(), any()) } just Runs
    every { mockPreferencesRepository.resetCustomIcon(any()) } just Runs
    every { mockPreferencesRepository.resetCustomIcons() } just Runs
    every { mockPreferencesRepository.setHidden(any(), any()) } just Runs
    every { mockPreferencesRepository.setIconPack(any()) } just Runs
    every { mockPreferencesRepository.setIconShape(any()) } just Runs
    every { mockPreferencesRepository.setReshapeOldIcons(any()) } just Runs
    every { mockPreferencesRepository.setIconStyle(any()) } just Runs
    every { mockPreferencesRepository.setDotColor(any()) } just Runs
    every { mockPreferencesRepository.setAutoFill(any()) } just Runs
    every { mockPreferencesRepository.setHidePrivateSpaceWhenLocked(any()) } just Runs
    every { mockPreferencesRepository.setScrubEdges(any()) } just Runs
    every { mockPreferencesRepository.setRailSide(any()) } just Runs
    every { mockPreferencesRepository.setAppListOrder(any()) } just Runs
    every { mockPreferencesRepository.setRankFoldersByUse(any()) } just Runs
    every { mockPreferencesRepository.setShowRecentlyInstalled(any()) } just Runs
    every { mockPreferencesRepository.setRailHaptics(any()) } just Runs
    every { mockPreferencesRepository.setShowRail(any()) } just Runs
    every { mockPreferencesRepository.setSuggestOftenUsedApps(any()) } just Runs
    every { mockPreferencesRepository.setRotateHome(any()) } just Runs
    every { mockPreferencesRepository.setDefaultLauncherPromptEnabled(any()) } just Runs
    every { mockPreferencesRepository.setOnboardingCompleted(any()) } just Runs
    every { mockPreferencesRepository.setOpenSearchOnSwipeUp(any()) } just Runs
    every { mockPreferencesRepository.setExpandNotificationsOnSwipeDown(any()) } just Runs
    every { mockPreferencesRepository.setHomeNotificationsEnabled(any()) } just Runs
    every { mockPreferencesRepository.setShowNotificationsInAppList(any()) } just Runs
    every { mockPreferencesRepository.setDoubleTapToSleep(any()) } just Runs
    every { mockPreferencesRepository.setOpenSearchOnHomePress(any()) } just Runs
    every { mockPreferencesRepository.setSearchSuggestions(any()) } just Runs
    every { mockPreferencesRepository.setSearchAutoLaunch(any()) } just Runs
    every { mockPreferencesRepository.setSearchBottomAnchoredResults(any()) } just Runs
    every { mockPreferencesRepository.setSearchCalculatorRow(any()) } just Runs
    every { mockPreferencesRepository.setSearchWebRow(any()) } just Runs
    every { mockPreferencesRepository.setSearchPlayStoreRow(any()) } just Runs
    every { mockPreferencesRepository.setSearchWebSuggestions(any()) } just Runs
    every { mockPreferencesRepository.setSearchShowHiddenApps(any()) } just Runs
    every { mockPreferencesRepository.setSearchContacts(any()) } just Runs
    every { mockPreferencesRepository.setSearchEngine(any()) } just Runs
    every { mockPreferencesRepository.setCustomSearchEngineTemplate(any()) } just Runs
    coEvery { mockPreferencesRepository.removeLaunchableCustomizations(any()) } just Runs
    return mockPreferencesRepository
}
