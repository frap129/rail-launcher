package feature.settings

import android.content.res.Configuration
import android.net.Uri
import app.cash.turbine.TurbineTestContext
import app.cash.turbine.test
import core.data.appearance.AccentColor
import core.data.appearance.AppearanceSettings
import core.data.appearance.DimLevel
import core.data.appearance.FontId
import core.data.appearance.IAppearanceSettingsRepository
import core.data.appearance.IconSize
import core.data.appearance.TextColor
import core.data.appearance.TextSize
import core.data.appearance.ThemeMode
import core.data.apps.model.App
import core.data.backup.BackupFileFormat
import core.data.backup.BackupPreviewResult
import core.data.backup.BackupRejection
import core.data.backup.BackupRestoreState
import core.data.backup.BackupState
import core.data.backup.IBackupRepository
import core.data.files.FileShareRequest
import core.data.folders.Folder
import core.data.fonts.FontImportResult
import core.data.fonts.IImportedFontStore
import core.data.fonts.ImportedFont
import core.data.launchables.ILaunchableRepository
import core.data.launchables.LaunchableReadiness
import core.data.launchables.LaunchableState
import core.data.launchables.model.Launchable
import core.data.prefs.AppListOrder
import core.data.prefs.FloatingButtonActionSlot
import core.data.prefs.FloatingButtonCorner
import core.data.prefs.FloatingButtonSettings
import core.data.prefs.IFloatingButtonSettingsRepository
import core.data.prefs.IPreferencesRepository
import core.data.prefs.RailSide
import core.data.prefs.ScrubEdges
import core.data.prefs.SearchEngine
import core.data.prefs.Settings
import core.data.prefs.TapAction
import core.data.prefs.withAction
import core.data.profiles.PrivateSpaceStatus
import core.data.profiles.ProfileKind
import core.data.search.IStoppedSuggestionRepository
import core.data.shortcuts.AppShortcuts
import core.data.shortcuts.IShortcutSource
import core.data.shortcuts.ShortcutKey
import core.data.shortcuts.ShortcutResolution
import core.data.shortcuts.ShortcutsResult
import core.data.shortcuts.shortcutsOrEmpty
import core.data.testing.FakeLockScreenSource
import core.data.testing.MainDispatcherRule
import core.data.testing.PRIVATE_USER_ID
import core.data.testing.ShortcutPlaceholderNameCase
import core.data.testing.TEST_ACCENT_COLOR
import core.data.testing.TEST_BACKUP_FILE_NAME
import core.data.testing.TEST_BACKUP_PREVIEW
import core.data.testing.TEST_BACKUP_URI
import core.data.testing.TEST_CUSTOM_SEARCH_ENGINE_TEMPLATE
import core.data.testing.TEST_FLOATING_BUTTON_FIXED_CHOICES
import core.data.testing.TEST_IMPORTED_FONT
import core.data.testing.TEST_IMPORTED_FONT_ID
import core.data.testing.TEST_SDK
import core.data.testing.TimberLogRecorder
import core.data.testing.createApp
import core.data.testing.createAppearanceSettingsRepositoryMock
import core.data.testing.createBackupRepositoryMock
import core.data.testing.createContactSearchSourceMock
import core.data.testing.createEnabledFloatingButtonSettings
import core.data.testing.createFloatingButtonSettingsRepositoryMock
import core.data.testing.createFloatingButtonTargetResolver
import core.data.testing.createImportedFontImporterMock
import core.data.testing.createImportedFontStoreMock
import core.data.testing.createLaunchableRepositoryMock
import core.data.testing.createLoadedLaunchableState
import core.data.testing.createLockedPrivateAppState
import core.data.testing.createMarkedShortcutPlaceholderMarkDao
import core.data.testing.createPreferencesRepositoryMock
import core.data.testing.createPrivateApp
import core.data.testing.createPrivateSpaceStatusMock
import core.data.testing.createProfileInfo
import core.data.testing.createRailLaunchable
import core.data.testing.createShortcut
import core.data.testing.createShortcutPickerSourceMock
import core.data.testing.createShortcutPlaceholderKey
import core.data.testing.createShortcutSourceMock
import core.data.testing.createStoppedSuggestionRepositoryMock
import core.data.testing.shortcutPlaceholderNameCases
import core.data.testing.shortcutPlaceholderNameTransition
import core.data.testing.shortcutPlaceholderState
import core.ui.R as CoreUiR
import core.ui.layout.FloatingButtonContentHeight
import core.ui.settings.ChosenFont
import core.ui.settings.FontImportFailure
import core.ui.widgets.TapActionPickerState
import io.mockk.coEvery
import io.mockk.coVerify
import io.mockk.every
import io.mockk.mockk
import io.mockk.verify
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
@Config(manifest = Config.NONE, sdk = [TEST_SDK])
class SettingsViewModelTest {
    @get:Rule
    val mainDispatcherRule: MainDispatcherRule = MainDispatcherRule()
    private val inputPlaceholderShortcutKey: ShortcutKey = createShortcutPlaceholderKey()

    @Test
    fun `offers the Private Space switch when a Private profile exists`() = runTest {
        val inputPrivateProfile = createProfileInfo(userId = PRIVATE_USER_ID, kind = ProfileKind.Private)
        val viewModel: SettingsViewModel = createSettingsViewModel(
            mockPrivateSpaceStatus = createPrivateSpaceStatusMock(
                status = MutableStateFlow(PrivateSpaceStatus(profile = inputPrivateProfile))
            )
        )

        viewModel.uiState.test {
            assertTrue(expectMostRecentItem().isPrivateSpaceAvailable)
        }
    }

    @Test
    fun `leaves the Private Space switch off without a Private profile`() = runTest {
        val viewModel: SettingsViewModel = createSettingsViewModel()

        viewModel.uiState.test {
            assertFalse(expectMostRecentItem().isPrivateSpaceAvailable)
        }
    }

    @Test
    fun `exposes the stored Private Space switch`() = runTest {
        val viewModel: SettingsViewModel = createSettingsViewModel(
            mockPreferencesRepository = createPreferencesRepositoryMock(
                settings = Settings(hidePrivateSpaceWhenLocked = true)
            )
        )

        viewModel.uiState.test {
            assertTrue(expectMostRecentItem().hidePrivateSpaceWhenLocked)
        }
    }

    @Test
    fun `persists the Private Space switch`() {
        runTest {
            val mockPreferencesRepository: IPreferencesRepository = createPreferencesRepositoryMock()
            val viewModel: SettingsViewModel = createSettingsViewModel(mockPreferencesRepository = mockPreferencesRepository)

            viewModel.setHidePrivateSpaceWhenLocked(true)

            verify(exactly = 1) { mockPreferencesRepository.setHidePrivateSpaceWhenLocked(true) }
        }
    }

    @Test
    fun `lists the Hidden apps the Hidden apps screen shows`() = runTest {
        val inputHiddenApp: App = createApp(name = "Maps")
        val viewModel: SettingsViewModel = createSettingsViewModel(
            mockLaunchableRepository = createLaunchableRepositoryMock(
                launchables = listOf(inputHiddenApp),
                hiddenKeys = setOf(inputHiddenApp.key)
            )
        )

        viewModel.hiddenApps.test {
            assertEquals(listOf(inputHiddenApp), expectMostRecentItem())
        }
    }

    @Test
    fun `shows no Hidden apps when nothing is Hidden`() = runTest {
        val viewModel: SettingsViewModel = createSettingsViewModel()

        viewModel.hiddenApps.test {
            assertEquals(emptyList<Launchable>(), expectMostRecentItem())
        }
    }

    @Test
    fun `shows no Hidden apps until the Launchable State loads`() = runTest {
        val viewModel: SettingsViewModel = createSettingsViewModel(
            mockLaunchableRepository = createLaunchableRepositoryMock(readiness = LaunchableReadiness.Loading)
        )

        viewModel.hiddenApps.test {
            assertNull(expectMostRecentItem())
        }
    }

    @Test
    fun `unhides a Hidden app`() {
        runTest {
            val inputHiddenApp: App = createApp(name = "Maps")
            val mockPreferencesRepository: IPreferencesRepository = createPreferencesRepositoryMock()
            val viewModel: SettingsViewModel = createSettingsViewModel(
                mockPreferencesRepository = mockPreferencesRepository,
                mockLaunchableRepository = createLaunchableRepositoryMock(
                    launchables = listOf(inputHiddenApp),
                    hiddenKeys = setOf(inputHiddenApp.key)
                )
            )

            viewModel.unhide(inputHiddenApp)

            verify(exactly = 1) { mockPreferencesRepository.setHidden(inputHiddenApp, false) }
        }
    }

    @Test
    fun `selects no Theme mode before the stored one loads`() = runTest {
        assertLeavesAppearanceSettingUnset(
            inputSettings = AppearanceSettings(themeMode = ThemeMode.LIGHT),
            read = { appearance?.settings?.themeMode }
        )
    }

    @Test
    fun `exposes the stored Theme mode`() = runTest {
        assertAppearanceExposesSetting(
            expected = ThemeMode.LIGHT,
            inputSettings = AppearanceSettings(themeMode = ThemeMode.LIGHT),
            read = { appearance?.settings?.themeMode }
        )
    }

    @Test
    fun `persists the chosen Theme mode`() = runTest {
        assertPersistsAppearanceSetting(
            persist = { setThemeMode(ThemeMode.LIGHT) },
            verifyCall = { setThemeMode(ThemeMode.LIGHT) }
        )
    }

    @Test
    fun `selects no Text colour before the stored one loads`() = runTest {
        assertLeavesAppearanceSettingUnset(
            inputSettings = AppearanceSettings(textColor = TextColor.WHITE),
            read = { appearance?.settings?.textColor }
        )
    }

    @Test
    fun `exposes the stored Text colour`() = runTest {
        assertAppearanceExposesSetting(
            expected = TextColor.WHITE,
            inputSettings = AppearanceSettings(textColor = TextColor.WHITE),
            read = { appearance?.settings?.textColor }
        )
    }

    @Test
    fun `persists the chosen Text colour`() = runTest {
        assertPersistsAppearanceSetting(
            persist = { setTextColor(TextColor.WHITE) },
            verifyCall = { setTextColor(TextColor.WHITE) }
        )
    }

    @Test
    fun `selects no Text size before the stored one loads`() = runTest {
        assertLeavesAppearanceSettingUnset(
            inputSettings = AppearanceSettings(textSize = TextSize(115)),
            read = { appearance?.settings?.textSize }
        )
    }

    @Test
    fun `exposes the stored Text size`() = runTest {
        assertAppearanceExposesSetting(
            expected = TextSize(115),
            inputSettings = AppearanceSettings(textSize = TextSize(115)),
            read = { appearance?.settings?.textSize }
        )
    }

    @Test
    fun `persists the chosen Text size`() = runTest {
        assertPersistsAppearanceSetting(
            persist = { setTextSize(TextSize(115)) },
            verifyCall = { setTextSize(TextSize(115)) }
        )
    }

    @Test
    fun `selects no Icon size before the stored one loads`() = runTest {
        assertLeavesAppearanceSettingUnset(
            inputSettings = AppearanceSettings(iconSize = IconSize.EXTRA_LARGE),
            read = { appearance?.settings?.iconSize }
        )
    }

    @Test
    fun `exposes the stored Icon size`() = runTest {
        assertAppearanceExposesSetting(
            expected = IconSize.EXTRA_LARGE,
            inputSettings = AppearanceSettings(iconSize = IconSize.EXTRA_LARGE),
            read = { appearance?.settings?.iconSize }
        )
    }

    @Test
    fun `persists the chosen Icon size`() = runTest {
        assertPersistsAppearanceSetting(
            persist = { setIconSize(IconSize.SMALL) },
            verifyCall = { setIconSize(IconSize.SMALL) }
        )
    }

    @Test
    fun `selects no Hide status bar setting before the stored one loads`() = runTest {
        assertLeavesAppearanceSettingUnset(
            inputSettings = AppearanceSettings(hideStatusBar = true),
            read = { appearance?.settings?.hideStatusBar }
        )
    }

    @Test
    fun `exposes the stored Hide status bar setting`() = runTest {
        assertAppearanceExposesSetting(
            expected = true,
            inputSettings = AppearanceSettings(hideStatusBar = true),
            read = { appearance?.settings?.hideStatusBar }
        )
    }

    @Test
    fun `persists the Hide status bar setting`() = runTest {
        assertPersistsAppearanceSetting(
            persist = { setHideStatusBar(true) },
            verifyCall = { setHideStatusBar(true) }
        )
    }

    @Test
    fun `selects no Dim level before the stored one loads`() = runTest {
        assertLeavesAppearanceSettingUnset(
            inputSettings = AppearanceSettings(dimLevel = DimLevel(40)),
            read = { appearance?.settings?.dimLevel }
        )
    }

    @Test
    fun `exposes the stored Dim level`() = runTest {
        assertAppearanceExposesSetting(
            expected = DimLevel(40),
            inputSettings = AppearanceSettings(dimLevel = DimLevel(40)),
            read = { appearance?.settings?.dimLevel }
        )
    }

    @Test
    fun `persists the chosen Dim level`() = runTest {
        assertPersistsAppearanceSetting(
            persist = { setDimLevel(DimLevel(40)) },
            verifyCall = { setDimLevel(DimLevel(40)) }
        )
    }

    @Test
    fun `shows no Font until the Imported fonts load`() = runTest {
        assertFontWaitsForImportedFonts(
            settings = AppearanceSettings(fontId = FontId.SPACE_GROTESK),
            readFont = { appearance?.fonts?.font }
        )
    }

    @Test
    fun `exposes the stored Font`() = runTest {
        assertExposesChosenFont(
            settings = AppearanceSettings(fontId = FontId.SPACE_GROTESK),
            expectedFontId = FontId.SPACE_GROTESK,
            readFont = { appearance?.fonts?.font }
        )
    }

    @Test
    fun `persists the chosen Font`() = runTest {
        assertPersistsAppearanceSetting(
            persist = { setFont(FontId.SPACE_GROTESK) },
            verifyCall = { setFont(FontId.SPACE_GROTESK) }
        )
    }

    @Test
    fun `defaults Two-font mode to off`() = runTest {
        val viewModel: SettingsViewModel = createSettingsViewModel()

        viewModel.uiState.test {
            assertEquals(false, expectMostRecentItem().appearance?.settings?.twoFontMode)
        }
    }

    @Test
    fun `exposes the stored Two-font mode`() = runTest {
        assertAppearanceExposesSetting(
            expected = true,
            inputSettings = AppearanceSettings(twoFontMode = true),
            read = { appearance?.settings?.twoFontMode }
        )
    }

    @Test
    fun `persists Two-font mode`() = runTest {
        assertPersistsAppearanceSetting(
            persist = { setTwoFontMode(true) },
            verifyCall = { setTwoFontMode(true) }
        )
    }

    @Test
    fun `shows no Decorative font until the Imported fonts load`() = runTest {
        assertFontWaitsForImportedFonts(
            settings = AppearanceSettings(twoFontMode = true, decorativeFontId = FontId.SPACE_GROTESK),
            readFont = { appearance?.fonts?.decorativeFont }
        )
    }

    @Test
    fun `exposes the stored Decorative font`() = runTest {
        assertExposesChosenFont(
            settings = AppearanceSettings(twoFontMode = true, decorativeFontId = FontId.FRAUNCES),
            expectedFontId = FontId.FRAUNCES,
            readFont = { appearance?.fonts?.decorativeFont }
        )
    }

    @Test
    fun `persists the chosen Decorative font`() = runTest {
        assertPersistsAppearanceSetting(
            persist = { setDecorativeFont(FontId.FRAUNCES) },
            verifyCall = { setDecorativeFont(FontId.FRAUNCES) }
        )
    }

    @Test
    fun `shows the main Font as the Decorative font while it is unset`() = runTest {
        assertExposesChosenFont(
            settings = AppearanceSettings(fontId = FontId.FRAUNCES, twoFontMode = true, decorativeFontId = null),
            expectedFontId = FontId.FRAUNCES,
            readFont = { appearance?.fonts?.decorativeFont }
        )
    }

    @Test
    fun `shows the system font when the chosen Decorative Imported font is not stored`() = runTest {
        assertUnavailableImportedFontFallsBackToSystem(
            settings = AppearanceSettings(twoFontMode = true, decorativeFontId = TEST_IMPORTED_FONT_ID),
            readFont = { appearance?.fonts?.decorativeFont }
        )
    }

    @Test
    fun `lists the Imported fonts the store holds`() = runTest {
        val viewModel: SettingsViewModel = createSettingsViewModel(
            mockImportedFontStore = createImportedFontStoreMock(storedFonts = MutableStateFlow(listOf(TEST_IMPORTED_FONT)))
        )

        viewModel.uiState.test {
            assertEquals(listOf(TEST_IMPORTED_FONT), expectMostRecentItem().appearance?.fonts?.importedFonts)
        }
    }

    @Test
    fun `adds an imported font to the Font choices`() = runTest {
        val storedFonts: MutableStateFlow<List<ImportedFont>?> = MutableStateFlow(emptyList())
        val viewModel: SettingsViewModel = createSettingsViewModel(
            mockImportedFontStore = createImportedFontStoreMock(storedFonts = storedFonts),
            mockImportedFontImporter = createImportedFontImporterMock(importFont = {
                storedFonts.value = listOf(TEST_IMPORTED_FONT)
                FontImportResult.Success(importedFont = TEST_IMPORTED_FONT)
            })
        )

        viewModel.importFont(uri = TEST_FONT_URI)

        viewModel.uiState.test {
            val actualState: SettingsUiState = expectMostRecentItem()
            assertEquals(listOf(TEST_IMPORTED_FONT), actualState.appearance?.fonts?.importedFonts)
            assertNull(actualState.appearance?.fontImportFailure)
        }
    }

    @Test
    fun `reports a failed font import`() = runTest {
        val viewModel: SettingsViewModel = createSettingsViewModel(
            mockImportedFontImporter = createImportedFontImporterMock(importFont = { FontImportResult.NotAFont })
        )

        viewModel.importFont(uri = TEST_FONT_URI)

        viewModel.uiState.test {
            assertEquals(FontImportFailure.NOT_A_FONT, expectMostRecentItem().appearance?.fontImportFailure)
        }
    }

    @Test
    fun `reports a too-large font import`() = runTest {
        val viewModel: SettingsViewModel = createSettingsViewModel(
            mockImportedFontImporter = createImportedFontImporterMock(importFont = { FontImportResult.TooLarge })
        )

        viewModel.importFont(uri = TEST_FONT_URI)

        viewModel.uiState.test {
            assertEquals(FontImportFailure.TOO_LARGE, expectMostRecentItem().appearance?.fontImportFailure)
        }
    }

    @Test
    fun `clears the font import failure when a font imports`() = runTest {
        var isFirstImport: Boolean = true
        val viewModel: SettingsViewModel = createSettingsViewModel(
            mockImportedFontImporter = createImportedFontImporterMock(importFont = {
                if (isFirstImport) {
                    isFirstImport = false
                    FontImportResult.NotAFont
                } else {
                    FontImportResult.Success(importedFont = TEST_IMPORTED_FONT)
                }
            })
        )

        viewModel.importFont(uri = TEST_FONT_URI)
        viewModel.uiState.test {
            assertEquals(FontImportFailure.NOT_A_FONT, expectMostRecentItem().appearance?.fontImportFailure)
        }
        viewModel.importFont(uri = TEST_FONT_URI)

        viewModel.uiState.test {
            assertNull(expectMostRecentItem().appearance?.fontImportFailure)
        }
    }

    @Test
    fun `shows the system font when the chosen Imported font is not stored`() = runTest {
        assertUnavailableImportedFontFallsBackToSystem(
            settings = AppearanceSettings(fontId = TEST_IMPORTED_FONT_ID),
            readFont = { appearance?.fonts?.font }
        )
    }

    @Test
    fun `shows the stored Imported font while it is available`() = runTest {
        val viewModel: SettingsViewModel = createSettingsViewModel(
            mockAppearanceSettingsRepository = createAppearanceSettingsRepositoryMock(
                settings = AppearanceSettings(fontId = TEST_IMPORTED_FONT_ID)
            ),
            mockImportedFontStore = createImportedFontStoreMock(storedFonts = MutableStateFlow(listOf(TEST_IMPORTED_FONT)))
        )

        viewModel.uiState.test {
            assertEquals(ChosenFont(fontId = TEST_IMPORTED_FONT_ID, isUnavailable = false), expectMostRecentItem().appearance?.fonts?.font)
        }
    }

    @Test
    fun `removes an Imported font and its file`() = runTest {
        val mockImportedFontStore: IImportedFontStore = createImportedFontStoreMock(
            storedFonts = MutableStateFlow(listOf(TEST_IMPORTED_FONT))
        )
        val viewModel: SettingsViewModel = createSettingsViewModel(mockImportedFontStore = mockImportedFontStore)

        viewModel.removeImportedFont(importedFont = TEST_IMPORTED_FONT)

        coVerify(exactly = 1) { mockImportedFontStore.deleteFont(fontId = TEST_IMPORTED_FONT_ID) }
    }

    @Test
    fun `returns the Font to the system font when the chosen Imported font is removed`() = runTest {
        assertRemovingChosenImportedFontResetsSlot(
            settings = AppearanceSettings(fontId = TEST_IMPORTED_FONT_ID),
            readFont = { appearance?.fonts?.font },
            expectedFontIdAfterReset = FontId.SYSTEM,
            verifyReset = { repository ->
                coVerify(exactly = 1) { repository.setFont(fontId = FontId.SYSTEM) }
                coVerify(exactly = 0) { repository.setDecorativeFont(any()) }
                coVerify(exactly = 0) { repository.setDecorativeFont(null) }
            }
        )
    }

    @Test
    fun `keeps the chosen Font when another Imported font is removed`() = runTest {
        assertRemovingOtherImportedFontKeepsSlot(
            settings = AppearanceSettings(fontId = FontId.SPACE_GROTESK),
            expectedFontId = FontId.SPACE_GROTESK,
            readFont = { appearance?.fonts?.font },
            verifyKept = { repository -> coVerify(exactly = 0) { repository.setFont(any()) } }
        )
    }

    @Test
    fun `clears the Decorative font when its chosen Imported font is removed`() = runTest {
        assertRemovingChosenImportedFontResetsSlot(
            settings = AppearanceSettings(
                fontId = FontId.SPACE_GROTESK,
                twoFontMode = true,
                decorativeFontId = TEST_IMPORTED_FONT_ID
            ),
            readFont = { appearance?.fonts?.decorativeFont },
            expectedFontIdAfterReset = FontId.SPACE_GROTESK,
            verifyReset = { repository ->
                coVerify(exactly = 1) { repository.setDecorativeFont(fontId = null) }
                coVerify(exactly = 0) { repository.setFont(any()) }
            }
        )
    }

    @Test
    fun `keeps the chosen Decorative font when another Imported font is removed`() = runTest {
        assertRemovingOtherImportedFontKeepsSlot(
            settings = AppearanceSettings(fontId = FontId.SPACE_GROTESK, twoFontMode = true, decorativeFontId = FontId.FRAUNCES),
            expectedFontId = FontId.FRAUNCES,
            readFont = { appearance?.fonts?.decorativeFont },
            verifyKept = { repository ->
                coVerify(exactly = 0) { repository.setDecorativeFont(any()) }
                coVerify(exactly = 0) { repository.setDecorativeFont(null) }
            }
        )
    }

    @Test
    fun `keeps the Imported fonts when resetting the Appearance settings`() = runTest {
        val mockAppearanceSettingsRepository: IAppearanceSettingsRepository = createAppearanceSettingsRepositoryMock(
            settings = AppearanceSettings(
                fontId = TEST_IMPORTED_FONT_ID,
                twoFontMode = true,
                decorativeFontId = TEST_IMPORTED_FONT_ID
            )
        )
        val mockImportedFontStore: IImportedFontStore = createImportedFontStoreMock(
            storedFonts = MutableStateFlow(listOf(TEST_IMPORTED_FONT))
        )
        val viewModel: SettingsViewModel = createSettingsViewModel(
            mockAppearanceSettingsRepository = mockAppearanceSettingsRepository,
            mockImportedFontStore = mockImportedFontStore
        )

        viewModel.uiState.test {
            assertEquals(ChosenFont(fontId = TEST_IMPORTED_FONT_ID, isUnavailable = false), expectMostRecentItem().appearance?.fonts?.font)
            viewModel.resetAppearance()

            val actualState: SettingsUiState = expectMostRecentItem()
            assertEquals(ChosenFont(fontId = FontId.SYSTEM, isUnavailable = false), actualState.appearance?.fonts?.font)
            assertEquals(false, actualState.appearance?.settings?.twoFontMode)
            assertNull(actualState.appearance?.settings?.decorativeFontId)
            assertEquals(ChosenFont(fontId = FontId.SYSTEM, isUnavailable = false), actualState.appearance?.fonts?.decorativeFont)
            assertEquals(listOf(TEST_IMPORTED_FONT), actualState.appearance?.fonts?.importedFonts)
            coVerify(exactly = 0) { mockImportedFontStore.deleteFont(any()) }
        }
    }

    @Test
    fun `exposes the stored Accent colour`() = runTest {
        assertAppearanceExposesSetting(
            expected = TEST_ACCENT_COLOR,
            inputSettings = AppearanceSettings().withAccentColor(TEST_ACCENT_COLOR),
            read = { appearance?.settings?.accentColor }
        )
    }

    @Test
    fun `persists the chosen Accent colour`() = runTest {
        assertPersistsAppearanceSetting(
            persist = { setAccentColor(TEST_ACCENT_COLOR) },
            verifyCall = { setAccentColor(TEST_ACCENT_COLOR) }
        )
    }

    @Test
    fun `restores Material You by choosing it`() = runTest {
        val mockAppearanceSettingsRepository: IAppearanceSettingsRepository = createAppearanceSettingsRepositoryMock(
            settings = AppearanceSettings().withAccentColor(TEST_ACCENT_COLOR)
        )
        val viewModel: SettingsViewModel = createSettingsViewModel(
            mockAppearanceSettingsRepository = mockAppearanceSettingsRepository
        )

        viewModel.setAccentColor(AccentColor.MaterialYou)

        coVerify(exactly = 1) { mockAppearanceSettingsRepository.setAccentColor(AccentColor.MaterialYou) }
    }

    @Test
    fun `resets every Appearance setting`() = runTest {
        val mockAppearanceSettingsRepository: IAppearanceSettingsRepository = createAppearanceSettingsRepositoryMock(
            settings = AppearanceSettings(themeMode = ThemeMode.LIGHT, hideStatusBar = true, dimLevel = DimLevel(40))
        )
        val viewModel: SettingsViewModel = createSettingsViewModel(
            mockAppearanceSettingsRepository = mockAppearanceSettingsRepository
        )

        viewModel.uiState.test {
            val storedState: SettingsUiState = expectMostRecentItem()
            assertEquals(ThemeMode.LIGHT, storedState.appearance?.settings?.themeMode)
            assertEquals(true, storedState.appearance?.settings?.hideStatusBar)
            assertEquals(40, storedState.appearance?.settings?.dimLevel?.percent)

            viewModel.resetAppearance()

            val actualState: SettingsUiState = awaitItem()
            assertEquals(ThemeMode.DARK, actualState.appearance?.settings?.themeMode)
            assertEquals(false, actualState.appearance?.settings?.hideStatusBar)
            assertEquals(0, actualState.appearance?.settings?.dimLevel?.percent)
        }

        coVerify(exactly = 1) { mockAppearanceSettingsRepository.reset() }
    }

    @Test
    fun `exposes the stored Scrub edges`() = runTest {
        assertExposesSetting(
            expected = ScrubEdges.START,
            inputSettings = Settings(scrubEdges = ScrubEdges.START),
            read = { scrubEdges }
        )
    }

    @Test
    fun `persists the Scrub edges`() = runTest {
        assertPersists(
            persist = { setScrubEdges(ScrubEdges.END) },
            verifyCall = { setScrubEdges(ScrubEdges.END) }
        )
    }

    @Test
    fun `exposes the stored Rail side`() = runTest {
        assertExposesSetting(
            expected = RailSide.START,
            inputSettings = Settings(railSide = RailSide.START),
            read = { railSide }
        )
    }

    @Test
    fun `persists the Rail side`() = runTest {
        assertPersists(
            persist = { setRailSide(RailSide.START) },
            verifyCall = { setRailSide(RailSide.START) }
        )
    }

    @Test
    fun `defaults the App List order to Recently used`() = runTest {
        val viewModel: SettingsViewModel = createSettingsViewModel()

        val actualState: SettingsUiState = viewModel.uiState.value

        assertEquals(AppListOrder.RECENTLY_USED, actualState.appListOrder)
    }

    @Test
    fun `exposes the stored App List order`() = runTest {
        assertExposesSetting(
            expected = AppListOrder.ALPHABETICAL,
            inputSettings = Settings(appListOrder = AppListOrder.ALPHABETICAL),
            read = { appListOrder }
        )
    }

    @Test
    fun `persists the App List order`() = runTest {
        assertPersists(
            persist = { setAppListOrder(AppListOrder.MOST_USED) },
            verifyCall = { setAppListOrder(AppListOrder.MOST_USED) }
        )
    }

    @Test
    fun `defaults Rank Folders by use to on`() = runTest {
        val viewModel: SettingsViewModel = createSettingsViewModel()

        assertTrue(viewModel.uiState.value.rankFoldersByUse)
    }

    @Test
    fun `exposes the stored Rank Folders by use`() = runTest {
        assertExposesSetting(
            expected = false,
            inputSettings = Settings(rankFoldersByUse = false),
            read = { rankFoldersByUse }
        )
    }

    @Test
    fun `persists Rank Folders by use`() = runTest {
        assertPersists(
            persist = { setRankFoldersByUse(false) },
            verifyCall = { setRankFoldersByUse(false) }
        )
    }

    @Test
    fun `defaults Show Recently installed to off`() = runTest {
        val viewModel: SettingsViewModel = createSettingsViewModel()

        assertFalse(viewModel.uiState.value.showRecentlyInstalled)
    }

    @Test
    fun `exposes the stored Show Recently installed switch`() = runTest {
        assertExposesSetting(
            expected = true,
            inputSettings = Settings(showRecentlyInstalled = true),
            read = { showRecentlyInstalled }
        )
    }

    @Test
    fun `persists Show Recently installed`() = runTest {
        assertPersists(
            persist = { setShowRecentlyInstalled(true) },
            verifyCall = { setShowRecentlyInstalled(true) }
        )
    }

    @Test
    fun `defaults Rail haptics to on`() = runTest {
        val viewModel: SettingsViewModel = createSettingsViewModel()

        assertTrue(viewModel.uiState.value.railHaptics)
    }

    @Test
    fun `exposes the stored Rail haptics switch`() = runTest {
        assertExposesSetting(
            expected = false,
            inputSettings = Settings(railHaptics = false),
            read = { railHaptics }
        )
    }

    @Test
    fun `persists Rail haptics`() = runTest {
        assertPersists(
            persist = { setRailHaptics(false) },
            verifyCall = { setRailHaptics(false) }
        )
    }

    @Test
    fun `defaults Show Rail to on`() = runTest {
        val viewModel: SettingsViewModel = createSettingsViewModel()

        assertTrue(viewModel.uiState.value.showRail)
    }

    @Test
    fun `exposes the stored Show Rail switch`() = runTest {
        assertExposesSetting(
            expected = false,
            inputSettings = Settings(showRail = false),
            read = { showRail }
        )
    }

    @Test
    fun `persists Show Rail`() = runTest {
        assertPersists(
            persist = { setShowRail(false) },
            verifyCall = { setShowRail(false) }
        )
    }

    @Test
    fun `defaults Double-tap to sleep to off`() = runTest {
        val viewModel: SettingsViewModel = createSettingsViewModel()

        assertFalse(viewModel.uiState.value.doubleTapToSleep.isEnabled)
    }

    @Test
    fun `shows no setup needed while Double-tap to sleep is off and the service is disabled`() = runTest {
        val viewModel: SettingsViewModel = createSettingsViewModel(
            mockPreferencesRepository = createPreferencesRepositoryMock(settings = Settings(doubleTapToSleep = false)),
            mockLockScreenSource = FakeLockScreenSource(isServiceEnabled = false)
        )

        viewModel.uiState.test {
            val actualState: SettingsUiState = expectMostRecentItem()
            assertFalse(actualState.doubleTapToSleep.isEnabled)
            assertFalse(actualState.doubleTapToSleep.isServiceEnabled)
            assertFalse(actualState.doubleTapToSleep.isSetupRequired)
        }
    }

    @Test
    fun `shows no setup needed while Double-tap to sleep is off and the service is enabled`() = runTest {
        val viewModel: SettingsViewModel = createSettingsViewModel(
            mockPreferencesRepository = createPreferencesRepositoryMock(settings = Settings(doubleTapToSleep = false)),
            mockLockScreenSource = FakeLockScreenSource(isServiceEnabled = true)
        )

        viewModel.uiState.test {
            val actualState: SettingsUiState = expectMostRecentItem()
            assertFalse(actualState.doubleTapToSleep.isEnabled)
            assertTrue(actualState.doubleTapToSleep.isServiceEnabled)
            assertFalse(actualState.doubleTapToSleep.isSetupRequired)
        }
    }

    @Test
    fun `needs setup while Double-tap to sleep is on and the service is disabled`() = runTest {
        val viewModel: SettingsViewModel = createSettingsViewModel(
            mockPreferencesRepository = createPreferencesRepositoryMock(settings = Settings(doubleTapToSleep = true)),
            mockLockScreenSource = FakeLockScreenSource(isServiceEnabled = false)
        )

        viewModel.uiState.test {
            val actualState: SettingsUiState = expectMostRecentItem()
            assertTrue(actualState.doubleTapToSleep.isEnabled)
            assertFalse(actualState.doubleTapToSleep.isServiceEnabled)
            assertTrue(actualState.doubleTapToSleep.isSetupRequired)
        }
    }

    @Test
    fun `shows no setup needed while Double-tap to sleep is on and the service is enabled`() = runTest {
        val viewModel: SettingsViewModel = createSettingsViewModel(
            mockPreferencesRepository = createPreferencesRepositoryMock(settings = Settings(doubleTapToSleep = true)),
            mockLockScreenSource = FakeLockScreenSource(isServiceEnabled = true)
        )

        viewModel.uiState.test {
            val actualState: SettingsUiState = expectMostRecentItem()
            assertTrue(actualState.doubleTapToSleep.isEnabled)
            assertTrue(actualState.doubleTapToSleep.isServiceEnabled)
            assertFalse(actualState.doubleTapToSleep.isSetupRequired)
        }
    }

    @Test
    fun `follows the service being toggled while Double-tap to sleep is on`() = runTest {
        val mockLockScreenSource: FakeLockScreenSource = FakeLockScreenSource(isServiceEnabled = false)
        val viewModel: SettingsViewModel = createSettingsViewModel(
            mockPreferencesRepository = createPreferencesRepositoryMock(settings = Settings(doubleTapToSleep = true)),
            mockLockScreenSource = mockLockScreenSource
        )

        viewModel.uiState.test {
            assertTrue(expectMostRecentItem().doubleTapToSleep.isSetupRequired)
            mockLockScreenSource.setServiceEnabled(true)
            runCurrent()
            assertFalse(expectMostRecentItem().doubleTapToSleep.isSetupRequired)
        }
    }

    @Test
    fun `persists Double-tap to sleep`() = runTest {
        assertPersists(
            persist = { setDoubleTapToSleep(true) },
            verifyCall = { setDoubleTapToSleep(true) }
        )
    }

    @Test
    fun `defaults Suggest often-used Apps to on`() = runTest {
        val viewModel: SettingsViewModel = createSettingsViewModel()

        assertTrue(viewModel.uiState.value.suggestOftenUsedApps)
    }

    @Test
    fun `exposes the stored Suggest often-used Apps switch`() = runTest {
        assertExposesSetting(
            expected = false,
            inputSettings = Settings(suggestOftenUsedApps = false),
            read = { suggestOftenUsedApps }
        )
    }

    @Test
    fun `persists Suggest often-used Apps`() = runTest {
        assertPersists(
            persist = { setSuggestOftenUsedApps(false) },
            verifyCall = { setSuggestOftenUsedApps(false) }
        )
    }

    @Test
    fun `leaves Rotate Home unset by default`() = runTest {
        val viewModel: SettingsViewModel = createSettingsViewModel()
        assertNull(viewModel.uiState.value.rotateHome)
    }

    @Test
    fun `exposes the stored Rotate Home choice`() = runTest {
        assertExposesSetting(
            expected = true,
            inputSettings = Settings(rotateHome = true),
            read = { rotateHome }
        )
    }

    @Test
    fun `persists Rotate Home`() = runTest {
        assertPersists(
            persist = { setRotateHome(false) },
            verifyCall = { setRotateHome(false) }
        )
    }

    @Test
    fun `leaves the default launcher prompt enabled by default`() = runTest {
        val viewModel: SettingsViewModel = createSettingsViewModel()
        assertTrue(viewModel.uiState.value.defaultLauncherPromptEnabled)
    }

    @Test
    fun `exposes the stored default launcher prompt choice`() = runTest {
        assertExposesSetting(
            expected = false,
            inputSettings = Settings(defaultLauncherPromptEnabled = false),
            read = { defaultLauncherPromptEnabled }
        )
    }

    @Test
    fun `persists the default launcher prompt choice`() = runTest {
        assertPersists(
            persist = { setDefaultLauncherPromptEnabled(false) },
            verifyCall = { setDefaultLauncherPromptEnabled(false) }
        )
    }

    @Test
    fun `exposes the stored Swipe down entry`() = runTest {
        val viewModel: SettingsViewModel = createSettingsViewModel(
            mockPreferencesRepository = createPreferencesRepositoryMock(
                settings = Settings(expandNotificationsOnSwipeDown = false)
            )
        )

        viewModel.uiState.test {
            assertFalse(expectMostRecentItem().expandNotificationsOnSwipeDown)
        }
    }

    @Test
    fun `persists the Swipe down entry`() = runTest {
        val mockPreferencesRepository: IPreferencesRepository = createPreferencesRepositoryMock()
        val viewModel: SettingsViewModel = createSettingsViewModel(mockPreferencesRepository = mockPreferencesRepository)

        viewModel.setExpandNotificationsOnSwipeDown(false)

        verify(exactly = 1) { mockPreferencesRepository.setExpandNotificationsOnSwipeDown(false) }
    }

    @Test
    fun `exposes the stored Search swipe-up entry`() = runTest {
        val viewModel: SettingsViewModel = createSettingsViewModel(
            mockPreferencesRepository = createPreferencesRepositoryMock(
                settings = Settings(openSearchOnSwipeUp = false)
            )
        )

        viewModel.uiState.test {
            assertFalse(expectMostRecentItem().openSearchOnSwipeUp)
        }
    }

    @Test
    fun `exposes the stored Search suggestions switch`() = runTest {
        val viewModel: SettingsViewModel = createSettingsViewModel(
            mockPreferencesRepository = createPreferencesRepositoryMock(
                settings = Settings(searchSuggestions = false)
            )
        )

        viewModel.uiState.test {
            assertFalse(expectMostRecentItem().searchSuggestions)
        }
    }

    @Test
    fun `exposes the stored Live web suggestions switch`() = runTest {
        val viewModel: SettingsViewModel = createSettingsViewModel(
            mockPreferencesRepository = createPreferencesRepositoryMock(
                settings = Settings(searchWebSuggestions = true)
            )
        )

        viewModel.uiState.test {
            assertTrue(expectMostRecentItem().searchWebSuggestions)
        }
    }

    @Test
    fun `exposes the stored Search Home-press entry`() = runTest {
        val viewModel: SettingsViewModel = createSettingsViewModel(
            mockPreferencesRepository = createPreferencesRepositoryMock(
                settings = Settings(openSearchOnHomePress = true)
            )
        )

        viewModel.uiState.test {
            assertTrue(expectMostRecentItem().openSearchOnHomePress)
        }
    }

    @Test
    fun `persists the Search Home-press entry`() {
        runTest {
            val mockPreferencesRepository: IPreferencesRepository = createPreferencesRepositoryMock()
            val viewModel: SettingsViewModel = createSettingsViewModel(mockPreferencesRepository = mockPreferencesRepository)

            viewModel.setOpenSearchOnHomePress(true)

            verify(exactly = 1) { mockPreferencesRepository.setOpenSearchOnHomePress(true) }
        }
    }

    @Test
    fun `exposes the stored Auto-launch and Bottom-anchored results`() = runTest {
        val viewModel: SettingsViewModel = createSettingsViewModel(
            mockPreferencesRepository = createPreferencesRepositoryMock(
                settings = Settings(searchAutoLaunch = true, searchBottomAnchoredResults = true)
            )
        )

        viewModel.uiState.test {
            val actualState: SettingsUiState = expectMostRecentItem()
            assertTrue(actualState.searchAutoLaunch)
            assertTrue(actualState.searchBottomAnchoredResults)
        }
    }

    @Test
    fun `persists Auto-launch and Bottom-anchored results`() {
        runTest {
            val mockPreferencesRepository: IPreferencesRepository = createPreferencesRepositoryMock()
            val viewModel: SettingsViewModel = createSettingsViewModel(mockPreferencesRepository = mockPreferencesRepository)

            viewModel.setSearchAutoLaunch(true)
            viewModel.setSearchBottomAnchoredResults(true)

            verify(exactly = 1) { mockPreferencesRepository.setSearchAutoLaunch(true) }
            verify(exactly = 1) { mockPreferencesRepository.setSearchBottomAnchoredResults(true) }
        }
    }

    @Test
    fun `exposes the stored Show hidden apps switch`() = runTest {
        assertExposesSetting(
            expected = false,
            inputSettings = Settings(searchShowHiddenApps = false),
            read = { searchShowHiddenApps }
        )
    }

    @Test
    fun `persists the Show hidden apps switch`() = runTest {
        assertPersists(
            persist = { setSearchShowHiddenApps(false) },
            verifyCall = { setSearchShowHiddenApps(false) }
        )
    }

    @Test
    fun `exposes no Search engine by default`() = runTest {
        val viewModel: SettingsViewModel = createSettingsViewModel()

        viewModel.uiState.test {
            assertEquals(SearchEngine.None, expectMostRecentItem().searchEngine)
        }
    }

    @Test
    fun `starts with the Search defaults before the stored settings load`() = runTest {
        val inputDefaults: Settings = Settings()
        val viewModel: SettingsViewModel = createSettingsViewModel()

        val actualState: SettingsUiState = viewModel.uiState.value

        assertEquals(inputDefaults.openSearchOnSwipeUp, actualState.openSearchOnSwipeUp)
        assertEquals(inputDefaults.openSearchOnHomePress, actualState.openSearchOnHomePress)
        assertEquals(inputDefaults.searchSuggestions, actualState.searchSuggestions)
        assertEquals(inputDefaults.searchAutoLaunch, actualState.searchAutoLaunch)
        assertEquals(inputDefaults.searchBottomAnchoredResults, actualState.searchBottomAnchoredResults)
        assertEquals(inputDefaults.searchCalculatorRow, actualState.searchCalculatorRow)
        assertEquals(inputDefaults.searchWebRow, actualState.searchWebRow)
        assertEquals(inputDefaults.searchPlayStoreRow, actualState.searchPlayStoreRow)
        assertEquals(inputDefaults.searchWebSuggestions, actualState.searchWebSuggestions)
        assertEquals(inputDefaults.searchShowHiddenApps, actualState.searchShowHiddenApps)
        assertEquals(inputDefaults.searchContacts, actualState.searchContacts)
        assertEquals(inputDefaults.searchEngine, actualState.searchEngine)
        assertEquals(inputDefaults.searchEngineTemplate, actualState.searchEngineTemplate)
    }

    @Test
    fun `exposes the stored Search rows and engine`() = runTest {
        val inputSettings: Settings = Settings(
            searchCalculatorRow = false,
            searchWebRow = false,
            searchPlayStoreRow = false,
            searchEngine = SearchEngine.Kagi,
            searchEngineTemplate = TEST_CUSTOM_SEARCH_ENGINE_TEMPLATE
        )
        val viewModel: SettingsViewModel = createSettingsViewModel(
            mockPreferencesRepository = createPreferencesRepositoryMock(settings = inputSettings)
        )

        viewModel.uiState.test {
            val actualState: SettingsUiState = expectMostRecentItem()
            assertFalse(actualState.searchCalculatorRow)
            assertFalse(actualState.searchWebRow)
            assertFalse(actualState.searchPlayStoreRow)
            assertEquals(SearchEngine.Kagi, actualState.searchEngine)
            assertEquals(TEST_CUSTOM_SEARCH_ENGINE_TEMPLATE, actualState.searchEngineTemplate)
        }
    }

    @Test
    fun `persists the Web search and Play Store rows`() {
        runTest {
            val mockPreferencesRepository: IPreferencesRepository = createPreferencesRepositoryMock()
            val viewModel: SettingsViewModel = createSettingsViewModel(mockPreferencesRepository = mockPreferencesRepository)

            viewModel.setSearchWebRow(false)
            viewModel.setSearchPlayStoreRow(false)

            verify(exactly = 1) { mockPreferencesRepository.setSearchWebRow(false) }
            verify(exactly = 1) { mockPreferencesRepository.setSearchPlayStoreRow(false) }
        }
    }

    @Test
    fun `exposes the stored Contact results switch when the permission is granted`() = runTest {
        val viewModel: SettingsViewModel = createSettingsViewModel(
            mockPreferencesRepository = createPreferencesRepositoryMock(settings = Settings(searchContacts = true)),
            mockContactSearchSource = createContactSearchSourceMock(hasPermission = MutableStateFlow(true))
        )

        viewModel.uiState.test {
            assertTrue(expectMostRecentItem().searchContacts)
        }
    }

    @Test
    fun `hides the Contact results switch without the Contacts permission`() = runTest {
        val viewModel: SettingsViewModel = createSettingsViewModel(
            mockPreferencesRepository = createPreferencesRepositoryMock(settings = Settings(searchContacts = true)),
            mockContactSearchSource = createContactSearchSourceMock(hasPermission = MutableStateFlow(false))
        )

        viewModel.uiState.test {
            assertFalse(expectMostRecentItem().searchContacts)
        }
    }

    @Test
    fun `persists the Search engine`() {
        runTest {
            val mockPreferencesRepository: IPreferencesRepository = createPreferencesRepositoryMock()
            val viewModel: SettingsViewModel = createSettingsViewModel(mockPreferencesRepository = mockPreferencesRepository)

            viewModel.setSearchEngine(SearchEngine.Brave)

            verify(exactly = 1) { mockPreferencesRepository.setSearchEngine(SearchEngine.Brave) }
        }
    }

    @Test
    fun `persists the custom Search engine template`() {
        runTest {
            val mockPreferencesRepository: IPreferencesRepository = createPreferencesRepositoryMock()
            val viewModel: SettingsViewModel = createSettingsViewModel(mockPreferencesRepository = mockPreferencesRepository)
            val inputTemplate: String = TEST_CUSTOM_SEARCH_ENGINE_TEMPLATE

            viewModel.setCustomSearchEngineTemplate(inputTemplate)

            verify(exactly = 1) { mockPreferencesRepository.setCustomSearchEngineTemplate(inputTemplate) }
        }
    }

    @Test
    fun `resets every Custom icon`() {
        runTest {
            val mockPreferencesRepository: IPreferencesRepository = createPreferencesRepositoryMock()
            val viewModel: SettingsViewModel = createSettingsViewModel(mockPreferencesRepository = mockPreferencesRepository)
            viewModel.resetCustomIcons()
            verify(exactly = 1) { mockPreferencesRepository.resetCustomIcons() }
        }
    }

    @Test
    fun `reports no stopped suggestions until one is stopped`() = runTest {
        val inputStoppedKeys: MutableStateFlow<Set<String>> = MutableStateFlow(emptySet())
        val viewModel: SettingsViewModel = createSettingsViewModel(
            mockStoppedSuggestionRepository = createStoppedSuggestionRepositoryMock(keys = inputStoppedKeys)
        )

        viewModel.hasStoppedSuggestions.test {
            assertFalse(expectMostRecentItem())
            inputStoppedKeys.value = setOf("com.example/.Main_UserHandle{0}")
            assertTrue(expectMostRecentItem())
        }
    }

    @Test
    fun `resets every stopped suggestion`() = runTest {
        val mockStoppedSuggestionRepository: IStoppedSuggestionRepository = resetStoppedSuggestions()

        coVerify(exactly = 1) { mockStoppedSuggestionRepository.reset() }
    }

    @Test
    fun `logs a failed reset of the stopped suggestions without crashing`() = runTest {
        val logRecorder: TimberLogRecorder = TimberLogRecorder()

        logRecorder.record {
            resetStoppedSuggestions { mockStoppedSuggestionRepository ->
                coEvery { mockStoppedSuggestionRepository.reset() } throws IllegalStateException("Could not reset")
            }
        }

        logRecorder.assertLogged("Failed to reset the stopped suggestions")
        logRecorder.assertLogged("Could not reset")
    }

    private fun resetStoppedSuggestions(stub: (IStoppedSuggestionRepository) -> Unit = {}): IStoppedSuggestionRepository {
        val mockStoppedSuggestionRepository: IStoppedSuggestionRepository = createStoppedSuggestionRepositoryMock()
        stub(mockStoppedSuggestionRepository)
        val viewModel: SettingsViewModel = createSettingsViewModel(mockStoppedSuggestionRepository = mockStoppedSuggestionRepository)

        viewModel.resetStoppedSuggestions()

        return mockStoppedSuggestionRepository
    }

    private suspend fun TestScope.assertFontWaitsForImportedFonts(
        settings: AppearanceSettings,
        readFont: SettingsUiState.() -> ChosenFont?
    ) {
        val viewModel: SettingsViewModel = createSettingsViewModel(
            mockAppearanceSettingsRepository = createAppearanceSettingsRepositoryMock(settings = settings),
            mockImportedFontStore = createImportedFontStoreMock(storedFonts = MutableStateFlow(null))
        )

        viewModel.uiState.test {
            assertNull(expectMostRecentItem().readFont())
        }
    }

    private suspend fun TestScope.assertExposesChosenFont(
        settings: AppearanceSettings,
        expectedFontId: FontId,
        readFont: SettingsUiState.() -> ChosenFont?
    ) {
        val viewModel: SettingsViewModel = createSettingsViewModel(
            mockAppearanceSettingsRepository = createAppearanceSettingsRepositoryMock(settings = settings)
        )

        viewModel.uiState.test {
            assertEquals(ChosenFont(fontId = expectedFontId, isUnavailable = false), expectMostRecentItem().readFont())
        }
    }

    private suspend fun TestScope.assertUnavailableImportedFontFallsBackToSystem(
        settings: AppearanceSettings,
        readFont: SettingsUiState.() -> ChosenFont?
    ) {
        val viewModel: SettingsViewModel = createSettingsViewModel(
            mockAppearanceSettingsRepository = createAppearanceSettingsRepositoryMock(settings = settings),
            mockImportedFontStore = createImportedFontStoreMock(storedFonts = MutableStateFlow(emptyList()))
        )

        viewModel.uiState.test {
            assertEquals(ChosenFont(fontId = FontId.SYSTEM, isUnavailable = true), expectMostRecentItem().readFont())
        }
    }

    private suspend fun TestScope.assertRemovingChosenImportedFontResetsSlot(
        settings: AppearanceSettings,
        readFont: SettingsUiState.() -> ChosenFont?,
        expectedFontIdAfterReset: FontId,
        verifyReset: suspend (IAppearanceSettingsRepository) -> Unit
    ) {
        val mockAppearanceSettingsRepository: IAppearanceSettingsRepository =
            createAppearanceSettingsRepositoryMock(settings = settings)
        val viewModel: SettingsViewModel = createSettingsViewModel(
            mockAppearanceSettingsRepository = mockAppearanceSettingsRepository,
            mockImportedFontStore = createImportedFontStoreMock(storedFonts = MutableStateFlow(listOf(TEST_IMPORTED_FONT)))
        )

        viewModel.uiState.test {
            assertEquals(ChosenFont(fontId = TEST_IMPORTED_FONT_ID, isUnavailable = false), expectMostRecentItem().readFont())
            viewModel.removeImportedFont(importedFont = TEST_IMPORTED_FONT)

            assertEquals(expectedFontIdAfterReset, expectMostRecentItem().readFont()?.fontId)
            verifyReset(mockAppearanceSettingsRepository)
        }
    }

    private suspend fun TestScope.assertRemovingOtherImportedFontKeepsSlot(
        settings: AppearanceSettings,
        expectedFontId: FontId,
        readFont: SettingsUiState.() -> ChosenFont?,
        verifyKept: suspend (IAppearanceSettingsRepository) -> Unit
    ) {
        val mockAppearanceSettingsRepository: IAppearanceSettingsRepository =
            createAppearanceSettingsRepositoryMock(settings = settings)
        val viewModel: SettingsViewModel = createSettingsViewModel(
            mockAppearanceSettingsRepository = mockAppearanceSettingsRepository,
            mockImportedFontStore = createImportedFontStoreMock(storedFonts = MutableStateFlow(listOf(TEST_IMPORTED_FONT)))
        )

        viewModel.uiState.test {
            assertEquals(ChosenFont(fontId = expectedFontId, isUnavailable = false), expectMostRecentItem().readFont())
            viewModel.removeImportedFont(importedFont = TEST_IMPORTED_FONT)

            verifyKept(mockAppearanceSettingsRepository)
        }
    }

    private suspend fun <T> TestScope.assertExposesSetting(expected: T, inputSettings: Settings, read: SettingsUiState.() -> T) {
        val viewModel: SettingsViewModel = createSettingsViewModel(
            mockPreferencesRepository = createPreferencesRepositoryMock(settings = inputSettings)
        )

        viewModel.uiState.test {
            assertEquals(expected, expectMostRecentItem().read())
        }
    }

    private suspend fun <T> TestScope.assertLeavesAppearanceSettingUnset(
        inputSettings: AppearanceSettings,
        read: SettingsUiState.() -> T?
    ) {
        val viewModel: SettingsViewModel = createSettingsViewModel(
            mockAppearanceSettingsRepository = createAppearanceSettingsRepositoryMock(settings = inputSettings)
        )

        assertNull(viewModel.uiState.value.read())
    }

    private suspend fun <T> TestScope.assertAppearanceExposesSetting(
        expected: T,
        inputSettings: AppearanceSettings,
        read: SettingsUiState.() -> T
    ) {
        val viewModel: SettingsViewModel = createSettingsViewModel(
            mockAppearanceSettingsRepository = createAppearanceSettingsRepositoryMock(settings = inputSettings)
        )

        viewModel.uiState.test {
            assertEquals(expected, expectMostRecentItem().read())
        }
    }

    @Test
    fun `exposes the repository's backup state`() = runTest {
        val actualState: MutableStateFlow<BackupState> = MutableStateFlow(BackupState.Idle)
        val viewModel: SettingsViewModel = createSettingsViewModel(
            mockBackupRepository = createBackupRepositoryMock(state = actualState)
        )

        viewModel.backupState.test {
            assertEquals(BackupState.Idle, awaitItem())
            actualState.value = BackupState.Written(displayName = TEST_BACKUP_FILE_NAME)
            assertEquals(BackupState.Written(displayName = TEST_BACKUP_FILE_NAME), awaitItem())
        }
    }

    @Test
    fun `asks the repository for a backup`() {
        runTest {
            val mockBackupRepository: IBackupRepository = createBackupRepositoryMock()
            val viewModel: SettingsViewModel = createSettingsViewModel(mockBackupRepository = mockBackupRepository)

            viewModel.createBackup()

            verify(exactly = 1) { mockBackupRepository.createBackup() }
        }
    }

    @Test
    fun `asks the repository to share a backup`() {
        runTest {
            val mockBackupRepository: IBackupRepository = createBackupRepositoryMock()
            val viewModel: SettingsViewModel = createSettingsViewModel(mockBackupRepository = mockBackupRepository)

            viewModel.shareBackup()

            verify(exactly = 1) { mockBackupRepository.shareBackup() }
        }
    }

    @Test
    fun `reports a Backup file that could not be shared`() {
        runTest {
            val mockBackupRepository: IBackupRepository = createBackupRepositoryMock()
            val viewModel: SettingsViewModel = createSettingsViewModel(mockBackupRepository = mockBackupRepository)

            viewModel.reportShareFailure()

            verify(exactly = 1) { mockBackupRepository.reportShareFailure() }
        }
    }

    @Test
    fun `exposes the repository's share requests`() = runTest {
        val actualRequests: MutableSharedFlow<FileShareRequest> = MutableSharedFlow()
        val viewModel: SettingsViewModel = createSettingsViewModel(
            mockBackupRepository = createBackupRepositoryMock(shareRequests = actualRequests)
        )

        viewModel.backupShareRequests.test {
            actualRequests.emit(FileShareRequest(contentUri = TEST_BACKUP_URI))
            assertEquals(FileShareRequest(contentUri = TEST_BACKUP_URI), awaitItem())
        }
    }

    @Test
    fun `previews the picked Backup file`() = runTest {
        val viewModel: SettingsViewModel = createSettingsViewModel(
            mockBackupRepository = createBackupRepositoryMock(
                previewResult = BackupPreviewResult.Ready(preview = TEST_BACKUP_PREVIEW)
            )
        )

        viewModel.previewBackup(uri = TEST_BACKUP_URI)

        viewModel.backupPreview.test {
            assertEquals(BackupPreviewResult.Ready(preview = TEST_BACKUP_PREVIEW), awaitItem())
        }
    }

    @Test
    fun `reports while the picked Backup file is being read`() = runTest {
        val deferredResult: CompletableDeferred<BackupPreviewResult> = CompletableDeferred()
        val mockBackupRepository: IBackupRepository = createBackupRepositoryMock()
        coEvery { mockBackupRepository.previewBackup(any()) } coAnswers { deferredResult.await() }
        val viewModel: SettingsViewModel = createSettingsViewModel(mockBackupRepository = mockBackupRepository)

        viewModel.previewBackup(uri = TEST_BACKUP_URI)
        assertTrue(viewModel.isReadingBackupPreview.value)

        deferredResult.complete(BackupPreviewResult.Ready(preview = TEST_BACKUP_PREVIEW))

        assertFalse(viewModel.isReadingBackupPreview.value)
        assertEquals(BackupPreviewResult.Ready(preview = TEST_BACKUP_PREVIEW), viewModel.backupPreview.value)
    }

    @Test
    fun `asks the repository to preview the picked Backup file`() {
        runTest {
            val mockBackupRepository: IBackupRepository = createBackupRepositoryMock()
            val viewModel: SettingsViewModel = createSettingsViewModel(mockBackupRepository = mockBackupRepository)

            viewModel.previewBackup(uri = TEST_BACKUP_URI)

            coVerify(exactly = 1) { mockBackupRepository.previewBackup(uri = TEST_BACKUP_URI) }
        }
    }

    @Test
    fun `shows why a picked Backup file was rejected`() = runTest {
        val viewModel: SettingsViewModel = createSettingsViewModel(
            mockBackupRepository = createBackupRepositoryMock(
                previewResult = BackupPreviewResult.Rejected(rejection = BackupRejection.MADE_BY_NEWER_RAIL)
            )
        )

        viewModel.previewBackup(uri = TEST_BACKUP_URI)

        viewModel.backupPreview.test {
            assertEquals(BackupPreviewResult.Rejected(rejection = BackupRejection.MADE_BY_NEWER_RAIL), awaitItem())
        }
    }

    @Test
    fun `closes the Backup preview`() = runTest {
        val viewModel: SettingsViewModel = createSettingsViewModel()

        viewModel.previewBackup(uri = TEST_BACKUP_URI)
        viewModel.dismissBackupPreview()

        assertNull(viewModel.backupPreview.value)
        assertFalse(viewModel.isReadingBackupPreview.value)
    }

    @Test
    fun `restores the picked Backup file`() {
        runTest {
            val mockBackupRepository: IBackupRepository = createBackupRepositoryMock()
            val viewModel: SettingsViewModel = createSettingsViewModel(mockBackupRepository = mockBackupRepository)

            viewModel.previewBackup(uri = TEST_BACKUP_URI)
            viewModel.restoreBackup()

            verify(exactly = 1) { mockBackupRepository.restoreBackup(uri = TEST_BACKUP_URI) }
        }
    }

    @Test
    fun `the later of two overlapping previews wins and Confirm restores its URI`() = runTest {
        val inputOlderUri: Uri = Uri.parse("content://rail.test/older-backup${BackupFileFormat.FILE_EXTENSION}")
        val inputOlderPreview: BackupPreviewResult = BackupPreviewResult.Ready(preview = TEST_BACKUP_PREVIEW)
        val inputNewerPreview: BackupPreviewResult = BackupPreviewResult.Ready(
            preview = TEST_BACKUP_PREVIEW.copy(railVersionCode = TEST_BACKUP_PREVIEW.railVersionCode + 1)
        )
        val olderPreview: CompletableDeferred<BackupPreviewResult> = CompletableDeferred()
        val mockBackupRepository: IBackupRepository = createBackupRepositoryMock()
        coEvery { mockBackupRepository.previewBackup(uri = inputOlderUri) } coAnswers { olderPreview.await() }
        coEvery { mockBackupRepository.previewBackup(uri = TEST_BACKUP_URI) } returns inputNewerPreview
        val viewModel: SettingsViewModel = createSettingsViewModel(mockBackupRepository = mockBackupRepository)

        viewModel.previewBackup(uri = inputOlderUri)
        runCurrent()
        viewModel.previewBackup(uri = TEST_BACKUP_URI)
        runCurrent()
        olderPreview.complete(inputOlderPreview)
        runCurrent()

        assertEquals(inputNewerPreview, viewModel.backupPreview.value)
        assertFalse(viewModel.isReadingBackupPreview.value)
        viewModel.restoreBackup()
        verify(exactly = 1) { mockBackupRepository.restoreBackup(uri = TEST_BACKUP_URI) }
        verify(exactly = 0) { mockBackupRepository.restoreBackup(uri = inputOlderUri) }
    }

    @Test
    fun `does not restore before a Backup file is picked`() {
        runTest {
            val mockBackupRepository: IBackupRepository = createBackupRepositoryMock()
            val viewModel: SettingsViewModel = createSettingsViewModel(mockBackupRepository = mockBackupRepository)

            viewModel.restoreBackup()

            verify(exactly = 0) { mockBackupRepository.restoreBackup(any()) }
        }
    }

    @Test
    fun `exposes the repository's restore state`() = runTest {
        val actualState: MutableStateFlow<BackupRestoreState> = MutableStateFlow(BackupRestoreState.Idle)
        val viewModel: SettingsViewModel = createSettingsViewModel(
            mockBackupRepository = createBackupRepositoryMock(restoreState = actualState)
        )

        viewModel.restoreState.test {
            assertEquals(BackupRestoreState.Idle, awaitItem())
            actualState.value = BackupRestoreState.Running
            assertEquals(BackupRestoreState.Running, awaitItem())
            actualState.value = BackupRestoreState.Restored
            assertEquals(BackupRestoreState.Restored, awaitItem())
        }
    }

    @Test
    fun `shows why a Restore was refused`() = runTest {
        val actualState: MutableStateFlow<BackupRestoreState> = MutableStateFlow(BackupRestoreState.Idle)
        val viewModel: SettingsViewModel = createSettingsViewModel(
            mockBackupRepository = createBackupRepositoryMock(restoreState = actualState)
        )

        viewModel.backupPreview.test {
            assertNull(awaitItem())
            actualState.value = BackupRestoreState.Rejected(rejection = BackupRejection.MADE_BY_NEWER_RAIL)
            assertEquals(
                BackupPreviewResult.Rejected(rejection = BackupRejection.MADE_BY_NEWER_RAIL),
                awaitItem()
            )
        }
    }

    @Test
    fun `exposes the Floating button settings off with no Tap or Swipe-up action by default`() = runTest {
        val viewModel: SettingsViewModel = createSettingsViewModel()

        viewModel.uiState.test {
            val actualState: SettingsUiState = expectMostRecentItem()
            assertFalse(actualState.floatingButtonEnabled)
            assertNull(actualState.floatingButtonActionFor(slot = FloatingButtonActionSlot.Tap))
            assertNull(actualState.floatingButtonActionFor(slot = FloatingButtonActionSlot.SwipeUp))
            for (slot in FloatingButtonActionSlot.entries) {
                assertEquals(TapActionLabel.Resource(R.string.none), actualState.labelFor(slot = slot))
            }
            cancelAndIgnoreRemainingEvents()
        }
    }

    @Test
    fun `exposes the stored Floating button setting and resolved action for each slot`() = runTest {
        val inputApp = createApp(name = "Maps", packageName = "com.example.maps")
        val inputAction: TapAction = TapAction.Launchable(key = inputApp.key)
        for (slot in FloatingButtonActionSlot.entries) {
            val viewModel: SettingsViewModel = createSettingsViewModel(
                mockFloatingButtonSettingsRepository = createFloatingButtonSettingsRepositoryMock(
                    FloatingButtonSettings(enabled = true).withAction(slot = slot, action = inputAction)
                ),
                mockLaunchableRepository = createLaunchableRepositoryMock(launchables = listOf(inputApp))
            )

            viewModel.uiState.test {
                val actualState: SettingsUiState = expectMostRecentItem()
                assertTrue(actualState.floatingButtonEnabled)
                assertEquals(inputAction, actualState.floatingButtonActionFor(slot = slot))
                assertEquals(TapActionLabel.Launchable(name = "Maps"), actualState.labelFor(slot = slot))
                cancelAndIgnoreRemainingEvents()
            }
        }
    }

    @Test
    fun `names the chosen Folder in each Floating button action label`() = runTest {
        val inputFolder = Folder(folderId = 1L, name = "Work")
        val inputState: LaunchableState = createLoadedLaunchableState(launchables = emptyList(), folders = listOf(inputFolder))
        for (slot in FloatingButtonActionSlot.entries) {
            val inputAction: TapAction = TapAction.Launchable(key = inputFolder.key)
            val viewModel: SettingsViewModel = createSettingsViewModel(
                mockFloatingButtonSettingsRepository = createFloatingButtonSettingsRepositoryMock(
                    FloatingButtonSettings(enabled = true).withAction(slot = slot, action = inputAction)
                ),
                mockLaunchableRepository = createLaunchableRepositoryMock(state = MutableStateFlow(inputState))
            )

            viewModel.uiState.test {
                val actualState: SettingsUiState = expectMostRecentItem()
                assertEquals(inputAction, actualState.floatingButtonActionFor(slot = slot))
                assertEquals(TapActionLabel.Launchable(name = "Work"), actualState.labelFor(slot = slot))
                cancelAndIgnoreRemainingEvents()
            }
        }
    }

    @Test
    fun `labels the Floating button fixed choices for both actions`() = runTest {
        val expectedLabels: List<TapActionLabel> = listOf(
            TapActionLabel.Resource(CoreUiR.string.open_search),
            TapActionLabel.Resource(CoreUiR.string.open_app_list),
            TapActionLabel.Resource(CoreUiR.string.open_agenda)
        )

        for (slot in FloatingButtonActionSlot.entries) {
            for ((inputAction, expectedLabel) in TEST_FLOATING_BUTTON_FIXED_CHOICES.zip(expectedLabels)) {
                val viewModel: SettingsViewModel = createSettingsViewModel(
                    mockFloatingButtonSettingsRepository = createFloatingButtonSettingsRepositoryMock(
                        FloatingButtonSettings(enabled = true).withAction(slot = slot, action = inputAction)
                    )
                )

                viewModel.uiState.test {
                    val actualState: SettingsUiState = expectMostRecentItem()
                    assertEquals(expectedLabel, actualState.labelFor(slot = slot))
                    cancelAndIgnoreRemainingEvents()
                }
            }
        }
    }

    @Test
    fun `labels an unset Floating button action as None for each slot and keeps Tap Nothing as Nothing`() = runTest {
        val inputCases: List<Triple<FloatingButtonActionSlot, TapAction?, TapActionLabel>> = listOf(
            Triple(FloatingButtonActionSlot.Tap, null, TapActionLabel.Resource(R.string.none)),
            Triple(FloatingButtonActionSlot.Tap, TapAction.SystemDefault, TapActionLabel.Resource(R.string.none)),
            Triple(
                FloatingButtonActionSlot.Tap,
                TapAction.Nothing,
                TapActionLabel.Resource(CoreUiR.string.tap_action_nothing)
            ),
            Triple(FloatingButtonActionSlot.SwipeUp, null, TapActionLabel.Resource(R.string.none)),
            Triple(FloatingButtonActionSlot.SwipeUp, TapAction.SystemDefault, TapActionLabel.Resource(R.string.none)),
            Triple(FloatingButtonActionSlot.SwipeUp, TapAction.Nothing, TapActionLabel.Resource(R.string.none))
        )
        for ((slot, inputAction, expectedLabel) in inputCases) {
            val viewModel: SettingsViewModel = createSettingsViewModel(
                mockFloatingButtonSettingsRepository = createFloatingButtonSettingsRepositoryMock(
                    FloatingButtonSettings(enabled = true).withAction(slot = slot, action = inputAction)
                )
            )

            viewModel.uiState.test {
                val actualState: SettingsUiState = expectMostRecentItem()
                assertEquals(inputAction, actualState.floatingButtonActionFor(slot = slot))
                assertEquals(expectedLabel, actualState.labelFor(slot = slot))
                cancelAndIgnoreRemainingEvents()
            }
        }
    }

    @Test
    fun `labels a Floating button action as Unavailable while its Private Space is Locked and names it when Unlocked`() = runTest {
        val inputPrivateApp = createPrivateApp(name = "Secret")
        val inputLockedState: LaunchableState = createLockedPrivateAppState(app = inputPrivateApp)
        val inputUnlockedState: LaunchableState = createLoadedLaunchableState(launchables = listOf(inputPrivateApp))
        for (slot in FloatingButtonActionSlot.entries) {
            val inputAction: TapAction = TapAction.Launchable(key = inputPrivateApp.key)
            val inputState: MutableStateFlow<LaunchableState> = MutableStateFlow(inputLockedState)
            val viewModel: SettingsViewModel = createSettingsViewModel(
                mockFloatingButtonSettingsRepository = createFloatingButtonSettingsRepositoryMock(
                    FloatingButtonSettings(enabled = true).withAction(slot = slot, action = inputAction)
                ),
                mockLaunchableRepository = createLaunchableRepositoryMock(state = inputState)
            )

            viewModel.uiState.test {
                val actualLockedState: SettingsUiState = expectMostRecentItem()
                assertEquals(TapActionLabel.Resource(CoreUiR.string.unavailable), actualLockedState.labelFor(slot = slot))
                inputState.value = inputUnlockedState
                val actualUnlockedState: SettingsUiState = awaitItem()
                assertEquals(TapActionLabel.Launchable(name = inputPrivateApp.name), actualUnlockedState.labelFor(slot = slot))
                cancelAndIgnoreRemainingEvents()
            }
        }
    }

    @Test
    fun `labels a gone Floating button action as Unavailable for each slot`() = runTest {
        for (slot in FloatingButtonActionSlot.entries) {
            val inputAction: TapAction = TapAction.Launchable(key = "uninstalled")
            val viewModel: SettingsViewModel = createSettingsViewModel(
                mockFloatingButtonSettingsRepository = createFloatingButtonSettingsRepositoryMock(
                    FloatingButtonSettings(enabled = true).withAction(slot = slot, action = inputAction)
                ),
                mockLaunchableRepository = createLaunchableRepositoryMock(launchables = listOf(createApp(name = "Maps")))
            )

            viewModel.uiState.test {
                assertEquals(
                    TapActionLabel.Resource(CoreUiR.string.unavailable),
                    expectMostRecentItem().labelFor(slot = slot)
                )
                cancelAndIgnoreRemainingEvents()
            }
        }
    }

    @Test
    fun `leaves each Floating button action label blank while its Launchable loads`() = runTest {
        val inputApp: App = createApp(name = "Maps", packageName = "com.example.maps")
        val inputAction: TapAction = TapAction.Launchable(key = inputApp.key)
        for (slot in FloatingButtonActionSlot.entries) {
            val inputState: MutableStateFlow<LaunchableState> = MutableStateFlow(
                createLoadedLaunchableState(launchables = listOf(inputApp), readiness = LaunchableReadiness.Loading)
            )
            val viewModel: SettingsViewModel = createSettingsViewModel(
                mockFloatingButtonSettingsRepository = createFloatingButtonSettingsRepositoryMock(
                    FloatingButtonSettings(
                        enabled = true,
                        tapAction = TapAction.OpenSearch,
                        swipeUpAction = TapAction.OpenSearch
                    ).withAction(slot = slot, action = inputAction)
                ),
                mockLaunchableRepository = createLaunchableRepositoryMock(state = inputState)
            )

            viewModel.uiState.test {
                var actualState: SettingsUiState = awaitItem()
                while (actualState.floatingButtonActionFor(slot) != inputAction) {
                    actualState = awaitItem()
                }
                assertNull(actualState.labelFor(slot = slot))
                inputState.value = createLoadedLaunchableState(launchables = listOf(inputApp))
                val actualLoadedState: SettingsUiState = awaitItem()
                assertEquals(TapActionLabel.Launchable(name = inputApp.name), actualLoadedState.labelFor(slot = slot))
                cancelAndIgnoreRemainingEvents()
            }
        }
    }

    @Test
    fun `persists the Floating button switch`() = runTest {
        val mockFloatingButtonSettingsRepository: IFloatingButtonSettingsRepository =
            createFloatingButtonSettingsRepositoryMock()
        val viewModel: SettingsViewModel = createSettingsViewModel(
            mockFloatingButtonSettingsRepository = mockFloatingButtonSettingsRepository
        )

        viewModel.setFloatingButtonEnabled(true)
        advanceUntilIdle()

        coVerify(exactly = 1) { mockFloatingButtonSettingsRepository.setEnabled(true) }
    }

    @Test
    fun `exposes the stored Floating button corner and vertical offset`() = runTest {
        val viewModel: SettingsViewModel = createSettingsViewModel(
            mockFloatingButtonSettingsRepository = createFloatingButtonSettingsRepositoryMock(
                FloatingButtonSettings(
                    enabled = true,
                    corner = FloatingButtonCorner.BOTTOM_RIGHT,
                    verticalOffsetDp = 40
                )
            )
        )

        viewModel.uiState.test {
            val actualState: SettingsUiState = expectMostRecentItem()
            assertEquals(FloatingButtonCorner.BOTTOM_RIGHT, actualState.floatingButtonCorner)
            assertEquals(40, actualState.floatingButtonVerticalOffsetDp)
            cancelAndIgnoreRemainingEvents()
        }
    }

    @Test
    fun `exposes the reported Floating button content height`() = runTest {
        val inputContentHeight: FloatingButtonContentHeight = FloatingButtonContentHeight(
            contentHeightDp = 512,
            homeHeightDp = 640,
            orientation = Configuration.ORIENTATION_PORTRAIT
        )
        val viewModel: SettingsViewModel = createSettingsViewModel(
            homeHeightState = createHomeHeightState(contentHeightDp = 512, homeHeightDp = 640)
        )

        viewModel.uiState.test {
            assertEquals(inputContentHeight, expectMostRecentItem().floatingButtonContentHeight)
            cancelAndIgnoreRemainingEvents()
        }
    }

    @Test
    fun `persists each Floating button corner`() = runTest {
        val mockFloatingButtonSettingsRepository: IFloatingButtonSettingsRepository =
            createFloatingButtonSettingsRepositoryMock()
        val viewModel: SettingsViewModel = createSettingsViewModel(
            mockFloatingButtonSettingsRepository = mockFloatingButtonSettingsRepository
        )

        for (inputCorner in FloatingButtonCorner.entries) {
            viewModel.setFloatingButtonCorner(inputCorner)
            advanceUntilIdle()

            coVerify(exactly = 1) { mockFloatingButtonSettingsRepository.setCorner(inputCorner) }
        }
    }

    @Test
    fun `persists the Floating button vertical offset`() = runTest {
        val mockFloatingButtonSettingsRepository: IFloatingButtonSettingsRepository =
            createFloatingButtonSettingsRepositoryMock()
        val viewModel: SettingsViewModel = createSettingsViewModel(
            mockFloatingButtonSettingsRepository = mockFloatingButtonSettingsRepository
        )

        viewModel.setFloatingButtonVerticalOffset(offsetDp = 48)
        advanceUntilIdle()

        coVerify(exactly = 1) { mockFloatingButtonSettingsRepository.setVerticalOffset(offsetDp = 48) }
    }

    @Test
    fun `opens the Floating button Tap action picker with Apps, Standalone shortcuts and Folders`() = runTest {
        val inputApp = createApp(name = "Maps", packageName = "com.example.maps")
        val inputShortcut = createShortcut(packageName = "com.example.messages", longLabel = "New message")
        val inputFolder = Folder(folderId = 1L)
        val inputRailLaunchable = createRailLaunchable(name = "Rail Settings")
        val inputState: LaunchableState = createLoadedLaunchableState(
            launchables = listOf(inputApp, inputShortcut, inputRailLaunchable),
            folders = listOf(inputFolder)
        )
        val viewModel: SettingsViewModel = createSettingsViewModel(
            mockLaunchableRepository = createLaunchableRepositoryMock(state = MutableStateFlow(inputState))
        )

        viewModel.floatingButtonActionPicker.test {
            assertNull(expectMostRecentItem())
            viewModel.openFloatingButtonActionPicker(FloatingButtonActionSlot.Tap)
            val actualPicker: TapActionPickerState<FloatingButtonActionSlot> = awaitItem()
                ?: error("Expected an open Floating button picker")
            assertTrue(actualPicker.isLoaded)
            assertEquals(listOf("Maps", "New message", "Folder"), actualPicker.launchables.map { row -> row.name })
            viewModel.setFloatingButtonActionQuery("map")
            val actualFiltered: TapActionPickerState<FloatingButtonActionSlot> = awaitItem()
                ?: error("Expected an open Floating button picker")
            assertEquals("map", actualFiltered.query)
            assertEquals(listOf("Maps"), actualFiltered.launchables.map { row -> row.name })
            cancelAndIgnoreRemainingEvents()
        }
    }

    @Test
    fun `saves a Floating button action for the slot its picker was opened for and closes it`() = runTest {
        val inputApp = createApp(name = "Maps", packageName = "com.example.maps")
        val inputAction: TapAction = TapAction.Launchable(key = inputApp.key)
        val mockFloatingButtonSettingsRepository: IFloatingButtonSettingsRepository =
            createFloatingButtonSettingsRepositoryMock()
        val viewModel: SettingsViewModel = createSettingsViewModel(
            mockFloatingButtonSettingsRepository = mockFloatingButtonSettingsRepository,
            mockLaunchableRepository = createLaunchableRepositoryMock(launchables = listOf(inputApp))
        )

        viewModel.floatingButtonActionPicker.test {
            assertNull(expectMostRecentItem())
            for (slot in FloatingButtonActionSlot.entries) {
                viewModel.openFloatingButtonActionPicker(slot)
                assertEquals(slot, awaitItem()?.target)
                viewModel.setFloatingButtonAction(slot, inputAction)
                advanceUntilIdle()
                coVerify(exactly = 1) { mockFloatingButtonSettingsRepository.setAction(slot, inputAction) }
                assertNull(expectMostRecentItem())
            }
            cancelAndIgnoreRemainingEvents()
        }
    }

    @Test
    fun `saves None to clear the Floating button Swipe-up action`() = runTest {
        val mockFloatingButtonSettingsRepository: IFloatingButtonSettingsRepository =
            createFloatingButtonSettingsRepositoryMock(
                FloatingButtonSettings(enabled = true, tapAction = TapAction.OpenSearch, swipeUpAction = TapAction.OpenAgenda)
            )
        val viewModel: SettingsViewModel = createSettingsViewModel(
            mockFloatingButtonSettingsRepository = mockFloatingButtonSettingsRepository
        )

        viewModel.setFloatingButtonAction(FloatingButtonActionSlot.SwipeUp, TapAction.Nothing)
        advanceUntilIdle()

        coVerify(exactly = 1) {
            mockFloatingButtonSettingsRepository.setAction(FloatingButtonActionSlot.SwipeUp, TapAction.Nothing)
        }
    }

    @Test
    fun `names the chosen Shortcut in the Floating button Tap action label`() = runTest {
        val inputApp = createApp(name = "Messages", packageName = "com.example.messages")
        val inputShortcut = createShortcut(packageName = inputApp.packageName, longLabel = "New message")
        val inputShortcutKey: ShortcutKey = checkNotNull(ShortcutKey.parse(inputShortcut.key))
        val inputAction: TapAction = TapAction.Launchable(key = inputShortcut.key)
        val mockLaunchableRepository = createLaunchableRepositoryMock(launchables = listOf(inputApp))
        val viewModel: SettingsViewModel = createSettingsViewModel(
            mockFloatingButtonSettingsRepository = createFloatingButtonSettingsRepositoryMock(
                FloatingButtonSettings(enabled = true, tapAction = inputAction)
            ),
            mockLaunchableRepository = mockLaunchableRepository,
            mockFloatingButtonTargetResolver = createFloatingButtonTargetResolver(
                launchableRepository = mockLaunchableRepository,
                shortcutSource = createShortcutSourceMock(
                    resolution = MutableStateFlow(ShortcutResolution(shortcuts = mapOf(inputShortcutKey to inputShortcut)))
                )
            )
        )

        viewModel.uiState.test {
            assertEquals(
                TapActionLabel.Launchable(name = "New message"),
                expectMostRecentItem().labelFor(slot = FloatingButtonActionSlot.Tap)
            )
            cancelAndIgnoreRemainingEvents()
        }
    }

    @Test
    fun `labels a Shortcut in a Locked Private Space as Unavailable for the Floating button Tap action`() = runTest {
        val inputPrivateApp = createPrivateApp(name = "Secret")
        val inputShortcut = createShortcut(
            packageName = inputPrivateApp.packageName,
            profile = inputPrivateApp.profile,
            longLabel = "Secret action"
        )
        val inputShortcutKey: ShortcutKey = checkNotNull(ShortcutKey.parse(inputShortcut.key))
        val inputState: LaunchableState = createLockedPrivateAppState(app = inputPrivateApp)
        val mockLaunchableRepository = createLaunchableRepositoryMock(state = MutableStateFlow(inputState))
        val viewModel: SettingsViewModel = createSettingsViewModel(
            mockFloatingButtonSettingsRepository = createFloatingButtonSettingsRepositoryMock(
                createEnabledFloatingButtonSettings(key = inputShortcut.key)
            ),
            mockLaunchableRepository = mockLaunchableRepository,
            mockFloatingButtonTargetResolver = createFloatingButtonTargetResolver(
                launchableRepository = mockLaunchableRepository,
                shortcutSource = createShortcutSourceMock(
                    resolution = MutableStateFlow(ShortcutResolution(shortcuts = mapOf(inputShortcutKey to inputShortcut)))
                )
            )
        )

        viewModel.uiState.test {
            assertEquals(
                TapActionLabel.Resource(CoreUiR.string.unavailable),
                expectMostRecentItem().labelFor(slot = FloatingButtonActionSlot.Tap)
            )
            cancelAndIgnoreRemainingEvents()
        }
    }

    @Test
    fun `labels a Shortcut placeholder after its Package representative for each Floating button action`() = runTest {
        for (slot in FloatingButtonActionSlot.entries) {
            for (inputCase in shortcutPlaceholderNameCases()) {
                val inputState: MutableStateFlow<LaunchableState> = MutableStateFlow(
                    shortcutPlaceholderState(launchables = inputCase.launchables)
                )
                val viewModel: SettingsViewModel = createFloatingButtonPlaceholderViewModel(
                    slot = slot,
                    inputState = inputState
                )

                viewModel.uiState.test {
                    val actualLabel: TapActionLabel.Launchable = awaitLaunchableLabel(slot = slot)
                    assertEquals(TapActionLabel.Launchable(name = inputCase.expectedName), actualLabel)
                    cancelAndIgnoreRemainingEvents()
                }
            }
        }
    }

    @Test
    fun `updates a Shortcut placeholder Settings label live as its Package representative changes`() = runTest {
        val inputTransition: List<ShortcutPlaceholderNameCase> = shortcutPlaceholderNameTransition()
        for (slot in FloatingButtonActionSlot.entries) {
            val mockShortcutSource: IShortcutSource = createShortcutSourceMock()
            val inputState: MutableStateFlow<LaunchableState> = MutableStateFlow(
                shortcutPlaceholderState(launchables = inputTransition.first().launchables)
            )
            val viewModel: SettingsViewModel = createFloatingButtonPlaceholderViewModel(
                slot = slot,
                inputState = inputState,
                mockShortcutSource = mockShortcutSource
            )

            viewModel.uiState.test {
                var actualLabel: TapActionLabel? = awaitLaunchableLabel(slot = slot)
                assertEquals(TapActionLabel.Launchable(name = inputTransition.first().expectedName), actualLabel)
                for (inputStep in inputTransition.drop(1)) {
                    inputState.value = shortcutPlaceholderState(launchables = inputStep.launchables)
                    actualLabel = awaitLabelChange(slot = slot, previousLabel = actualLabel)
                    assertEquals(TapActionLabel.Launchable(name = inputStep.expectedName), actualLabel)
                }
                verify(exactly = 1) { mockShortcutSource.resolve(any()) }
                cancelAndIgnoreRemainingEvents()
            }
        }
    }

    @Test
    fun `opens the Floating button Shortcut picker from either action picker and saves to the action it was opened for`() = runTest {
        val inputApp = createApp(name = "Messages", packageName = "com.example.messages")
        val inputShortcut = createShortcut(packageName = inputApp.packageName, longLabel = "New message")
        val mockFloatingButtonSettingsRepository = createFloatingButtonSettingsRepositoryMock(
            FloatingButtonSettings(
                enabled = true,
                tapAction = TapAction.Launchable(key = inputShortcut.key),
                swipeUpAction = TapAction.OpenSearch
            )
        )
        val viewModel: SettingsViewModel = createSettingsViewModel(
            mockFloatingButtonSettingsRepository = mockFloatingButtonSettingsRepository,
            mockLaunchableRepository = createLaunchableRepositoryMock(launchables = listOf(inputApp)),
            mockShortcutPickerSource = createShortcutPickerSourceMock(
                appsWithShortcuts = MutableStateFlow(
                    listOf(
                        AppShortcuts(
                            app = inputApp,
                            result = ShortcutsResult.Available(shortcuts = listOf(inputShortcut))
                        )
                    )
                )
            )
        )

        viewModel.floatingButtonShortcutPicker.test {
            assertEquals(FloatingButtonShortcutPickerState.Closed, awaitItem())
            for (slot in FloatingButtonActionSlot.entries) {
                viewModel.openFloatingButtonActionPicker(slot)
                viewModel.openFloatingButtonShortcutPicker(slot)
                val actualPicking: FloatingButtonShortcutPickerState.Picking =
                    expectMostRecentItem() as? FloatingButtonShortcutPickerState.Picking
                        ?: error("Expected an open Shortcut picker")
                assertEquals(slot, actualPicking.slot)
                assertEquals(
                    listOf("New message"),
                    actualPicking.picker.groups.flatMap { group -> group.apps }
                        .flatMap { appShortcuts -> appShortcuts.result.shortcutsOrEmpty() }
                        .map { shortcut -> shortcut.longLabel }
                )
                assertEquals(
                    if (slot == FloatingButtonActionSlot.Tap) setOf(inputShortcut.key) else emptySet(),
                    actualPicking.picker.selectedKeys
                )
                viewModel.setFloatingButtonAction(slot = slot, action = TapAction.Launchable(key = inputShortcut.key))
                advanceUntilIdle()
                coVerify(exactly = 1) {
                    mockFloatingButtonSettingsRepository.setAction(slot, TapAction.Launchable(key = inputShortcut.key))
                }
                assertEquals(FloatingButtonShortcutPickerState.Closed, expectMostRecentItem())
            }
            cancelAndIgnoreRemainingEvents()
        }
    }

    @Test
    fun `keeps the Floating button action picker while its Shortcut picker is pending and cancels it on close`() = runTest {
        val inputApp = createApp(name = "Messages", packageName = "com.example.messages")
        val inputShortcut = createShortcut(packageName = inputApp.packageName, longLabel = "New message")
        val inputAppsWithShortcuts: MutableSharedFlow<List<AppShortcuts>> = MutableSharedFlow(replay = 1)
        val viewModel: SettingsViewModel = createSettingsViewModel(
            mockFloatingButtonSettingsRepository = createFloatingButtonSettingsRepositoryMock(
                FloatingButtonSettings(enabled = true, tapAction = TapAction.OpenSearch)
            ),
            mockLaunchableRepository = createLaunchableRepositoryMock(launchables = listOf(inputApp)),
            mockShortcutPickerSource = createShortcutPickerSourceMock(appsWithShortcuts = inputAppsWithShortcuts)
        )
        backgroundScope.launch { viewModel.floatingButtonActionPicker.collect {} }
        backgroundScope.launch { viewModel.floatingButtonShortcutPicker.collect {} }
        runCurrent()
        viewModel.openFloatingButtonActionPicker(FloatingButtonActionSlot.Tap)
        runCurrent()
        viewModel.openFloatingButtonShortcutPicker(FloatingButtonActionSlot.Tap)
        runCurrent()

        assertEquals(FloatingButtonActionSlot.Tap, viewModel.floatingButtonActionPicker.value?.target)
        assertEquals(FloatingButtonShortcutPickerState.Closed, viewModel.floatingButtonShortcutPicker.value)

        viewModel.closeFloatingButtonActionPicker()
        runCurrent()
        assertNull(viewModel.floatingButtonActionPicker.value)
        inputAppsWithShortcuts.emit(
            listOf(AppShortcuts(app = inputApp, result = ShortcutsResult.Available(shortcuts = listOf(inputShortcut))))
        )
        runCurrent()
        assertEquals(FloatingButtonShortcutPickerState.Closed, viewModel.floatingButtonShortcutPicker.value)

        viewModel.openFloatingButtonActionPicker(FloatingButtonActionSlot.Tap)
        runCurrent()
        viewModel.openFloatingButtonShortcutPicker(FloatingButtonActionSlot.Tap)
        runCurrent()
        assertTrue(viewModel.floatingButtonShortcutPicker.value is FloatingButtonShortcutPickerState.Picking)
        assertNull(viewModel.floatingButtonActionPicker.value)

        viewModel.openFloatingButtonShortcutPicker(FloatingButtonActionSlot.SwipeUp)
        runCurrent()
        assertTrue(viewModel.floatingButtonShortcutPicker.value is FloatingButtonShortcutPickerState.Picking)
        viewModel.dismissFloatingButtonShortcutPicker(slot = FloatingButtonActionSlot.SwipeUp)
        runCurrent()
        assertEquals(FloatingButtonActionSlot.SwipeUp, viewModel.floatingButtonActionPicker.value?.target)
        assertEquals(FloatingButtonShortcutPickerState.Closed, viewModel.floatingButtonShortcutPicker.value)
    }

    @Test
    fun `leaves each Floating button action label blank while its Shortcut resolves`() = runTest {
        val inputShortcut = createShortcut(packageName = "com.example.messages", longLabel = "New message")
        val inputKey: ShortcutKey = checkNotNull(ShortcutKey.parse(inputShortcut.key))
        for (slot in FloatingButtonActionSlot.entries) {
            val inputResolution: MutableSharedFlow<ShortcutResolution> = MutableSharedFlow()
            val mockShortcutSource: IShortcutSource = mockk()
            every { mockShortcutSource.resolve(any()) } returns inputResolution
            val inputState: MutableStateFlow<LaunchableState> = MutableStateFlow(
                shortcutPlaceholderState(launchables = listOf(createApp(packageName = inputShortcut.packageName)))
            )
            val viewModel: SettingsViewModel = createFloatingButtonPlaceholderViewModel(
                slot = slot,
                inputState = inputState,
                mockShortcutSource = mockShortcutSource
            )

            viewModel.uiState.test {
                var actualState: SettingsUiState = awaitItem()
                while (actualState.floatingButtonActionFor(slot) != TapAction.Launchable(key = inputShortcut.key)) {
                    actualState = awaitItem()
                }
                assertNull(actualState.labelFor(slot = slot))
                inputResolution.emit(ShortcutResolution(shortcuts = mapOf(inputKey to inputShortcut)))
                assertEquals(
                    TapActionLabel.Launchable(name = "New message"),
                    awaitLabelChange(slot = slot, previousLabel = actualState.labelFor(slot = slot))
                )
                cancelAndIgnoreRemainingEvents()
            }
        }
    }

    private fun TestScope.assertPersistsAppearanceSetting(
        persist: SettingsViewModel.() -> Unit,
        verifyCall: suspend IAppearanceSettingsRepository.() -> Unit
    ) {
        val mockAppearanceSettingsRepository: IAppearanceSettingsRepository = createAppearanceSettingsRepositoryMock()
        val viewModel: SettingsViewModel = createSettingsViewModel(
            mockAppearanceSettingsRepository = mockAppearanceSettingsRepository
        )

        viewModel.persist()

        coVerify(exactly = 1) { mockAppearanceSettingsRepository.verifyCall() }
    }

    private fun createFloatingButtonPlaceholderViewModel(
        slot: FloatingButtonActionSlot,
        inputState: MutableStateFlow<LaunchableState>,
        mockShortcutSource: IShortcutSource = createShortcutSourceMock()
    ): SettingsViewModel {
        val mockLaunchableRepository: ILaunchableRepository = createLaunchableRepositoryMock(inputState)
        return createSettingsViewModel(
            mockFloatingButtonSettingsRepository = createFloatingButtonSettingsRepositoryMock(
                FloatingButtonSettings(enabled = true).withAction(
                    slot = slot,
                    action = TapAction.Launchable(key = inputPlaceholderShortcutKey.format())
                )
            ),
            mockLaunchableRepository = mockLaunchableRepository,
            mockFloatingButtonTargetResolver = createFloatingButtonTargetResolver(
                launchableRepository = mockLaunchableRepository,
                shortcutSource = mockShortcutSource,
                shortcutPlaceholderMarkDao = createMarkedShortcutPlaceholderMarkDao(key = inputPlaceholderShortcutKey)
            )
        )
    }

    private suspend fun TurbineTestContext<SettingsUiState>.awaitLaunchableLabel(
        slot: FloatingButtonActionSlot
    ): TapActionLabel.Launchable {
        while (true) {
            val actualLabel: TapActionLabel? = awaitItem().labelFor(slot = slot)
            if (actualLabel is TapActionLabel.Launchable) {
                return actualLabel
            }
        }
    }

    private suspend fun TurbineTestContext<SettingsUiState>.awaitLabelChange(
        slot: FloatingButtonActionSlot,
        previousLabel: TapActionLabel?
    ): TapActionLabel? {
        var actualLabel: TapActionLabel? = previousLabel
        while (actualLabel == previousLabel) {
            actualLabel = awaitItem().labelFor(slot = slot)
        }
        return actualLabel
    }

    private fun SettingsUiState.labelFor(slot: FloatingButtonActionSlot): TapActionLabel? =
        slot.select(tap = floatingButtonTapActionLabel, swipeUp = floatingButtonSwipeUpActionLabel)

    private fun TestScope.assertPersists(persist: SettingsViewModel.() -> Unit, verifyCall: IPreferencesRepository.() -> Unit) {
        val mockPreferencesRepository: IPreferencesRepository = createPreferencesRepositoryMock()
        val viewModel: SettingsViewModel = createSettingsViewModel(mockPreferencesRepository = mockPreferencesRepository)

        viewModel.persist()

        verify(exactly = 1) { mockPreferencesRepository.verifyCall() }
    }
}
