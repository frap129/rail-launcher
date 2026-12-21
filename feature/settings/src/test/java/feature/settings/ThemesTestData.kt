package feature.settings

import android.net.Uri
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.ViewModelStore
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import core.data.appearance.AccentColor
import core.data.appearance.AppearanceSettings
import core.data.appearance.DimLevel
import core.data.appearance.FontId
import core.data.appearance.IconSize
import core.data.appearance.TextColor
import core.data.appearance.TextSize
import core.data.appearance.ThemeMode
import core.data.fonts.IImportedFontImporter
import core.data.fonts.IImportedFontStore
import core.data.icons.IIconRepository
import core.data.icons.model.DotColor
import core.data.icons.model.Icon
import core.data.icons.model.IconPack
import core.data.icons.model.IconShape
import core.data.icons.model.IconStyle
import core.data.prefs.BatteryVisibility
import core.data.prefs.ClockStyle
import core.data.prefs.DateFormatPreset
import core.data.prefs.HeaderAlignment
import core.data.prefs.HeaderSettings
import core.data.prefs.HeaderSize
import core.data.prefs.Settings
import core.data.prefs.TimeFormat
import core.data.room.AppDatabase
import core.data.testing.TEST_CLOCK_READING_INSTANT
import core.data.testing.TEST_ICON_PACK_PACKAGE
import core.data.testing.TEST_THEME_NAME
import core.data.testing.createClockReading
import core.data.testing.createClockSourceMock
import core.data.testing.createCustomIconPack
import core.data.testing.createIconRepositoryMock
import core.data.testing.createImportedFontImporterMock
import core.data.testing.createImportedFontStoreMock
import core.data.testing.createTheme
import core.data.themes.IThemePreviewSource
import core.data.themes.IThemeRepository
import core.data.themes.Theme
import core.data.themes.ThemePreviewContent
import core.data.themes.ThemeSnapshot
import core.data.time.IClockSource
import core.ui.model.data.THEME_EDITOR_THEME_ID_ARGUMENT
import core.ui.themes.FakeThemePreviewSource
import core.ui.themes.createThemePreviewHeaderFormatter
import core.ui.themes.createThemePreviewSampleApps
import core.ui.widgets.HeaderFormatter
import io.mockk.Runs
import io.mockk.coEvery
import io.mockk.every
import io.mockk.just
import io.mockk.mockk
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import org.junit.Assert.assertEquals
import org.koin.core.module.Module
import org.koin.dsl.module

/** The name a Theme editor test gives a new Theme. */
const val TEST_NEW_THEME_NAME: String = "Studio"

/** The saved Theme id the Theme editor tests edit. */
const val TEST_EDITOR_THEME_ID: Long = 7L

/** The font file URI Theme font tests import. */
val TEST_FONT_URI: Uri = Uri.parse("content://rail.test/font")

/** The current look a Theme editor test starts a new Theme from. */
val TEST_EDITOR_CURRENT_LOOK: ThemeSnapshot = ThemeSnapshot(
    themeMode = ThemeMode.DARK,
    textColor = TextColor.WHITE,
    textSize = TextSize(105),
    iconShape = IconShape.CIRCLE,
    clockStyle = ClockStyle.CLASSIC,
    timeFormat = TimeFormat.H12
)

/** The saved snapshot a Theme editor test starts editing from. */
val TEST_EDITOR_SAVED_SNAPSHOT: ThemeSnapshot = ThemeSnapshot(
    themeMode = ThemeMode.LIGHT,
    accentColor = AccentColor.Custom(argb = 0xFF2196F3.toInt()),
    textColor = TextColor.AUTOMATIC,
    textSize = TextSize(115),
    fontId = FontId.FRAUNCES,
    twoFontMode = true,
    decorativeFontId = FontId.SPACE_GROTESK,
    iconSize = IconSize.LARGE,
    hideStatusBar = true,
    dimLevel = DimLevel(30),
    iconPack = TEST_ICON_PACK_PACKAGE,
    iconShape = IconShape.SQUIRCLE,
    reshapeOldIcons = false,
    iconStyle = IconStyle.DOTS,
    dotColor = DotColor.ACCENT,
    autoFill = true,
    clockVisible = false,
    dateVisible = true,
    clockStyle = ClockStyle.STACKED,
    timeFormat = TimeFormat.H24,
    showAmPm = true,
    dateFormat = DateFormatPreset.DAY_AND_MONTH,
    alignment = HeaderAlignment.CENTER,
    headerSize = HeaderSize.LARGE,
    batteryVisibility = BatteryVisibility.ALWAYS
)

/** The saved Theme Theme editor tests edit. */
fun createEditedTheme(snapshot: ThemeSnapshot = TEST_EDITOR_SAVED_SNAPSHOT, isCurrent: Boolean = true): Theme =
    createTheme(id = TEST_EDITOR_THEME_ID, name = TEST_THEME_NAME, snapshot = snapshot, isCurrent = isCurrent)

/** A changed draft of the Theme editor in [mode]. */
fun createThemeEditorDraft(
    mode: ThemeEditorMode = ThemeEditorMode.Create,
    draft: ThemeSnapshot = TEST_EDITOR_SAVED_SNAPSHOT.copy(textSize = TextSize(120))
): ThemeEditorDraft = ThemeEditorDraft(
    mode = mode,
    draft = draft,
    baseline = TEST_EDITOR_SAVED_SNAPSHOT
)

/** Attaches [viewModel] to a ViewModelStore, whose clear clears it as leaving its screen does. */
inline fun <reified V : ViewModel> createViewModelStoreOf(viewModel: V): ViewModelStore {
    val viewModelStore: ViewModelStore = ViewModelStore()
    ViewModelProvider.create(viewModelStore, viewModelFactory { initializer { viewModel } })[V::class]
    return viewModelStore
}

/** A SavedStateHandle targeting [themeId] in the Theme editor. */
fun createThemeEditorSavedStateHandle(themeId: Long = TEST_EDITOR_THEME_ID): SavedStateHandle =
    SavedStateHandle(mapOf(THEME_EDITOR_THEME_ID_ARGUMENT to themeId))

/** A ThemesViewModel over [themeRepository], reading Imported fonts from [importedFontStore]. */
fun createThemesViewModel(
    themeRepository: IThemeRepository,
    importedFontStore: IImportedFontStore = createImportedFontStoreMock(),
    keptDraftStore: IKeptThemeDraftStore = IKeptThemeDraftStoreImpl()
): ThemesViewModel = ThemesViewModel(
    themeRepository = themeRepository,
    importedFontStore = importedFontStore,
    keptDraftStore = keptDraftStore
)

/** A MockK [IThemeRepository] exposing [themes]. */
fun createThemeRepositoryMock(themes: Flow<List<Theme>> = MutableStateFlow(emptyList())): IThemeRepository {
    val mockThemeRepository: IThemeRepository = mockk()
    every { mockThemeRepository.themes } returns themes
    return mockThemeRepository
}

/** A Theme editor repository mock whose current look and saved Themes tests control. */
fun createThemeEditorRepositoryMock(
    currentLook: ThemeSnapshot = TEST_EDITOR_CURRENT_LOOK,
    themes: List<Theme> = emptyList()
): IThemeRepository {
    val mockThemeRepository: IThemeRepository = createThemeRepositoryMock(MutableStateFlow(themes))
    coEvery { mockThemeRepository.currentLook() } returns currentLook
    coEvery { mockThemeRepository.saveTheme(any(), any()) } just Runs
    coEvery { mockThemeRepository.updateTheme(any(), any()) } returns true
    return mockThemeRepository
}

/** The installed Icon packs a Theme editor test offers. */
fun createThemeEditorIconRepositoryMock(
    iconPacks: Flow<Set<IconPack>> = MutableStateFlow(setOf(IconPack.SystemIconPack, createCustomIconPack())),
    installedIconPacks: Set<IconPack> = setOf(IconPack.SystemIconPack, createCustomIconPack())
): IIconRepository = createIconRepositoryMock(
    inputIcon = Icon.ApplicationIcon(packageName = TEST_ICON_PACK_PACKAGE),
    iconPacks = iconPacks,
    installedIconPacks = installedIconPacks
)

/** A Clock source reading 2:05 PM on October 20, 2026 in 12-hour time for Theme editor tests. */
fun createThemeEditorClockSourceMock(): IClockSource = createClockSourceMock(
    reading = createClockReading(instant = TEST_CLOCK_READING_INSTANT, isSystem24Hour = false)
)

/** The Koin module Theme preview tests need, reporting each requested snapshot to [onPreviewRequested]. */
fun createThemePreviewKoinModule(onPreviewRequested: (ThemeSnapshot) -> Unit = {}): Module = module {
    single<IThemePreviewSource> {
        FakeThemePreviewSource { snapshot: ThemeSnapshot ->
            onPreviewRequested(snapshot)
            ThemePreviewContent(snapshot = snapshot, launchables = createThemePreviewSampleApps())
        }
    }
    single<HeaderFormatter> { createThemePreviewHeaderFormatter() }
    single<IImportedFontStore> { createImportedFontStoreMock() }
}

/** A ThemeEditorViewModel over mocks that tests control. */
fun createThemeEditorViewModel(
    mockThemeRepository: IThemeRepository = createThemeEditorRepositoryMock(),
    mockIconRepository: IIconRepository = createThemeEditorIconRepositoryMock(),
    mockImportedFontStore: IImportedFontStore = createImportedFontStoreMock(),
    mockImportedFontImporter: IImportedFontImporter = createImportedFontImporterMock(),
    keptDraftStore: IKeptThemeDraftStore = IKeptThemeDraftStoreImpl(),
    mockClockSource: IClockSource = createThemeEditorClockSourceMock(),
    formatter: HeaderFormatter = createThemePreviewHeaderFormatter(),
    savedStateHandle: SavedStateHandle = SavedStateHandle()
): ThemeEditorViewModel = ThemeEditorViewModel(
    themeRepository = mockThemeRepository,
    iconRepository = mockIconRepository,
    importedFontStore = mockImportedFontStore,
    importedFontImporter = mockImportedFontImporter,
    keptDraftStore = keptDraftStore,
    clockSource = mockClockSource,
    formatter = formatter,
    savedStateHandle = savedStateHandle
)

/** Asserts the live look's rows hold exactly [appearance], [settings] and [header]. */
suspend fun AppDatabase.assertLookRows(appearance: AppearanceSettings, settings: Settings, header: HeaderSettings) {
    assertEquals(appearance, getAppearanceSettingsDao().getRow())
    assertEquals(settings, getSettingsDao().getRow())
    assertEquals(header, getHeaderSettingsDao().getRow())
}
