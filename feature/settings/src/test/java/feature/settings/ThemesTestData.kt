package feature.settings

import android.content.Context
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
import core.data.testing.createInMemoryDatabase
import core.data.testing.createTheme
import core.data.testing.createThemeExportRepositoryMock
import core.data.testing.createThemeImportRepositoryMock
import core.data.testing.createThemeWallpaperStoreMock
import core.data.testing.createWallpaperSourceMock
import core.data.themes.IReadyMadeThemeRepository
import core.data.themes.IThemeExportRepository
import core.data.themes.IThemeImportRepository
import core.data.themes.IThemePreviewSource
import core.data.themes.IThemeRepository
import core.data.themes.ReadyMadeTheme
import core.data.themes.Theme
import core.data.themes.ThemePreviewContent
import core.data.themes.ThemeSnapshot
import core.data.themes.ThemeWallpaper
import core.data.themes.readyMadeThemeIds
import core.data.time.IClockSource
import core.data.wallpapers.IThemeWallpaperStore
import core.data.wallpapers.IWallpaperSource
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
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestDispatcher
import kotlinx.coroutines.test.TestResult
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.koin.core.module.Module
import org.koin.dsl.module
import org.robolectric.RuntimeEnvironment

/** The name a Theme editor test gives a new Theme. */
const val TEST_NEW_THEME_NAME: String = "Studio"

/** The id of the ready-made Theme the Themes screen tests show. */
const val TEST_READY_MADE_THEME_ID: String = "sunset"

/** The name of the ready-made Theme the Themes screen tests show. */
const val TEST_READY_MADE_THEME_NAME: String = "Sunset"

/** The ready-made Theme id with no shipped manifest or name string. */
const val TEST_MISSING_READY_MADE_THEME_ID: String = "missing_ready_made_theme"

/** The saved Theme id the Theme editor tests edit. */
const val TEST_EDITOR_THEME_ID: Long = 7L

/** The font file URI Theme font tests import. */
val TEST_FONT_URI: Uri = Uri.parse("content://rail.test/font")

/** The wallpaper image URI Theme editor tests pick. */
val TEST_WALLPAPER_URI: Uri = Uri.parse("content://rail.test/wallpaper")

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

/** The snapshot the ready-made Theme test fixture describes. */
val TEST_READY_MADE_SNAPSHOT: ThemeSnapshot = TEST_EDITOR_SAVED_SNAPSHOT.copy(iconPack = null)

/** A ready-made Theme for Themes screen and ViewModel tests. */
fun createReadyMadeTheme(
    id: String = TEST_READY_MADE_THEME_ID,
    snapshot: ThemeSnapshot = TEST_READY_MADE_SNAPSHOT,
    isCurrent: Boolean = false
): ReadyMadeTheme = ReadyMadeTheme(id = id, snapshot = snapshot, isCurrent = isCurrent)

/** The saved Theme Theme editor tests edit. */
fun createEditedTheme(snapshot: ThemeSnapshot = TEST_EDITOR_SAVED_SNAPSHOT, isCurrent: Boolean = true): Theme =
    createTheme(id = TEST_EDITOR_THEME_ID, name = TEST_THEME_NAME, snapshot = snapshot, isCurrent = isCurrent)

/** A changed draft of the Theme editor in [mode], with [wallpaper] picked but not saved. */
fun createThemeEditorDraft(
    mode: ThemeEditorMode = ThemeEditorMode.Create,
    draft: ThemeSnapshot = TEST_EDITOR_SAVED_SNAPSHOT.copy(textSize = TextSize(120)),
    wallpaper: ThemeWallpaper? = null
): ThemeEditorDraft = ThemeEditorDraft(
    mode = mode,
    draft = draft,
    baseline = TEST_EDITOR_SAVED_SNAPSHOT,
    wallpaper = wallpaper,
    baselineWallpaper = null
)

/** A Kept Theme draft store deleting unsaved wallpapers from [wallpaperStore]. */
fun createKeptThemeDraftStore(wallpaperStore: IThemeWallpaperStore = createThemeWallpaperStoreMock()): IKeptThemeDraftStore =
    IKeptThemeDraftStoreImpl(wallpaperStore = wallpaperStore)

/** Attaches [viewModel] to a ViewModelStore, whose clear clears it as leaving its screen does. */
inline fun <reified V : ViewModel> createViewModelStoreOf(viewModel: V): ViewModelStore {
    val viewModelStore: ViewModelStore = ViewModelStore()
    ViewModelProvider.create(viewModelStore, viewModelFactory { initializer { viewModel } })[V::class]
    return viewModelStore
}

/** A SavedStateHandle targeting [themeId] in the Theme editor. */
fun createThemeEditorSavedStateHandle(themeId: Long = TEST_EDITOR_THEME_ID): SavedStateHandle =
    SavedStateHandle(mapOf(THEME_EDITOR_THEME_ID_ARGUMENT to themeId))

/** A MockK [IThemeRepository] exposing [themes]. */
fun createThemeRepositoryMock(themes: Flow<List<Theme>> = MutableStateFlow(emptyList())): IThemeRepository {
    val mockThemeRepository: IThemeRepository = mockk()
    every { mockThemeRepository.themes } returns themes
    return mockThemeRepository
}

/** A MockK [IReadyMadeThemeRepository] exposing [themes]. */
fun createReadyMadeThemeRepositoryMock(themes: Flow<List<ReadyMadeTheme>> = MutableStateFlow(emptyList())): IReadyMadeThemeRepository {
    val mockReadyMadeThemeRepository: IReadyMadeThemeRepository = mockk()
    every { mockReadyMadeThemeRepository.themes } returns themes
    return mockReadyMadeThemeRepository
}

/** The id of the first shipped ready-made Theme manifest in [context]'s assets. */
fun shippedReadyMadeThemeId(context: Context): String = requireNotNull(readyMadeThemeIds(assets = context.assets).firstOrNull()) {
    "Expected at least one shipped ready-made Theme manifest"
}

/** A ThemesViewModel over [themeRepository], reading Imported fonts from [importedFontStore]. */
fun createThemesViewModel(
    themeRepository: IThemeRepository,
    importedFontStore: IImportedFontStore = createImportedFontStoreMock(),
    readyMadeThemeRepository: IReadyMadeThemeRepository = createReadyMadeThemeRepositoryMock(),
    themeExportRepository: IThemeExportRepository = createThemeExportRepositoryMock(),
    themeImportRepository: IThemeImportRepository = createThemeImportRepositoryMock(),
    wallpaperStore: IThemeWallpaperStore = createThemeWallpaperStoreMock(),
    wallpaperSource: IWallpaperSource = createWallpaperSourceMock(),
    keptDraftStore: IKeptThemeDraftStore = createKeptThemeDraftStore(wallpaperStore = wallpaperStore)
): ThemesViewModel = ThemesViewModel(
    themeRepository = themeRepository,
    readyMadeThemeRepository = readyMadeThemeRepository,
    importedFontStore = importedFontStore,
    themeExportRepository = themeExportRepository,
    themeImportRepository = themeImportRepository,
    wallpaperStore = wallpaperStore,
    wallpaperSource = wallpaperSource,
    keptDraftStore = keptDraftStore
)

/** A Theme editor repository mock whose current look and saved Themes tests control. */
fun createThemeEditorRepositoryMock(
    currentLook: ThemeSnapshot = TEST_EDITOR_CURRENT_LOOK,
    themes: List<Theme> = emptyList()
): IThemeRepository {
    val mockThemeRepository: IThemeRepository = createThemeRepositoryMock(MutableStateFlow(themes))
    coEvery { mockThemeRepository.currentLook() } returns currentLook
    coEvery { mockThemeRepository.saveTheme(any(), any(), any()) } just Runs
    coEvery { mockThemeRepository.updateTheme(any(), any(), any()) } returns true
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
    single<IThemeWallpaperStore> { createThemeWallpaperStoreMock() }
}

/** Runs [testBody] against a fresh in-memory AppDatabase on the test scheduler, after [seed]. */
@OptIn(ExperimentalCoroutinesApi::class)
fun themeDatabaseTest(seed: suspend (AppDatabase) -> Unit, testBody: suspend TestScope.(AppDatabase) -> Unit): TestResult = runTest {
    val databaseDispatcher: TestDispatcher = StandardTestDispatcher(testScheduler)
    val database: AppDatabase = createInMemoryDatabase(
        context = RuntimeEnvironment.getApplication(),
        queryContext = databaseDispatcher
    )
    try {
        seed(database)
        testBody(database)
    } finally {
        database.close()
    }
}

/** Asserts the live look's rows hold exactly [appearance], [settings] and [header]. */
suspend fun AppDatabase.assertLookRows(appearance: AppearanceSettings, settings: Settings, header: HeaderSettings) {
    assertEquals(appearance, getAppearanceSettingsDao().getRow())
    assertEquals(settings, getSettingsDao().getRow())
    assertEquals(header, getHeaderSettingsDao().getRow())
}

/** A ThemeEditorViewModel over mocks that tests control. */
fun createThemeEditorViewModel(
    mockThemeRepository: IThemeRepository = createThemeEditorRepositoryMock(),
    mockIconRepository: IIconRepository = createThemeEditorIconRepositoryMock(),
    mockImportedFontStore: IImportedFontStore = createImportedFontStoreMock(),
    mockImportedFontImporter: IImportedFontImporter = createImportedFontImporterMock(),
    mockWallpaperStore: IThemeWallpaperStore = createThemeWallpaperStoreMock(),
    keptDraftStore: IKeptThemeDraftStore = createKeptThemeDraftStore(wallpaperStore = mockWallpaperStore),
    mockClockSource: IClockSource = createThemeEditorClockSourceMock(),
    formatter: HeaderFormatter = createThemePreviewHeaderFormatter(),
    savedStateHandle: SavedStateHandle = SavedStateHandle()
): ThemeEditorViewModel = ThemeEditorViewModel(
    themeRepository = mockThemeRepository,
    iconRepository = mockIconRepository,
    importedFontStore = mockImportedFontStore,
    importedFontImporter = mockImportedFontImporter,
    wallpaperStore = mockWallpaperStore,
    keptDraftStore = keptDraftStore,
    clockSource = mockClockSource,
    formatter = formatter,
    savedStateHandle = savedStateHandle
)
