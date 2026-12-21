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
import core.data.testing.TEST_THEME_NAME
import core.data.testing.createImportedFontStoreMock
import core.data.testing.createInMemoryDatabase
import core.data.testing.createThemeRepository
import core.data.testing.seedThemeLook
import core.data.themes.IThemeRepository
import core.data.themes.Theme
import core.data.themes.ThemeSnapshot
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestResult
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

private val INPUT_LIVE_APPEARANCE: AppearanceSettings = AppearanceSettings(
    themeMode = ThemeMode.DARK,
    textColor = TextColor.WHITE,
    textSize = TextSize(105),
    iconSize = IconSize.LARGE,
    hideStatusBar = true,
    dimLevel = DimLevel(30),
    fontId = FontId.FRAUNCES,
    twoFontMode = true,
    decorativeFontId = FontId.SPACE_GROTESK
).withAccentColor(AccentColor.Custom(argb = 0xFF2196F3.toInt()))
private val INPUT_LIVE_SETTINGS: Settings = Settings(
    iconPack = null,
    iconShape = IconShape.SQUIRCLE,
    reshapeOldIcons = false,
    iconStyle = IconStyle.DOTS,
    dotColor = DotColor.ACCENT,
    autoFill = true,
    showRail = false
)
private val INPUT_LIVE_HEADER: HeaderSettings = HeaderSettings(
    clockVisible = false,
    dateVisible = true,
    clockStyle = ClockStyle.STACKED,
    timeFormat = TimeFormat.H24,
    showAmPm = true,
    dateFormat = DateFormatPreset.DAY_AND_MONTH,
    alignment = HeaderAlignment.CENTER,
    size = HeaderSize.LARGE,
    timeTapTarget = HeaderTapSetting.SystemDefault,
    dateTapTarget = HeaderTapSetting.SystemDefault,
    batteryVisibility = BatteryVisibility.ALWAYS
)
private val INPUT_LIVE_SNAPSHOT: ThemeSnapshot = TEST_EDITOR_SAVED_SNAPSHOT.copy(
    themeMode = ThemeMode.DARK,
    textColor = TextColor.WHITE,
    textSize = TextSize(105),
    iconPack = null
)

@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
@Config(manifest = Config.NONE, sdk = [TEST_SDK])
class ThemeEditorPersistenceTest {
    @get:Rule
    val mainDispatcherRule: MainDispatcherRule = MainDispatcherRule()

    @Test
    fun `editing and saving a theme leaves the live rows unchanged and stops marking the edited current theme current`() =
        editorDatabaseTest { database ->
            val mockImportedFontStore: IImportedFontStore = createImportedFontStoreMock()
            val repository: IThemeRepository = createThemeRepository(
                database = database,
                iconRepository = createThemeEditorIconRepositoryMock(),
                importedFontStore = mockImportedFontStore
            )
            repository.saveTheme(name = TEST_THEME_NAME)
            val inputTheme: Theme = repository.themes.first().single()
            assertTrue(inputTheme.isCurrent)
            val viewModel: ThemeEditorViewModel = createThemeEditorViewModel(
                mockThemeRepository = repository,
                mockImportedFontStore = mockImportedFontStore,
                savedStateHandle = createThemeEditorSavedStateHandle(themeId = inputTheme.id)
            )

            advanceUntilIdle()
            viewModel.setThemeMode(ThemeMode.LIGHT)
            viewModel.setTextSize(TextSize(120))
            viewModel.saveEditedTheme()
            advanceUntilIdle()

            viewModel.events.test {
                assertEquals(ThemeEditorEvent.Saved, awaitItem())
            }
            database.assertLookRows(appearance = INPUT_LIVE_APPEARANCE, settings = INPUT_LIVE_SETTINGS, header = INPUT_LIVE_HEADER)
            val actualTheme: Theme = repository.themes.first().single()
            assertEquals(inputTheme.id, actualTheme.id)
            assertEquals(TEST_THEME_NAME, actualTheme.name)
            assertEquals(
                INPUT_LIVE_SNAPSHOT.copy(themeMode = ThemeMode.LIGHT, textSize = TextSize(120)),
                actualTheme.snapshot
            )
            assertFalse(actualTheme.isCurrent)
        }

    @Test
    fun `saving a new theme from the editor leaves the live rows unchanged`() = editorDatabaseTest { database ->
        val repository: IThemeRepository = createThemeRepository(
            database = database,
            iconRepository = createThemeEditorIconRepositoryMock(),
            importedFontStore = createImportedFontStoreMock()
        )
        val viewModel: ThemeEditorViewModel = createThemeEditorViewModel(mockThemeRepository = repository)

        advanceUntilIdle()
        viewModel.setThemeMode(ThemeMode.LIGHT)
        viewModel.setTextSize(TextSize(120))
        viewModel.saveNewTheme(name = TEST_NEW_THEME_NAME)
        advanceUntilIdle()

        viewModel.events.test {
            assertEquals(ThemeEditorEvent.Saved, awaitItem())
        }
        database.assertLookRows(appearance = INPUT_LIVE_APPEARANCE, settings = INPUT_LIVE_SETTINGS, header = INPUT_LIVE_HEADER)
        val actualNewTheme: Theme = repository.themes.first().single()
        assertEquals(TEST_NEW_THEME_NAME, actualNewTheme.name)
        assertEquals(
            INPUT_LIVE_SNAPSHOT.copy(themeMode = ThemeMode.LIGHT, textSize = TextSize(120)),
            actualNewTheme.snapshot
        )
        assertFalse(actualNewTheme.isCurrent)
        assertEquals(1, database.getThemeDao().getAll().size)
    }

    private fun editorDatabaseTest(testBody: suspend TestScope.(AppDatabase) -> Unit): TestResult = runTest {
        val databaseDispatcher = StandardTestDispatcher(testScheduler)
        val database: AppDatabase = createInMemoryDatabase(
            context = RuntimeEnvironment.getApplication(),
            queryContext = databaseDispatcher
        )
        try {
            seedThemeLook(
                database = database,
                appearance = INPUT_LIVE_APPEARANCE,
                settings = INPUT_LIVE_SETTINGS,
                header = INPUT_LIVE_HEADER
            )
            testBody(database)
        } finally {
            database.close()
        }
    }
}
