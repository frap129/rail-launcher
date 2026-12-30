package feature.settings

import core.data.accessibility.ILockScreenSource
import core.data.appearance.IAppearanceSettingsRepository
import core.data.backup.IBackupRepository
import core.data.fonts.IImportedFontImporter
import core.data.fonts.IImportedFontStore
import core.data.icons.model.Icon
import core.data.launchables.ILaunchableRepository
import core.data.prefs.IFloatingButtonSettingsRepository
import core.data.prefs.IFloatingButtonTargetResolver
import core.data.prefs.IPreferencesRepository
import core.data.profiles.IPrivateSpaceStatus
import core.data.search.IContactSearchSource
import core.data.search.IStoppedSuggestionRepository
import core.data.shortcuts.IShortcutPickerSource
import core.data.testing.FakeLockScreenSource
import core.data.testing.TEST_RAIL_ICON_RES_ID
import core.data.testing.createAppearanceSettingsRepositoryMock
import core.data.testing.createBackupRepositoryMock
import core.data.testing.createContactSearchSourceMock
import core.data.testing.createFloatingButtonSettingsRepositoryMock
import core.data.testing.createFloatingButtonTargetResolver
import core.data.testing.createIconRepositoryMock
import core.data.testing.createImportedFontImporterMock
import core.data.testing.createImportedFontStoreMock
import core.data.testing.createLaunchableRepositoryMock
import core.data.testing.createPreferencesRepositoryMock
import core.data.testing.createPrivateSpaceStatusMock
import core.data.testing.createSearchSettings
import core.data.testing.createShortcutPickerSourceMock
import core.data.testing.createStoppedSuggestionRepositoryMock
import core.ui.layout.HomeHeightState

/** A [SettingsViewModel] over mocks, with the Search settings it reads and every stored preference defaulted. */
fun createSettingsViewModel(
    mockPreferencesRepository: IPreferencesRepository = createPreferencesRepositoryMock(),
    mockFloatingButtonSettingsRepository: IFloatingButtonSettingsRepository = createFloatingButtonSettingsRepositoryMock(),
    mockLaunchableRepository: ILaunchableRepository = createLaunchableRepositoryMock(),
    mockFloatingButtonTargetResolver: IFloatingButtonTargetResolver =
        createFloatingButtonTargetResolver(launchableRepository = mockLaunchableRepository),
    mockShortcutPickerSource: IShortcutPickerSource = createShortcutPickerSourceMock(),
    mockPrivateSpaceStatus: IPrivateSpaceStatus = createPrivateSpaceStatusMock(),
    mockContactSearchSource: IContactSearchSource = createContactSearchSourceMock(),
    mockStoppedSuggestionRepository: IStoppedSuggestionRepository = createStoppedSuggestionRepositoryMock(),
    mockAppearanceSettingsRepository: IAppearanceSettingsRepository = createAppearanceSettingsRepositoryMock(),
    mockImportedFontStore: IImportedFontStore = createImportedFontStoreMock(),
    mockImportedFontImporter: IImportedFontImporter = createImportedFontImporterMock(),
    mockBackupRepository: IBackupRepository = createBackupRepositoryMock(),
    mockLockScreenSource: ILockScreenSource = FakeLockScreenSource(),
    homeHeightState: HomeHeightState = HomeHeightState()
): SettingsViewModel = SettingsViewModel(
    prefsRepo = mockPreferencesRepository,
    floatingButtonSettingsRepository = mockFloatingButtonSettingsRepository,
    floatingButtonTargetResolver = mockFloatingButtonTargetResolver,
    shortcutPickerSource = mockShortcutPickerSource,
    iconRepo = createIconRepositoryMock(inputIcon = Icon.RailIcon(resId = TEST_RAIL_ICON_RES_ID)),
    privateSpaceStatus = mockPrivateSpaceStatus,
    searchSettings = createSearchSettings(
        mockPreferencesRepository = mockPreferencesRepository,
        mockContactSearchSource = mockContactSearchSource
    ),
    launchableRepo = mockLaunchableRepository,
    stoppedSuggestionRepo = mockStoppedSuggestionRepository,
    appearanceSettingsRepository = mockAppearanceSettingsRepository,
    importedFontStore = mockImportedFontStore,
    importedFontImporter = mockImportedFontImporter,
    backupRepository = mockBackupRepository,
    lockScreenSource = mockLockScreenSource,
    homeHeightState = homeHeightState
)
