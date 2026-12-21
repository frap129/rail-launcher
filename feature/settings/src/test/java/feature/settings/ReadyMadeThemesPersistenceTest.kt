package feature.settings

import app.cash.turbine.test
import core.data.appearance.AccentColor
import core.data.appearance.AppearanceSettings
import core.data.appearance.DimLevel
import core.data.appearance.FontId
import core.data.appearance.IconSize
import core.data.appearance.TextColor
import core.data.appearance.TextSize
import core.data.appearance.ThemeMode
import core.data.fonts.IImportedFontStore
import core.data.icons.model.DotColor
import core.data.icons.model.IconShape
import core.data.icons.model.IconStyle
import core.data.prefs.AppListOrder
import core.data.prefs.BatteryVisibility
import core.data.prefs.ClockStyle
import core.data.prefs.DateFormatPreset
import core.data.prefs.HeaderAlignment
import core.data.prefs.HeaderSettings
import core.data.prefs.HeaderSize
import core.data.prefs.HeaderTapSetting
import core.data.prefs.Settings
import core.data.prefs.TimeFormat
import core.data.room.AppDatabase
import core.data.testing.MainDispatcherRule
import core.data.testing.TEST_SDK
import core.data.testing.createImportedFontStoreMock
import core.data.testing.createThemeRepository
import core.data.testing.createThemeWallpaperStoreMock
import core.data.testing.formatDuplicateThemeName
import core.data.testing.seedThemeLook
import core.data.themes.IThemeRepository
import core.data.themes.ReadyMadeTheme
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.advanceUntilIdle
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

private const val EXPECTED_READY_MADE_DUPLICATE_NAME: String = "Sunset copy"
private val EXPECTED_APPLIED_APPEARANCE: AppearanceSettings = AppearanceSettings(
    themeMode = ThemeMode.LIGHT,
    textColor = TextColor.AUTOMATIC,
    textSize = TextSize(115),
    iconSize = IconSize.LARGE,
    hideStatusBar = true,
    dimLevel = DimLevel(30),
    fontId = FontId.FRAUNCES,
    twoFontMode = true,
    decorativeFontId = FontId.SPACE_GROTESK
).withAccentColor(AccentColor.Custom(argb = 0xFF2196F3.toInt()))
private val EXPECTED_APPLIED_SETTINGS: Settings = Settings(
    iconPack = null,
    iconShape = IconShape.SQUIRCLE,
    reshapeOldIcons = false,
    iconStyle = IconStyle.DOTS,
    dotColor = DotColor.ACCENT,
    autoFill = true,
    showRail = false,
    appListOrder = AppListOrder.MOST_USED
)
private val EXPECTED_APPLIED_HEADER: HeaderSettings = HeaderSettings(
    clockVisible = false,
    dateVisible = true,
    clockStyle = ClockStyle.STACKED,
    timeFormat = TimeFormat.H24,
    showAmPm = true,
    dateFormat = DateFormatPreset.DAY_AND_MONTH,
    alignment = HeaderAlignment.CENTER,
    size = HeaderSize.LARGE,
    timeTapTarget = HeaderTapSetting.OpenAgenda,
    dateTapTarget = HeaderTapSetting.Nothing,
    batteryVisibility = BatteryVisibility.ALWAYS
)
private val INPUT_LIVE_APPEARANCE: AppearanceSettings = AppearanceSettings(
    themeMode = ThemeMode.DARK,
    textSize = TextSize(95)
)
private val INPUT_LIVE_SETTINGS: Settings = Settings(
    iconShape = IconShape.CIRCLE,
    showRail = false,
    appListOrder = AppListOrder.MOST_USED
)
private val INPUT_LIVE_HEADER: HeaderSettings = HeaderSettings(
    clockStyle = ClockStyle.BOLD,
    timeTapTarget = HeaderTapSetting.OpenAgenda,
    dateTapTarget = HeaderTapSetting.Nothing
)

private data class ReadyMadeThemesPersistenceSetup(val viewModel: ThemesViewModel, val themeRepository: IThemeRepository)

private suspend fun seedInputLiveLook(database: AppDatabase) {
    seedThemeLook(
        database = database,
        appearance = INPUT_LIVE_APPEARANCE,
        settings = INPUT_LIVE_SETTINGS,
        header = INPUT_LIVE_HEADER
    )
}

@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
@Config(manifest = Config.NONE, sdk = [TEST_SDK])
class ReadyMadeThemesPersistenceTest {
    @get:Rule
    val mainDispatcherRule: MainDispatcherRule = MainDispatcherRule()

    @Test
    fun `applies a ready-made Theme and undoes it against the live rows`() = themeDatabaseTest(seed = ::seedInputLiveLook) { database ->
        val inputReadyMadeTheme: ReadyMadeTheme = createReadyMadeTheme()
        val setup: ReadyMadeThemesPersistenceSetup = createPersistenceSetup(
            database = database,
            inputReadyMadeTheme = inputReadyMadeTheme
        )

        setup.viewModel.applyTheme(
            name = TEST_READY_MADE_THEME_NAME,
            snapshot = inputReadyMadeTheme.snapshot,
            wallpaperApplication = ThemeWallpaperApplication.None
        )
        val actualEvent: ThemeAppliedEvent = setup.viewModel.themeAppliedState.filterNotNull().first()

        assertEquals(TEST_READY_MADE_THEME_NAME, actualEvent.themeName)
        database.assertLookRows(
            appearance = EXPECTED_APPLIED_APPEARANCE,
            settings = EXPECTED_APPLIED_SETTINGS,
            header = EXPECTED_APPLIED_HEADER
        )
        setup.viewModel.undoApply(previousLook = actualEvent.previousLook)
        advanceUntilIdle()
        database.assertLookRows(appearance = INPUT_LIVE_APPEARANCE, settings = INPUT_LIVE_SETTINGS, header = INPUT_LIVE_HEADER)
    }

    @Test
    fun `editing a ready-made Theme creates a saved duplicate and leaves the original and live rows unchanged`() =
        themeDatabaseTest(seed = ::seedInputLiveLook) { database ->
            val inputReadyMadeTheme: ReadyMadeTheme = createReadyMadeTheme()
            val setup: ReadyMadeThemesPersistenceSetup = createPersistenceSetup(
                database = database,
                inputReadyMadeTheme = inputReadyMadeTheme
            )

            setup.viewModel.readyMadeThemes.test {
                advanceUntilIdle()
                assertEquals(listOf(inputReadyMadeTheme), expectMostRecentItem())
                setup.viewModel.openThemeEditorEvents.test {
                    setup.viewModel.editReadyMadeTheme(
                        theme = inputReadyMadeTheme,
                        name = TEST_READY_MADE_THEME_NAME,
                        formatDuplicateName = ::formatDuplicateThemeName
                    )
                    advanceUntilIdle()
                    val actualEvent: ThemeEditorRequestedEvent = awaitItem()
                    val actualTheme = setup.themeRepository.themes.first().single()

                    assertEquals(actualTheme.id, actualEvent.themeId)
                    assertEquals(EXPECTED_READY_MADE_DUPLICATE_NAME, actualTheme.name)
                    assertEquals(TEST_READY_MADE_SNAPSHOT, actualTheme.snapshot)
                    database.assertLookRows(appearance = INPUT_LIVE_APPEARANCE, settings = INPUT_LIVE_SETTINGS, header = INPUT_LIVE_HEADER)
                }
                expectNoEvents()
            }
        }

    private fun createPersistenceSetup(database: AppDatabase, inputReadyMadeTheme: ReadyMadeTheme): ReadyMadeThemesPersistenceSetup {
        val mockImportedFontStore: IImportedFontStore = createImportedFontStoreMock()
        val themeRepository: IThemeRepository = createThemeRepository(
            database = database,
            iconRepository = createThemeEditorIconRepositoryMock(),
            importedFontStore = mockImportedFontStore,
            wallpaperStore = createThemeWallpaperStoreMock()
        )
        val viewModel: ThemesViewModel = createThemesViewModel(
            themeRepository = themeRepository,
            importedFontStore = mockImportedFontStore,
            readyMadeThemeRepository = createReadyMadeThemeRepositoryMock(MutableStateFlow(listOf(inputReadyMadeTheme)))
        )
        return ReadyMadeThemesPersistenceSetup(viewModel = viewModel, themeRepository = themeRepository)
    }
}
