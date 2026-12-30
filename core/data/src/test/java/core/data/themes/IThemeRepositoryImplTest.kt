package core.data.themes

import android.content.Context
import core.data.appearance.AccentColor
import core.data.appearance.AppearanceSettings
import core.data.appearance.DimLevel
import core.data.appearance.FontId
import core.data.appearance.IAppearanceSettingsRepository
import core.data.appearance.IconSize
import core.data.appearance.TextColor
import core.data.appearance.TextSize
import core.data.appearance.ThemeMode
import core.data.favorites.FavoriteRecord
import core.data.folders.FolderRecord
import core.data.fonts.FontWriteResult
import core.data.fonts.IImportedFontStore
import core.data.fonts.IImportedFontStoreImpl
import core.data.icons.IIconRepository
import core.data.icons.model.CustomIcon
import core.data.icons.model.DotColor
import core.data.icons.model.Icon
import core.data.icons.model.IconPack
import core.data.icons.model.IconShape
import core.data.icons.model.IconStyle
import core.data.prefs.AppListOrder
import core.data.prefs.BatteryVisibility
import core.data.prefs.ClockStyle
import core.data.prefs.DateFormatPreset
import core.data.prefs.FloatingButtonCorner
import core.data.prefs.FloatingButtonSettings
import core.data.prefs.HeaderAlignment
import core.data.prefs.HeaderSettings
import core.data.prefs.HeaderSize
import core.data.prefs.IPreferencesRepository
import core.data.prefs.LaunchableCustomization
import core.data.prefs.LaunchablePackCustomIconRecord
import core.data.prefs.Settings
import core.data.prefs.TapAction
import core.data.prefs.TimeFormat
import core.data.prefs.canSetBatteryVisibility
import core.data.room.dao.ThemeDao
import core.data.testing.InMemoryDatabaseTest
import core.data.testing.MISSING_ICON_PACK_PACKAGE
import core.data.testing.TEST_ACCENT_COLOR
import core.data.testing.TEST_CORRUPT_FONT_BYTES
import core.data.testing.TEST_CUSTOM_ICON_DRAWABLE_NAME
import core.data.testing.TEST_CUSTOM_NAME
import core.data.testing.TEST_DUPLICATE_THEME_SUFFIX
import core.data.testing.TEST_FAVORITE_KEY
import core.data.testing.TEST_FONT_BYTES
import core.data.testing.TEST_FONT_MAX_BYTES
import core.data.testing.TEST_ICON_PACK_PACKAGE
import core.data.testing.TEST_IMPORTED_FONT
import core.data.testing.TEST_IMPORTED_FONT_ID
import core.data.testing.TEST_OTHER_THEME_NAME
import core.data.testing.TEST_SDK
import core.data.testing.TEST_THEME_NAME
import core.data.testing.TimberLogRecorder
import core.data.testing.createCustomIconPack
import core.data.testing.createEnabledFloatingButtonSettings
import core.data.testing.createIconRepositoryMock
import core.data.testing.createTestFontFile
import core.data.testing.createThemeRepository
import core.data.testing.createThemeWallpaperStore
import core.data.testing.createThemeWallpaperStoreMock
import core.data.testing.createWallpaperImageFile
import core.data.testing.formatDuplicateThemeName
import core.data.testing.privateFontDirectory
import core.data.testing.privateWallpaperDirectory
import core.data.testing.privateWallpaperFiles
import core.data.testing.seedThemeLook
import core.data.wallpapers.IThemeWallpaperStore
import core.data.widgets.IWidgetSettingsRepository
import core.data.widgets.IWidgetSettingsRepositoryImpl
import core.data.widgets.WidgetKind
import core.data.widgets.WidgetPlaceRecord
import core.data.widgets.WidgetRecord
import core.util.MAX_LAUNCHABLE_NAME_LENGTH
import io.mockk.coEvery
import io.mockk.coVerify
import io.mockk.spyk
import java.io.File
import java.io.IOException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Deferred
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.Job
import kotlinx.coroutines.async
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runCurrent
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

private const val INPUT_RENAMED_THEME_NAME: String = "Holiday"
private const val EXPECTED_DUPLICATE_THEME_NAME: String = "$TEST_THEME_NAME$TEST_DUPLICATE_THEME_SUFFIX"
private const val EXPECTED_SECOND_DUPLICATE_THEME_NAME: String = "$EXPECTED_DUPLICATE_THEME_NAME 2"
private const val EXPECTED_THIRD_DUPLICATE_THEME_NAME: String = "$EXPECTED_DUPLICATE_THEME_NAME 3"
private const val MISSING_THEME_ID: Long = 999L
private val INPUT_ALL_HIDDEN_HEADER: HeaderSettings = HeaderSettings(
    clockVisible = false,
    dateVisible = false,
    clockStyle = ClockStyle.BOLD,
    timeTapTarget = TapAction.OpenAgenda,
    dateTapTarget = TapAction.Nothing,
    batteryVisibility = BatteryVisibility.CHARGING_OR_LOW
)
private val INPUT_CUSTOM_ICON: CustomIcon = CustomIcon.PackDrawable(
    packPackageName = TEST_ICON_PACK_PACKAGE,
    drawableName = TEST_CUSTOM_ICON_DRAWABLE_NAME
)

@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
@Config(manifest = Config.NONE, sdk = [TEST_SDK])
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class IThemeRepositoryImplTest : InMemoryDatabaseTest() {
    override val seedsReshapeOldIconsOff: Boolean = false

    private val context: Context = RuntimeEnvironment.getApplication()
    private val importedFontStore: IImportedFontStore = IImportedFontStoreImpl(
        context = context,
        dispatcher = databaseDispatcher
    )
    private val wallpaperStore: IThemeWallpaperStore = createThemeWallpaperStore(
        context = context,
        dispatcher = databaseDispatcher
    )

    @Before
    fun clearImportedFontsBeforeTest() {
        privateFontDirectory(context = context).deleteRecursively()
        privateWallpaperDirectory(context = context).deleteRecursively()
    }

    @Test
    fun `saves the current look and applying it restores every setting`() = databaseTest {
        val inputAppearance: AppearanceSettings = AppearanceSettings(
            themeMode = ThemeMode.LIGHT,
            textColor = TextColor.WHITE,
            textSize = TextSize(115),
            iconSize = IconSize.LARGE,
            hideStatusBar = true,
            dimLevel = DimLevel(30),
            fontId = FontId.FRAUNCES,
            twoFontMode = true,
            decorativeFontId = FontId.SPACE_GROTESK
        ).withAccentColor(TEST_ACCENT_COLOR)
        val inputSettings: Settings = Settings(
            iconPack = TEST_ICON_PACK_PACKAGE,
            iconShape = IconShape.SQUIRCLE,
            reshapeOldIcons = false,
            iconStyle = IconStyle.DOTS,
            dotColor = DotColor.ACCENT,
            autoFill = true,
            showRail = false
        )
        val inputHeader: HeaderSettings = HeaderSettings(
            clockVisible = false,
            dateVisible = true,
            clockStyle = ClockStyle.STACKED,
            timeFormat = TimeFormat.H24,
            showAmPm = true,
            dateFormat = DateFormatPreset.DAY_AND_MONTH,
            alignment = HeaderAlignment.CENTER,
            size = HeaderSize.LARGE,
            timeTapTarget = TapAction.OpenAgenda,
            dateTapTarget = TapAction.Nothing,
            batteryVisibility = BatteryVisibility.ALWAYS
        )
        seedThemeLook(database = database, appearance = inputAppearance, settings = inputSettings, header = inputHeader)
        val repository: IThemeRepository = createRepository(installedIconPacks = setOf(IconPack.SystemIconPack, createCustomIconPack()))
        repository.saveTheme(name = TEST_THEME_NAME)
        val inputLiveHeader: HeaderSettings = HeaderSettings(
            clockVisible = true,
            dateVisible = false,
            clockStyle = ClockStyle.CLASSIC,
            size = HeaderSize.SMALL,
            timeTapTarget = TapAction.Launchable(key = "com.example.other/.Main"),
            dateTapTarget = TapAction.OpenAgenda
        )
        seedThemeLook(
            database = database,
            appearance = AppearanceSettings(),
            settings = Settings(showRail = true, appListOrder = AppListOrder.MOST_USED),
            header = inputLiveHeader
        )
        val inputTheme: Theme = repository.themes.first().single { theme -> theme.name == TEST_THEME_NAME }

        repository.applyTheme(snapshot = inputTheme.snapshot)

        assertEquals(inputAppearance, database.getAppearanceSettingsDao().getRow())
        assertEquals(
            Settings(
                iconPack = TEST_ICON_PACK_PACKAGE,
                iconShape = IconShape.SQUIRCLE,
                reshapeOldIcons = false,
                iconStyle = IconStyle.DOTS,
                dotColor = DotColor.ACCENT,
                autoFill = true,
                showRail = true,
                appListOrder = AppListOrder.MOST_USED
            ),
            database.getSettingsDao().getRow()
        )
        assertEquals(
            inputLiveHeader.copy(
                clockVisible = false,
                dateVisible = true,
                clockStyle = ClockStyle.STACKED,
                timeFormat = TimeFormat.H24,
                showAmPm = true,
                dateFormat = DateFormatPreset.DAY_AND_MONTH,
                alignment = HeaderAlignment.CENTER,
                size = HeaderSize.LARGE,
                batteryVisibility = BatteryVisibility.ALWAYS
            ),
            database.getHeaderSettingsDao().getRow()
        )
        assertTrue(repository.themes.first().single { theme -> theme.name == TEST_THEME_NAME }.isCurrent)
    }

    @Test
    fun `apply leaves Tap actions, Favorites, Folders, widgets and Custom icons unchanged`() = databaseTest {
        seedThemeLook(
            database = database,
            appearance = AppearanceSettings(fontId = FontId.FRAUNCES),
            settings = Settings(iconShape = IconShape.CIRCLE)
        )
        val repository: IThemeRepository = createRepository()
        repository.saveTheme(name = TEST_THEME_NAME)
        val inputHeader: HeaderSettings = HeaderSettings(
            timeTapTarget = TapAction.Launchable(key = "com.example.live/.Main"),
            dateTapTarget = TapAction.OpenAgenda
        )
        seedThemeLook(database = database, appearance = AppearanceSettings(), settings = Settings(), header = inputHeader)
        seedFavorite(key = TEST_FAVORITE_KEY, position = 0)
        val inputFolderId: Long = database.getFolderDao().insert(record = FolderRecord())
        val inputPlaceId: Long = database.getWidgetAreaDao().insertPlace(place = WidgetPlaceRecord(position = 0))
        val inputWidgetId: Long = database.getWidgetAreaDao().insertWidget(
            widget = WidgetRecord(
                placeId = inputPlaceId,
                pagePosition = 0,
                kind = WidgetKind.HEADER
            )
        )
        database.getLaunchableCustomizationDao().setName(key = TEST_FAVORITE_KEY, name = TEST_CUSTOM_NAME)
        seedPackCustomIcon(key = TEST_FAVORITE_KEY, iconPack = TEST_ICON_PACK_PACKAGE, icon = INPUT_CUSTOM_ICON)
        val inputTheme: Theme = repository.themes.first().single { theme -> theme.name == TEST_THEME_NAME }

        repository.applyTheme(snapshot = inputTheme.snapshot)

        assertEquals(inputHeader.timeTapTarget, database.getHeaderSettingsDao().getRow()?.timeTapTarget)
        assertEquals(inputHeader.dateTapTarget, database.getHeaderSettingsDao().getRow()?.dateTapTarget)
        assertEquals(
            listOf(FavoriteRecord(key = TEST_FAVORITE_KEY, position = 0)),
            database.getFavoriteDao().observeAll().first()
        )
        assertEquals(listOf(FolderRecord(id = inputFolderId)), database.getFolderDao().observeAll().first())
        assertEquals(listOf(WidgetPlaceRecord(id = inputPlaceId, position = 0)), database.getWidgetAreaDao().observePlaces().first())
        assertEquals(
            listOf(WidgetRecord(id = inputWidgetId, placeId = inputPlaceId, pagePosition = 0, kind = WidgetKind.HEADER)),
            database.getWidgetAreaDao().observeWidgets().first()
        )
        assertEquals(
            listOf(LaunchableCustomization(key = TEST_FAVORITE_KEY, name = TEST_CUSTOM_NAME)),
            database.getLaunchableCustomizationDao().getAll()
        )
        assertEquals(
            listOf(
                LaunchablePackCustomIconRecord(
                    key = TEST_FAVORITE_KEY,
                    iconPack = TEST_ICON_PACK_PACKAGE,
                    icon = INPUT_CUSTOM_ICON
                )
            ),
            database.getLaunchablePackCustomIconDao().getAll()
        )
    }

    @Test
    fun `apply leaves the Floating button settings unchanged`() = databaseTest {
        seedThemeLook(database = database, appearance = AppearanceSettings(fontId = FontId.FRAUNCES))
        database.getFloatingButtonSettingsDao().upsert(
            createEnabledFloatingButtonSettings(key = "com.example.maps/.MainActivity_UserHandle{0}")
        )
        val repository: IThemeRepository = createRepository()
        repository.saveTheme(name = TEST_THEME_NAME)
        val inputChangedSettings: FloatingButtonSettings = FloatingButtonSettings(
            enabled = false,
            tapAction = TapAction.Launchable(key = "com.example.changed/.MainActivity_UserHandle{0}"),
            swipeUpAction = TapAction.SystemDefault,
            corner = FloatingButtonCorner.BOTTOM_RIGHT,
            verticalOffsetDp = 64
        )
        database.getFloatingButtonSettingsDao().upsert(inputChangedSettings)
        val inputTheme: Theme = repository.themes.first().single { theme -> theme.name == TEST_THEME_NAME }

        repository.applyTheme(snapshot = inputTheme.snapshot)

        assertEquals(inputChangedSettings, database.getFloatingButtonSettingsDao().getRow())
    }

    @Test
    fun `a failing write leaves the Appearance, Settings and Header rows unchanged`() = databaseTest {
        val inputAppearance: AppearanceSettings = AppearanceSettings(themeMode = ThemeMode.LIGHT, textSize = TextSize(115))
        val inputSettings: Settings = Settings(iconShape = IconShape.CIRCLE)
        val inputHeader: HeaderSettings = HeaderSettings(
            clockStyle = ClockStyle.BOLD,
            timeTapTarget = TapAction.SystemDefault,
            dateTapTarget = TapAction.SystemDefault
        )
        seedThemeLook(database = database, appearance = inputAppearance, settings = inputSettings, header = inputHeader)
        val repository: IThemeRepository = createRepository()
        repository.saveTheme(name = TEST_THEME_NAME)
        val inputPreviousAppearance: AppearanceSettings = AppearanceSettings(themeMode = ThemeMode.DARK, fontId = FontId.FRAUNCES)
        val inputPreviousSettings: Settings = Settings(iconShape = IconShape.SQUARE, iconStyle = IconStyle.DOTS)
        val inputPreviousHeader: HeaderSettings = HeaderSettings(
            clockStyle = ClockStyle.COMPACT,
            alignment = HeaderAlignment.END,
            timeTapTarget = TapAction.SystemDefault,
            dateTapTarget = TapAction.SystemDefault
        )
        seedThemeLook(
            database = database,
            appearance = inputPreviousAppearance,
            settings = inputPreviousSettings,
            header = inputPreviousHeader
        )
        val inputTheme: Theme = repository.themes.first().single { theme -> theme.name == TEST_THEME_NAME }
        database.openHelper.writableDatabase.execSQL(
            "CREATE TRIGGER fail_header_write BEFORE INSERT ON ${HeaderSettings.TABLE_NAME} " +
                "BEGIN SELECT RAISE(ABORT, 'header write failed'); END"
        )

        val actualFailure: Throwable? = runCatching { repository.applyTheme(snapshot = inputTheme.snapshot) }.exceptionOrNull()

        assertNotNull(actualFailure)
        assertEquals(inputPreviousAppearance, database.getAppearanceSettingsDao().getRow())
        assertEquals(inputPreviousSettings, database.getSettingsDao().getRow())
        assertEquals(inputPreviousHeader, database.getHeaderSettingsDao().getRow())
    }

    @Test
    fun `applying emits the applied look on the live settings flows`() = databaseTest {
        val inputAppearance: AppearanceSettings = AppearanceSettings(themeMode = ThemeMode.LIGHT, textSize = TextSize(115))
        val inputSettings: Settings = Settings(iconShape = IconShape.CIRCLE, iconStyle = IconStyle.DOTS)
        val inputHeader: HeaderSettings = HeaderSettings(
            clockStyle = ClockStyle.BOLD,
            alignment = HeaderAlignment.CENTER,
            timeTapTarget = TapAction.SystemDefault,
            dateTapTarget = TapAction.SystemDefault
        )
        seedThemeLook(database = database, appearance = inputAppearance, settings = inputSettings, header = inputHeader)
        val repository: IThemeRepository = createRepository()
        repository.saveTheme(name = TEST_THEME_NAME)
        val inputLiveAppearance: AppearanceSettings = AppearanceSettings(themeMode = ThemeMode.DARK)
        val inputLiveSettings: Settings = Settings(iconShape = IconShape.SQUARE, showRail = false)
        val inputLiveHeader: HeaderSettings = HeaderSettings(
            clockStyle = ClockStyle.COMPACT,
            timeTapTarget = TapAction.SystemDefault,
            dateTapTarget = TapAction.SystemDefault
        )
        seedThemeLook(database = database, appearance = inputLiveAppearance, settings = inputLiveSettings, header = inputLiveHeader)
        val inputTheme: Theme = repository.themes.first().single { theme -> theme.name == TEST_THEME_NAME }
        val expectedAppearance: AppearanceSettings = inputAppearance
        val expectedSettings: Settings = inputSettings.copy(showRail = inputLiveSettings.showRail)
        val expectedHeader: HeaderSettings = inputHeader.copy(
            timeTapTarget = inputLiveHeader.timeTapTarget,
            dateTapTarget = inputLiveHeader.dateTapTarget
        )
        val appearanceRepository: IAppearanceSettingsRepository = createDatabaseAppearanceSettingsRepository()
        val preferencesRepository: IPreferencesRepository = createPreferencesRepository()
        val headerSettingsRepository: IWidgetSettingsRepository = IWidgetSettingsRepositoryImpl(
            headerSettingsDao = database.getHeaderSettingsDao(),
            eventSettingsDao = database.getEventSettingsDao(),
            widgetAreaSettingsDao = database.getWidgetAreaSettingsDao(),
            mediaPlayerSettingsDao = database.getMediaPlayerSettingsDao()
        )
        val actualLook: Deferred<Triple<AppearanceSettings, Settings, HeaderSettings>> = backgroundScope.async {
            combine(
                appearanceRepository.appearanceSettings,
                preferencesRepository.settings,
                headerSettingsRepository.headerSettings
            ) { appearanceEvent: AppearanceSettings, settingsEvent: Settings, headerEvent: HeaderSettings ->
                Triple(appearanceEvent, settingsEvent, headerEvent)
            }.first { look: Triple<AppearanceSettings, Settings, HeaderSettings> ->
                look.first == expectedAppearance && look.second == expectedSettings && look.third == expectedHeader
            }
        }
        runCurrent()

        repository.applyTheme(snapshot = inputTheme.snapshot)

        assertEquals(
            Triple(expectedAppearance, expectedSettings, expectedHeader),
            actualLook.await()
        )
    }

    @Test
    fun `apply then undo restores the look from before the theme was applied`() = databaseTest {
        val inputSavedAppearance: AppearanceSettings = AppearanceSettings(
            themeMode = ThemeMode.LIGHT,
            textSize = TextSize(115)
        ).withAccentColor(TEST_ACCENT_COLOR)
        seedThemeLook(database = database, appearance = inputSavedAppearance, settings = Settings(iconShape = IconShape.SQUIRCLE))
        val repository: IThemeRepository = createRepository()
        repository.saveTheme(name = TEST_THEME_NAME)
        val inputPreviousAppearance: AppearanceSettings = AppearanceSettings(
            themeMode = ThemeMode.SYSTEM,
            textSize = TextSize(90),
            fontId = FontId.FRAUNCES
        )
        val inputPreviousSettings: Settings = Settings(iconShape = IconShape.SQUARE, iconStyle = IconStyle.DOTS)
        val inputPreviousHeader: HeaderSettings = HeaderSettings(
            clockStyle = ClockStyle.COMPACT,
            alignment = HeaderAlignment.END,
            timeTapTarget = TapAction.SystemDefault,
            dateTapTarget = TapAction.SystemDefault
        )
        seedThemeLook(
            database = database,
            appearance = inputPreviousAppearance,
            settings = inputPreviousSettings,
            header = inputPreviousHeader
        )
        val inputTheme: Theme = repository.themes.first().single { theme -> theme.name == TEST_THEME_NAME }

        val actualPreviousLook: ThemeSnapshot = repository.applyTheme(snapshot = inputTheme.snapshot)

        assertEquals(inputSavedAppearance, database.getAppearanceSettingsDao().getRow())
        assertEquals(Settings(iconShape = IconShape.SQUIRCLE), database.getSettingsDao().getRow())
        assertEquals(
            HeaderSettings(
                timeTapTarget = TapAction.SystemDefault,
                dateTapTarget = TapAction.SystemDefault
            ),
            database.getHeaderSettingsDao().getRow()
        )
        repository.undoApply(previousLook = actualPreviousLook)

        assertEquals(inputPreviousAppearance, database.getAppearanceSettingsDao().getRow())
        assertEquals(inputPreviousSettings, database.getSettingsDao().getRow())
        assertEquals(inputPreviousHeader, database.getHeaderSettingsDao().getRow())
    }

    @Test
    fun `undo restores a Header that hid every part exactly`() = databaseTest {
        seedThemeLook(database = database, header = INPUT_ALL_HIDDEN_HEADER)
        val repository: IThemeRepository = createRepository()
        val inputPreviousLook: ThemeSnapshot = repository.applyTheme(snapshot = ThemeSnapshot(clockStyle = ClockStyle.STACKED))
        assertEquals(ClockStyle.STACKED, database.getHeaderSettingsDao().getRow()?.clockStyle)

        repository.undoApply(previousLook = inputPreviousLook)

        assertEquals(INPUT_ALL_HIDDEN_HEADER, database.getHeaderSettingsDao().getRow())
    }

    @Test
    fun `applying a snapshot that hides every Header part shows the date`() = databaseTest {
        seedThemeLook(database = database)
        val repository: IThemeRepository = createRepository()

        repository.applyTheme(snapshot = ThemeSnapshot(clockVisible = false, dateVisible = false))

        val actualHeader: HeaderSettings = requireNotNull(database.getHeaderSettingsDao().getRow())
        assertFalse(actualHeader.clockVisible)
        assertTrue(actualHeader.dateVisible)
    }

    @Test
    fun `marks a Theme saved from a Header that hid every part current`() = databaseTest {
        seedThemeLook(database = database, header = INPUT_ALL_HIDDEN_HEADER)
        val repository: IThemeRepository = createRepository()

        repository.saveTheme(name = TEST_THEME_NAME)

        assertTrue(repository.themes.first().single().isCurrent)
        assertEquals(INPUT_ALL_HIDDEN_HEADER, database.getHeaderSettingsDao().getRow())
    }

    @Test
    fun `reads the current look of a Header that hid every part with the date visible`() = databaseTest {
        seedThemeLook(database = database, header = INPUT_ALL_HIDDEN_HEADER)
        val repository: IThemeRepository = createRepository()

        val actualLook: ThemeSnapshot = repository.currentLook()

        assertFalse(actualLook.clockVisible)
        assertTrue(actualLook.dateVisible)
    }

    @Test
    fun `keeps the theme's Icon pack when the installed Icon packs cannot be read`() = databaseTest {
        seedThemeLook(database = database)
        val mockIconRepository: IIconRepository = createIconRepositoryMock(
            inputIcon = Icon.ApplicationIcon(packageName = TEST_ICON_PACK_PACKAGE)
        )
        coEvery { mockIconRepository.getInstalledIconPacks() } throws IllegalStateException("Cannot read packs")
        val repository: IThemeRepository = createRepository(mockIconRepository = mockIconRepository)

        repository.applyTheme(snapshot = ThemeSnapshot(iconPack = TEST_ICON_PACK_PACKAGE))

        assertEquals(TEST_ICON_PACK_PACKAGE, database.getSettingsDao().getRow()?.iconPack)
    }

    @Test
    fun `applies the System pack when the theme names an Icon pack that is not installed`() = databaseTest {
        seedThemeLook(database = database, settings = Settings(iconPack = MISSING_ICON_PACK_PACKAGE))
        val repository: IThemeRepository = createRepository(
            installedIconPacks = setOf(IconPack.SystemIconPack, createCustomIconPack())
        )
        repository.saveTheme(name = TEST_THEME_NAME)
        seedThemeLook(database = database, settings = Settings(iconPack = TEST_ICON_PACK_PACKAGE))
        val inputTheme: Theme = repository.themes.first().single { theme -> theme.name == TEST_THEME_NAME }

        repository.applyTheme(snapshot = inputTheme.snapshot)

        assertNull(database.getSettingsDao().getRow()?.iconPack)
        assertTrue(repository.themes.first().single { theme -> theme.name == TEST_THEME_NAME }.isCurrent)
    }

    @Test
    fun `keeps an installed Icon pack when applying its theme`() = databaseTest {
        seedThemeLook(database = database, settings = Settings(iconPack = TEST_ICON_PACK_PACKAGE))
        val repository: IThemeRepository = createRepository(
            installedIconPacks = setOf(IconPack.SystemIconPack, createCustomIconPack())
        )
        repository.saveTheme(name = TEST_THEME_NAME)
        seedThemeLook(database = database, settings = Settings())
        val inputTheme: Theme = repository.themes.first().single { theme -> theme.name == TEST_THEME_NAME }

        repository.applyTheme(snapshot = inputTheme.snapshot)

        assertEquals(TEST_ICON_PACK_PACKAGE, database.getSettingsDao().getRow()?.iconPack)
    }

    @Test
    fun `applies the system font when the theme names a font that is not stored`() = databaseTest {
        seedThemeLook(
            database = database,
            appearance = AppearanceSettings(
                fontId = TEST_IMPORTED_FONT_ID,
                twoFontMode = true,
                decorativeFontId = FontId.SPACE_GROTESK
            )
        )
        val repository: IThemeRepository = createRepository()
        repository.saveTheme(name = TEST_THEME_NAME)
        seedThemeLook(database = database, appearance = AppearanceSettings(fontId = FontId.FRAUNCES))
        val inputTheme: Theme = repository.themes.first().single { theme -> theme.name == TEST_THEME_NAME }

        repository.applyTheme(snapshot = inputTheme.snapshot)

        val actualAppearance: AppearanceSettings = requireNotNull(database.getAppearanceSettingsDao().getRow())
        assertEquals(FontId.SYSTEM, actualAppearance.fontId)
        assertEquals(FontId.SPACE_GROTESK, actualAppearance.decorativeFontId)
        assertTrue(repository.themes.first().single { theme -> theme.name == TEST_THEME_NAME }.isCurrent)
    }

    @Test
    fun `keeps a stored Imported font when applying its theme`() = databaseTest {
        val actualWrite: FontWriteResult = importedFontStore.write(
            fileName = TEST_IMPORTED_FONT_ID.value,
            source = TEST_FONT_BYTES.inputStream(),
            maxBytes = TEST_FONT_MAX_BYTES
        )
        assertTrue(actualWrite is FontWriteResult.Written)
        seedThemeLook(database = database, appearance = AppearanceSettings(fontId = TEST_IMPORTED_FONT_ID))
        val repository: IThemeRepository = createRepository()
        repository.saveTheme(name = TEST_THEME_NAME)
        seedThemeLook(database = database, appearance = AppearanceSettings(fontId = FontId.SYSTEM))
        val inputTheme: Theme = repository.themes.first().single { theme -> theme.name == TEST_THEME_NAME }

        repository.applyTheme(snapshot = inputTheme.snapshot)

        assertEquals(TEST_IMPORTED_FONT_ID, database.getAppearanceSettingsDao().getRow()?.fontId)
    }

    @Test
    fun `applies the system font when the stored Imported font file is corrupt`() = databaseTest {
        privateFontDirectory(context = context).mkdirs()
        createTestFontFile(
            directory = privateFontDirectory(context = context),
            fileName = TEST_IMPORTED_FONT_ID.value,
            bytes = TEST_CORRUPT_FONT_BYTES
        )
        seedThemeLook(database = database, appearance = AppearanceSettings(fontId = TEST_IMPORTED_FONT_ID))
        val repository: IThemeRepository = createRepository()
        repository.saveTheme(name = TEST_THEME_NAME)
        seedThemeLook(database = database, appearance = AppearanceSettings(fontId = FontId.FRAUNCES))
        val inputTheme: Theme = repository.themes.first().single { theme -> theme.name == TEST_THEME_NAME }

        repository.applyTheme(snapshot = inputTheme.snapshot)

        assertEquals(FontId.SYSTEM, database.getAppearanceSettingsDao().getRow()?.fontId)
    }

    @Test
    fun `keeps an installed Icon pack when applying before the Icon packs flow loads`() = databaseTest {
        seedThemeLook(database = database, settings = Settings(iconPack = TEST_ICON_PACK_PACKAGE))
        val installedIconPacks: Set<IconPack> = setOf(IconPack.SystemIconPack, createCustomIconPack())
        val repository: IThemeRepository = createRepository(
            installedIconPacks = installedIconPacks,
            iconPacks = MutableStateFlow(setOf(IconPack.SystemIconPack))
        )
        repository.saveTheme(name = TEST_THEME_NAME)
        seedThemeLook(database = database, settings = Settings())
        val inputTheme: Theme = repository.themes.first().single { theme -> theme.name == TEST_THEME_NAME }

        repository.applyTheme(snapshot = inputTheme.snapshot)

        assertEquals(TEST_ICON_PACK_PACKAGE, database.getSettingsDao().getRow()?.iconPack)
        assertTrue(repository.themes.first().single { theme -> theme.name == TEST_THEME_NAME }.isCurrent)
    }

    @Test
    fun `does not mark a Theme current from Icon packs before the packs flow loads`() = databaseTest {
        seedThemeLook(database = database, settings = Settings(iconPack = TEST_ICON_PACK_PACKAGE))
        val installedIconPacks: Set<IconPack> = setOf(IconPack.SystemIconPack, createCustomIconPack())
        val repository: IThemeRepository = createRepository(
            installedIconPacks = installedIconPacks,
            iconPacks = MutableStateFlow(setOf(IconPack.SystemIconPack))
        )
        repository.saveTheme(name = TEST_THEME_NAME)
        database.getThemeDao().insert(
            record = ThemeRecord(
                name = TEST_OTHER_THEME_NAME,
                snapshot = ThemeSnapshot(iconPack = MISSING_ICON_PACK_PACKAGE).toJson()
            )
        )

        val actualThemes: List<Theme> = repository.themes.first()

        assertEquals(
            listOf(TEST_THEME_NAME to true, TEST_OTHER_THEME_NAME to false),
            actualThemes.map { theme -> theme.name to theme.isCurrent }
        )
    }

    @Test
    fun `stores no fixed Accent colour for a Material You theme and applies Material You`() = databaseTest {
        seedThemeLook(database = database, appearance = AppearanceSettings().withAccentColor(AccentColor.MaterialYou))
        val repository: IThemeRepository = createRepository()
        repository.saveTheme(name = TEST_THEME_NAME)
        val actualRecord: ThemeRecord = database.getThemeDao().getAll().single()
        val actualSnapshot: JSONObject = JSONObject(actualRecord.snapshot)
        assertEquals(1, actualSnapshot.getInt("version"))
        assertFalse(actualSnapshot.has("accent_color"))
        seedThemeLook(database = database, appearance = AppearanceSettings().withAccentColor(TEST_ACCENT_COLOR))
        val inputTheme: Theme = repository.themes.first().single { theme -> theme.name == TEST_THEME_NAME }

        repository.applyTheme(snapshot = inputTheme.snapshot)

        val actualAppearance: AppearanceSettings = requireNotNull(database.getAppearanceSettingsDao().getRow())
        assertEquals(AccentColor.MaterialYou, actualAppearance.accentColor)
        assertNull(actualAppearance.storedAccentColor)
    }

    @Test
    fun `reads a snapshot with a missing version, ignoring unknown fields and defaulting missing fields`() = databaseTest {
        val inputThemeDao: ThemeDao = database.getThemeDao()
        val inputSnapshot: String = """{"unknown_field":true,"theme_mode":"LIGHT","text_size":115}"""
        val inputId: Long = inputThemeDao.insert(record = ThemeRecord(name = TEST_THEME_NAME, snapshot = inputSnapshot))
        val repository: IThemeRepository = createRepository()

        val actualThemes: List<Theme> = repository.themes.first()

        assertEquals(
            listOf(
                Theme(
                    id = inputId,
                    name = TEST_THEME_NAME,
                    snapshot = ThemeSnapshot(themeMode = ThemeMode.LIGHT, textSize = TextSize(115)),
                    isCurrent = false
                )
            ),
            actualThemes
        )
    }

    @Test
    fun `reads a newer snapshot leniently, ignoring unknown fields and defaulting missing fields`() = databaseTest {
        val inputSnapshot: String =
            """{"version":2,"unknown_field":{"nested":true},"theme_mode":"LIGHT","text_size":115}"""
        val inputId: Long = database.getThemeDao().insert(
            record = ThemeRecord(name = TEST_THEME_NAME, snapshot = inputSnapshot)
        )
        val repository: IThemeRepository = createRepository()

        val actualTheme: Theme = repository.themes.first().single { theme -> theme.id == inputId }

        assertEquals(
            ThemeSnapshot(themeMode = ThemeMode.LIGHT, textSize = TextSize(115)),
            actualTheme.snapshot
        )
    }

    @Test
    fun `marks the current theme first and marks none current when nothing matches`() = databaseTest {
        val inputFirstAppearance: AppearanceSettings = AppearanceSettings(themeMode = ThemeMode.LIGHT)
        val inputSecondAppearance: AppearanceSettings = AppearanceSettings(themeMode = ThemeMode.SYSTEM)
        seedThemeLook(database = database, appearance = inputFirstAppearance, settings = Settings(iconShape = IconShape.CIRCLE))
        val repository: IThemeRepository = createRepository()
        repository.saveTheme(name = TEST_THEME_NAME)
        seedThemeLook(database = database, appearance = inputSecondAppearance, settings = Settings(iconShape = IconShape.SQUARE))
        repository.saveTheme(name = TEST_OTHER_THEME_NAME)
        seedThemeLook(database = database, appearance = inputSecondAppearance, settings = Settings(iconShape = IconShape.SQUARE))

        val actualThemes: List<Theme> = repository.themes.first()

        assertEquals(
            listOf(TEST_OTHER_THEME_NAME to true, TEST_THEME_NAME to false),
            actualThemes.map { theme -> theme.name to theme.isCurrent }
        )
        seedThemeLook(
            database = database,
            appearance = AppearanceSettings(themeMode = ThemeMode.DARK),
            settings = Settings(iconShape = IconShape.SQUIRCLE)
        )

        val actualUnmatchedThemes: List<Theme> = repository.themes.first()

        assertEquals(
            listOf(TEST_THEME_NAME to false, TEST_OTHER_THEME_NAME to false),
            actualUnmatchedThemes.map { theme -> theme.name to theme.isCurrent }
        )
    }

    @Test
    fun `keeps a Header part visible when a snapshot hides both Clock and Date without a Battery`() = databaseTest {
        val inputSnapshot: String = """{"version":1,"clock_visible":false,"date_visible":false,"clock_style":"CLASSIC"}"""
        val inputId: Long = database.getThemeDao().insert(
            record = ThemeRecord(name = TEST_THEME_NAME, snapshot = inputSnapshot)
        )
        val repository: IThemeRepository = createRepository()

        val actualSnapshot: ThemeSnapshot = repository.themes.first().single { theme -> theme.id == inputId }.snapshot

        assertEquals(ThemeSnapshot(clockVisible = false, dateVisible = true), actualSnapshot)
        val actualHeader: HeaderSettings = HeaderSettings(
            clockVisible = actualSnapshot.clockVisible,
            dateVisible = actualSnapshot.dateVisible,
            clockStyle = actualSnapshot.clockStyle,
            batteryVisibility = actualSnapshot.batteryVisibility
        )
        assertTrue(actualHeader.canSetBatteryVisibility(visibility = actualSnapshot.batteryVisibility))
    }

    @Test
    fun `does not match a Theme naming an Imported font against a system-font look before or after reading fonts`() = databaseTest {
        privateFontDirectory(context = context).mkdirs()
        createTestFontFile(
            directory = privateFontDirectory(context = context),
            fileName = TEST_IMPORTED_FONT_ID.value,
            bytes = TEST_FONT_BYTES
        )
        val inputId: Long = database.getThemeDao().insert(
            record = ThemeRecord(
                name = TEST_THEME_NAME,
                snapshot = ThemeSnapshot(fontId = TEST_IMPORTED_FONT_ID).toJson()
            )
        )
        seedThemeLook(database = database, appearance = AppearanceSettings(fontId = FontId.SYSTEM))
        val repository: IThemeRepository = createRepository(readImportedFonts = false)
        val expectedTheme: Theme = Theme(
            id = inputId,
            name = TEST_THEME_NAME,
            snapshot = ThemeSnapshot(fontId = TEST_IMPORTED_FONT_ID),
            isCurrent = false
        )

        assertEquals(listOf(expectedTheme), repository.themes.first())
        importedFontStore.refresh()
        assertEquals(listOf(TEST_IMPORTED_FONT), importedFontStore.importedFonts.value)
        assertEquals(listOf(expectedTheme), repository.themes.first())
    }

    @Test
    fun `saves the current look under the trimmed theme name`() = databaseTest {
        seedThemeLook(database = database, settings = Settings(iconShape = IconShape.CIRCLE))
        val repository: IThemeRepository = createRepository()

        repository.saveTheme(name = "  $TEST_THEME_NAME  ")

        assertEquals(listOf(TEST_THEME_NAME), database.getThemeDao().getAll().map { record -> record.name })
    }

    @Test
    fun `refuses to save a Theme with a blank name`() = databaseTest {
        seedThemeLook(database = database, settings = Settings(iconShape = IconShape.CIRCLE))
        val repository: IThemeRepository = createRepository()

        repository.saveTheme(name = "   ")

        assertEquals(emptyList<ThemeRecord>(), database.getThemeDao().getAll())
    }

    @Test
    fun `renames a Theme keeping its snapshot and leaving the live look unchanged`() = databaseTest {
        val inputAppearance: AppearanceSettings = AppearanceSettings(themeMode = ThemeMode.LIGHT, textSize = TextSize(115))
        val inputSettings: Settings = Settings(iconShape = IconShape.CIRCLE)
        val inputHeader: HeaderSettings = HeaderSettings(clockStyle = ClockStyle.BOLD)
        seedThemeLook(database = database, appearance = inputAppearance, settings = inputSettings, header = inputHeader)
        val repository: IThemeRepository = createRepository()
        repository.saveTheme(name = TEST_THEME_NAME)
        val inputLiveAppearance: AppearanceSettings = AppearanceSettings(themeMode = ThemeMode.SYSTEM)
        val inputLiveSettings: Settings = Settings(iconShape = IconShape.SQUARE, showRail = false)
        val inputLiveHeader: HeaderSettings = HeaderSettings(
            clockStyle = ClockStyle.COMPACT,
            timeTapTarget = TapAction.SystemDefault,
            dateTapTarget = TapAction.SystemDefault
        )
        seedThemeLook(database = database, appearance = inputLiveAppearance, settings = inputLiveSettings, header = inputLiveHeader)
        val inputTheme: Theme = repository.themes.first().single()

        repository.renameTheme(theme = inputTheme, name = "  $INPUT_RENAMED_THEME_NAME  ")

        assertEquals(listOf(inputTheme.copy(name = INPUT_RENAMED_THEME_NAME)), repository.themes.first())
        assertEquals(inputLiveAppearance, database.getAppearanceSettingsDao().getRow())
        assertEquals(inputLiveSettings, database.getSettingsDao().getRow())
        assertEquals(inputLiveHeader, database.getHeaderSettingsDao().getRow())
    }

    @Test
    fun `refuses to rename a Theme to a blank name`() = databaseTest {
        seedThemeLook(database = database, settings = Settings(iconShape = IconShape.CIRCLE))
        val repository: IThemeRepository = createRepository()
        repository.saveTheme(name = TEST_THEME_NAME)
        val inputTheme: Theme = repository.themes.first().single()

        repository.renameTheme(theme = inputTheme, name = "   ")

        assertEquals(listOf(inputTheme), repository.themes.first())
    }

    @Test
    fun `duplicates a Theme as an independent Theme with a distinguishable name`() = databaseTest {
        seedThemeLook(database = database, settings = Settings(iconShape = IconShape.CIRCLE))
        val repository: IThemeRepository = createRepository()
        repository.saveTheme(name = TEST_THEME_NAME)
        val inputLiveAppearance: AppearanceSettings = AppearanceSettings(themeMode = ThemeMode.LIGHT)
        seedThemeLook(database = database, appearance = inputLiveAppearance)
        val inputTheme: Theme = repository.themes.first().single()

        repository.duplicateTheme(theme = inputTheme, formatDuplicateName = ::formatDuplicateThemeName)

        val actualThemes: List<Theme> = repository.themes.first()
        assertEquals(
            listOf(TEST_THEME_NAME, EXPECTED_DUPLICATE_THEME_NAME),
            actualThemes.map { theme -> theme.name }
        )
        assertTrue(actualThemes[0].id != actualThemes[1].id)
        assertEquals(inputTheme.snapshot, actualThemes[0].snapshot)
        assertEquals(inputTheme.snapshot, actualThemes[1].snapshot)
        assertEquals(inputLiveAppearance, database.getAppearanceSettingsDao().getRow())
    }

    @Test
    fun `gives each duplicate a name different from every saved Theme`() = databaseTest {
        seedThemeLook(database = database, settings = Settings(iconShape = IconShape.CIRCLE))
        val repository: IThemeRepository = createRepository()
        repository.saveTheme(name = TEST_THEME_NAME)
        val inputTheme: Theme = repository.themes.first().single()

        repository.duplicateTheme(theme = inputTheme, formatDuplicateName = ::formatDuplicateThemeName)
        repository.duplicateTheme(theme = inputTheme, formatDuplicateName = ::formatDuplicateThemeName)

        assertEquals(
            listOf(TEST_THEME_NAME, EXPECTED_DUPLICATE_THEME_NAME, EXPECTED_SECOND_DUPLICATE_THEME_NAME),
            repository.themes.first().map { theme -> theme.name }
        )
    }

    @Test
    fun `skips duplicate names already saved`() = databaseTest {
        seedThemeLook(database = database, settings = Settings(iconShape = IconShape.CIRCLE))
        val repository: IThemeRepository = createRepository()
        repository.saveTheme(name = TEST_THEME_NAME)
        repository.saveTheme(name = EXPECTED_DUPLICATE_THEME_NAME)
        repository.saveTheme(name = EXPECTED_SECOND_DUPLICATE_THEME_NAME)
        val inputTheme: Theme = repository.themes.first().single { theme -> theme.name == TEST_THEME_NAME }

        repository.duplicateTheme(theme = inputTheme, formatDuplicateName = ::formatDuplicateThemeName)

        assertEquals(
            listOf(
                TEST_THEME_NAME,
                EXPECTED_DUPLICATE_THEME_NAME,
                EXPECTED_SECOND_DUPLICATE_THEME_NAME,
                EXPECTED_THIRD_DUPLICATE_THEME_NAME
            ),
            repository.themes.first().map { theme -> theme.name }
        )
    }

    @Test
    fun `shortens the source name to keep a duplicate within the name limit`() = databaseTest {
        val inputSourceName: String = "W".repeat(MAX_LAUNCHABLE_NAME_LENGTH)
        val inputSecondCopySuffix: String = "$TEST_DUPLICATE_THEME_SUFFIX 2"
        val expectedCopyName: String =
            "W".repeat(MAX_LAUNCHABLE_NAME_LENGTH - TEST_DUPLICATE_THEME_SUFFIX.length) + TEST_DUPLICATE_THEME_SUFFIX
        val expectedSecondCopyName: String =
            "W".repeat(MAX_LAUNCHABLE_NAME_LENGTH - inputSecondCopySuffix.length) + inputSecondCopySuffix
        seedThemeLook(database = database, settings = Settings(iconShape = IconShape.CIRCLE))
        val repository: IThemeRepository = createRepository()
        repository.saveTheme(name = inputSourceName)
        repository.saveTheme(name = expectedCopyName)
        val inputTheme: Theme = repository.themes.first().single { theme -> theme.name == inputSourceName }

        repository.duplicateTheme(theme = inputTheme, formatDuplicateName = ::formatDuplicateThemeName)

        val actualNames: List<String> = repository.themes.first().map { theme -> theme.name }
        assertEquals(listOf(inputSourceName, expectedCopyName, expectedSecondCopyName), actualNames)
        assertTrue(actualNames.all { name -> name.length <= MAX_LAUNCHABLE_NAME_LENGTH })
    }

    @Test
    fun `trims the shortened source name end when the cut lands after a space`() = databaseTest {
        val inputPrefix: String = "L".repeat(MAX_LAUNCHABLE_NAME_LENGTH - TEST_DUPLICATE_THEME_SUFFIX.length - 1)
        val inputSourceName: String =
            inputPrefix + " " + "L".repeat(MAX_LAUNCHABLE_NAME_LENGTH - inputPrefix.length - 1)
        val expectedName: String = inputPrefix + TEST_DUPLICATE_THEME_SUFFIX
        seedThemeLook(database = database, settings = Settings(iconShape = IconShape.CIRCLE))
        val repository: IThemeRepository = createRepository()
        repository.saveTheme(name = inputSourceName)
        val inputTheme: Theme = repository.themes.first().single()

        repository.duplicateTheme(theme = inputTheme, formatDuplicateName = ::formatDuplicateThemeName)

        val actualNames: List<String> = repository.themes.first().map { theme -> theme.name }
        assertTrue(expectedName in actualNames)
        assertFalse("$inputPrefix  copy" in actualNames)
    }

    @Test
    fun `leaves an unshortened source name untouched when naming a duplicate`() = databaseTest {
        val inputSourceName: String = "$TEST_THEME_NAME "
        seedThemeLook(database = database, settings = Settings(iconShape = IconShape.CIRCLE))
        val repository: IThemeRepository = createRepository()
        database.getThemeDao().insert(record = ThemeRecord(name = inputSourceName, snapshot = ThemeSnapshot().toJson()))
        val inputTheme: Theme = repository.themes.first().single { theme -> theme.name == inputSourceName }

        repository.duplicateTheme(theme = inputTheme, formatDuplicateName = ::formatDuplicateThemeName)

        val actualNames: List<String> = repository.themes.first().map { theme -> theme.name }
        assertTrue("$inputSourceName$TEST_DUPLICATE_THEME_SUFFIX" in actualNames)
    }

    @Test
    fun `does not split a surrogate pair when shortening a duplicate name`() = databaseTest {
        val inputEmoji: String = "\uD83D\uDE00"
        val inputPrefix: String = "W".repeat(MAX_LAUNCHABLE_NAME_LENGTH - TEST_DUPLICATE_THEME_SUFFIX.length - 1)
        val inputSourceName: String =
            inputPrefix + inputEmoji + "W".repeat(MAX_LAUNCHABLE_NAME_LENGTH - inputPrefix.length - inputEmoji.length)
        val expectedName: String = inputPrefix + TEST_DUPLICATE_THEME_SUFFIX
        seedThemeLook(database = database, settings = Settings(iconShape = IconShape.CIRCLE))
        val repository: IThemeRepository = createRepository()
        repository.saveTheme(name = inputSourceName)
        val inputTheme: Theme = repository.themes.first().single()

        repository.duplicateTheme(theme = inputTheme, formatDuplicateName = ::formatDuplicateThemeName)

        assertEquals(expectedName, repository.themes.first().single { theme -> theme.id != inputTheme.id }.name)
    }

    @Test
    fun `a duplicate stays unchanged when the original is renamed or deleted`() = databaseTest {
        seedThemeLook(database = database, settings = Settings(iconShape = IconShape.CIRCLE))
        val repository: IThemeRepository = createRepository()
        repository.saveTheme(name = TEST_THEME_NAME)
        val inputTheme: Theme = repository.themes.first().single()
        repository.duplicateTheme(theme = inputTheme, formatDuplicateName = ::formatDuplicateThemeName)
        val inputDuplicate: Theme = repository.themes.first().single { theme -> theme.name == EXPECTED_DUPLICATE_THEME_NAME }

        repository.renameTheme(theme = inputTheme, name = INPUT_RENAMED_THEME_NAME)

        assertEquals(inputDuplicate, repository.themes.first().single { theme -> theme.id == inputDuplicate.id })
        repository.deleteTheme(theme = inputTheme)
        assertEquals(listOf(inputDuplicate), repository.themes.first())
    }

    @Test
    fun `logs and inserts nothing when the duplicated Theme is gone`() = databaseTest {
        seedThemeLook(database = database, settings = Settings(iconShape = IconShape.CIRCLE))
        val repository: IThemeRepository = createRepository()
        repository.saveTheme(name = TEST_THEME_NAME)
        val inputRecordsBefore: List<ThemeRecord> = database.getThemeDao().getAll()
        val inputMissingTheme: Theme = Theme(
            id = MISSING_THEME_ID,
            name = TEST_OTHER_THEME_NAME,
            snapshot = ThemeSnapshot(),
            isCurrent = false
        )
        val logRecorder: TimberLogRecorder = TimberLogRecorder()

        logRecorder.recordSuspending {
            repository.duplicateTheme(theme = inputMissingTheme, formatDuplicateName = ::formatDuplicateThemeName)
        }

        assertEquals(inputRecordsBefore, database.getThemeDao().getAll())
        logRecorder.assertLogged("Could not find the Theme $MISSING_THEME_ID")
    }

    @Test
    fun `logs no Theme name when a duplicate cannot be named`() = databaseTest {
        val repository: IThemeRepository = createRepository()
        repository.saveTheme(name = TEST_THEME_NAME)
        val inputTheme: Theme = repository.themes.first().single()
        val logRecorder: TimberLogRecorder = TimberLogRecorder()

        logRecorder.recordSuspending {
            repository.duplicateTheme(theme = inputTheme, formatDuplicateName = { _: String, _: Int -> "" })
        }

        assertEquals(listOf(TEST_THEME_NAME), database.getThemeDao().getAll().map { record -> record.name })
        logRecorder.assertLogged("Could not name a duplicate")
        logRecorder.assertNotLogged(TEST_THEME_NAME)
    }

    @Test
    fun `updating a missing Theme fails without reading every Theme`() = databaseTest {
        val mockThemeDao: ThemeDao = spyk(database.getThemeDao())
        val repository: IThemeRepository = createRepository(themeDao = mockThemeDao)

        val actualUpdated: Boolean = repository.updateTheme(
            themeId = MISSING_THEME_ID,
            snapshot = ThemeSnapshot(),
            wallpaper = ThemeWallpaperChange.Keep
        )

        assertFalse(actualUpdated)
        coVerify(exactly = 0) { mockThemeDao.getAll() }
    }

    @Test
    fun `deleting the current Theme leaves the live look unchanged`() = databaseTest {
        val inputAppearance: AppearanceSettings = AppearanceSettings(themeMode = ThemeMode.LIGHT, textSize = TextSize(115))
        val inputSettings: Settings = Settings(iconShape = IconShape.CIRCLE, iconStyle = IconStyle.DOTS)
        val inputHeader: HeaderSettings = HeaderSettings(
            clockStyle = ClockStyle.BOLD,
            alignment = HeaderAlignment.CENTER,
            timeTapTarget = TapAction.SystemDefault,
            dateTapTarget = TapAction.SystemDefault
        )
        seedThemeLook(database = database, appearance = inputAppearance, settings = inputSettings, header = inputHeader)
        val repository: IThemeRepository = createRepository()
        repository.saveTheme(name = TEST_THEME_NAME)
        val inputTheme: Theme = repository.themes.first().single()
        assertTrue(inputTheme.isCurrent)

        repository.deleteTheme(theme = inputTheme)

        assertEquals(emptyList<Theme>(), repository.themes.first())
        assertEquals(inputAppearance, database.getAppearanceSettingsDao().getRow())
        assertEquals(inputSettings, database.getSettingsDao().getRow())
        assertEquals(inputHeader, database.getHeaderSettingsDao().getRow())
    }

    @Test
    fun `deletes only the chosen Theme`() = databaseTest {
        seedThemeLook(database = database, settings = Settings(iconShape = IconShape.CIRCLE))
        val repository: IThemeRepository = createRepository()
        repository.saveTheme(name = TEST_THEME_NAME)
        seedThemeLook(database = database, settings = Settings(iconShape = IconShape.SQUARE))
        repository.saveTheme(name = TEST_OTHER_THEME_NAME)
        val actualThemes: List<Theme> = repository.themes.first()
        val inputFirstTheme: Theme = actualThemes.single { theme -> theme.name == TEST_THEME_NAME }
        val inputSecondTheme: Theme = actualThemes.single { theme -> theme.name == TEST_OTHER_THEME_NAME }
        assertTrue(inputSecondTheme.isCurrent)

        repository.deleteTheme(theme = inputFirstTheme)

        assertEquals(listOf(inputSecondTheme), repository.themes.first())
    }

    @Test
    fun `reads the current look as a snapshot`() = databaseTest {
        val inputAppearance: AppearanceSettings = AppearanceSettings(
            themeMode = ThemeMode.LIGHT,
            textColor = TextColor.WHITE,
            textSize = TextSize(115),
            iconSize = IconSize.LARGE,
            hideStatusBar = true,
            dimLevel = DimLevel(30),
            fontId = FontId.FRAUNCES,
            twoFontMode = true,
            decorativeFontId = FontId.SPACE_GROTESK
        ).withAccentColor(AccentColor.Custom(argb = 0xFF2196F3.toInt()))
        val inputSettings: Settings = Settings(
            iconPack = TEST_ICON_PACK_PACKAGE,
            iconShape = IconShape.SQUIRCLE,
            reshapeOldIcons = false,
            iconStyle = IconStyle.DOTS,
            dotColor = DotColor.ACCENT,
            autoFill = true
        )
        val inputHeader: HeaderSettings = HeaderSettings(
            clockVisible = false,
            dateVisible = true,
            clockStyle = ClockStyle.STACKED,
            timeFormat = TimeFormat.H24,
            showAmPm = true,
            dateFormat = DateFormatPreset.DAY_AND_MONTH,
            alignment = HeaderAlignment.CENTER,
            size = HeaderSize.LARGE,
            batteryVisibility = BatteryVisibility.ALWAYS
        )
        seedThemeLook(database = database, appearance = inputAppearance, settings = inputSettings, header = inputHeader)
        val repository: IThemeRepository = createRepository()

        val actualSnapshot: ThemeSnapshot = repository.currentLook()

        assertEquals(
            ThemeSnapshot(
                themeMode = ThemeMode.LIGHT,
                accentColor = AccentColor.Custom(argb = 0xFF2196F3.toInt()),
                textColor = TextColor.WHITE,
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
            ),
            actualSnapshot
        )
    }

    @Test
    fun `saves a snapshot under the trimmed theme name without changing the live look`() = databaseTest {
        val inputLiveAppearance: AppearanceSettings = AppearanceSettings(themeMode = ThemeMode.DARK, textSize = TextSize(100))
        val inputLiveSettings: Settings = Settings(iconShape = IconShape.CIRCLE)
        val inputLiveHeader: HeaderSettings = HeaderSettings(
            clockStyle = ClockStyle.BOLD,
            timeTapTarget = TapAction.SystemDefault,
            dateTapTarget = TapAction.SystemDefault
        )
        seedThemeLook(database = database, appearance = inputLiveAppearance, settings = inputLiveSettings, header = inputLiveHeader)
        val inputSnapshot: ThemeSnapshot = ThemeSnapshot(
            themeMode = ThemeMode.LIGHT,
            accentColor = AccentColor.Custom(argb = 0xFFE91E63.toInt()),
            textColor = TextColor.BLACK,
            textSize = TextSize(120),
            fontId = FontId.SPACE_GROTESK,
            twoFontMode = true,
            decorativeFontId = FontId.FRAUNCES,
            iconSize = IconSize.EXTRA_LARGE,
            hideStatusBar = true,
            dimLevel = DimLevel(45),
            iconPack = TEST_ICON_PACK_PACKAGE,
            iconShape = IconShape.ROUNDED_SQUARE,
            reshapeOldIcons = false,
            iconStyle = IconStyle.DOTS,
            dotColor = DotColor.ACCENT,
            autoFill = true,
            clockVisible = false,
            dateVisible = true,
            clockStyle = ClockStyle.COMPACT,
            timeFormat = TimeFormat.H12,
            showAmPm = true,
            dateFormat = DateFormatPreset.NUMERIC,
            alignment = HeaderAlignment.END,
            headerSize = HeaderSize.SMALL,
            batteryVisibility = BatteryVisibility.CHARGING_OR_LOW
        )
        val repository: IThemeRepository = createRepository()

        repository.saveTheme(name = "  $TEST_THEME_NAME  ", snapshot = inputSnapshot, wallpaperSource = null)

        val actualRecords: List<ThemeRecord> = database.getThemeDao().getAll()
        assertEquals(listOf(TEST_THEME_NAME), actualRecords.map { record -> record.name })
        assertEquals(inputSnapshot, parseThemeSnapshot(json = actualRecords.single().snapshot))
        assertEquals(inputLiveAppearance, database.getAppearanceSettingsDao().getRow())
        assertEquals(inputLiveSettings, database.getSettingsDao().getRow())
        assertEquals(inputLiveHeader, database.getHeaderSettingsDao().getRow())
    }

    @Test
    fun `refuses to save a snapshot with a blank name`() = databaseTest {
        val repository: IThemeRepository = createRepository()

        repository.saveTheme(name = "   ", snapshot = ThemeSnapshot(themeMode = ThemeMode.LIGHT), wallpaperSource = null)

        assertEquals(emptyList<ThemeRecord>(), database.getThemeDao().getAll())
    }

    @Test
    fun `updates a saved Theme's snapshot keeping its id and name and leaves the live look unchanged`() = databaseTest {
        seedThemeLook(database = database, settings = Settings(iconShape = IconShape.CIRCLE))
        val repository: IThemeRepository = createRepository()
        repository.saveTheme(name = TEST_THEME_NAME)
        repository.saveTheme(name = TEST_OTHER_THEME_NAME)
        val inputTheme: Theme = repository.themes.first().single { theme -> theme.name == TEST_THEME_NAME }
        val inputLiveAppearance: AppearanceSettings = AppearanceSettings(themeMode = ThemeMode.SYSTEM, textSize = TextSize(90))
        val inputLiveSettings: Settings = Settings(iconShape = IconShape.SQUARE, showRail = false)
        val inputLiveHeader: HeaderSettings = HeaderSettings(
            clockStyle = ClockStyle.COMPACT,
            alignment = HeaderAlignment.END,
            timeTapTarget = TapAction.SystemDefault,
            dateTapTarget = TapAction.SystemDefault
        )
        seedThemeLook(database = database, appearance = inputLiveAppearance, settings = inputLiveSettings, header = inputLiveHeader)
        val inputSnapshot: ThemeSnapshot = ThemeSnapshot(
            themeMode = ThemeMode.LIGHT,
            accentColor = AccentColor.Custom(argb = 0xFF009688.toInt()),
            textSize = TextSize(125),
            iconShape = IconShape.SQUIRCLE,
            clockStyle = ClockStyle.STACKED,
            timeFormat = TimeFormat.H24
        )

        repository.updateTheme(themeId = inputTheme.id, snapshot = inputSnapshot, wallpaper = ThemeWallpaperChange.Keep)

        val actualTheme: Theme = repository.themes.first().single { theme -> theme.id == inputTheme.id }
        assertEquals(inputTheme.id, actualTheme.id)
        assertEquals(TEST_THEME_NAME, actualTheme.name)
        assertEquals(inputSnapshot, actualTheme.snapshot)
        assertEquals(inputLiveAppearance, database.getAppearanceSettingsDao().getRow())
        assertEquals(inputLiveSettings, database.getSettingsDao().getRow())
        assertEquals(inputLiveHeader, database.getHeaderSettingsDao().getRow())
    }

    @Test
    fun `updating the current theme to a different snapshot stops marking it current`() = databaseTest {
        val inputAppearance: AppearanceSettings = AppearanceSettings(themeMode = ThemeMode.DARK, textSize = TextSize(100))
        val inputSettings: Settings = Settings(iconShape = IconShape.CIRCLE)
        val inputHeader: HeaderSettings = HeaderSettings(
            clockStyle = ClockStyle.BOLD,
            timeTapTarget = TapAction.SystemDefault,
            dateTapTarget = TapAction.SystemDefault
        )
        seedThemeLook(database = database, appearance = inputAppearance, settings = inputSettings, header = inputHeader)
        val repository: IThemeRepository = createRepository()
        repository.saveTheme(name = TEST_THEME_NAME)
        val inputTheme: Theme = repository.themes.first().single()
        assertTrue(inputTheme.isCurrent)
        val inputSnapshot: ThemeSnapshot = ThemeSnapshot(
            themeMode = ThemeMode.LIGHT,
            textSize = TextSize(115),
            iconShape = IconShape.SQUARE,
            clockStyle = ClockStyle.COMPACT
        )

        repository.updateTheme(themeId = inputTheme.id, snapshot = inputSnapshot, wallpaper = ThemeWallpaperChange.Keep)

        val actualThemes: List<Theme> = repository.themes.first()
        assertEquals(listOf(inputTheme.copy(snapshot = inputSnapshot, isCurrent = false)), actualThemes)
        assertEquals(inputAppearance, database.getAppearanceSettingsDao().getRow())
        assertEquals(inputSettings, database.getSettingsDao().getRow())
        assertEquals(inputHeader, database.getHeaderSettingsDao().getRow())
    }

    @Test
    fun `duplicates a ready-made Theme into a saved Theme with a unique name and leaves the live look unchanged`() = databaseTest {
        val inputLiveAppearance: AppearanceSettings = AppearanceSettings(themeMode = ThemeMode.DARK, textSize = TextSize(105))
        val inputLiveSettings: Settings = Settings(iconShape = IconShape.CIRCLE, showRail = false)
        val inputLiveHeader: HeaderSettings = HeaderSettings(
            clockStyle = ClockStyle.BOLD,
            timeTapTarget = TapAction.SystemDefault,
            dateTapTarget = TapAction.SystemDefault
        )
        seedThemeLook(
            database = database,
            appearance = inputLiveAppearance,
            settings = inputLiveSettings,
            header = inputLiveHeader
        )
        val repository: IThemeRepository = createRepository()
        repository.saveTheme(name = EXPECTED_DUPLICATE_THEME_NAME)
        val inputReadyMade: ReadyMadeTheme = ReadyMadeTheme(
            id = "sunset",
            snapshot = ThemeSnapshot(
                themeMode = ThemeMode.LIGHT,
                textSize = TextSize(120),
                iconShape = IconShape.SQUIRCLE,
                clockStyle = ClockStyle.STACKED
            ),
            isCurrent = false
        )

        val actualDuplicateId: Long? = repository.duplicateTheme(
            theme = inputReadyMade,
            sourceName = TEST_THEME_NAME,
            formatDuplicateName = ::formatDuplicateThemeName
        )

        assertNotNull(actualDuplicateId)
        val actualThemes: List<Theme> = repository.themes.first()
        assertEquals(
            listOf(EXPECTED_DUPLICATE_THEME_NAME, EXPECTED_SECOND_DUPLICATE_THEME_NAME),
            actualThemes.map { theme -> theme.name }
        )
        val actualDuplicate: Theme = actualThemes.single { theme -> theme.id == actualDuplicateId }
        assertEquals(inputReadyMade.snapshot, actualDuplicate.snapshot)
        assertEquals(inputLiveAppearance, database.getAppearanceSettingsDao().getRow())
        assertEquals(inputLiveSettings, database.getSettingsDao().getRow())
        assertEquals(inputLiveHeader, database.getHeaderSettingsDao().getRow())
    }

    @Test
    fun `imports a Theme without applying it, ignoring a blank name`() = databaseTest {
        val inputLiveAppearance: AppearanceSettings = AppearanceSettings(themeMode = ThemeMode.LIGHT)
        seedThemeLook(database = database, appearance = inputLiveAppearance)
        val repository: IThemeRepository = createRepository()
        val inputSnapshot: ThemeSnapshot = ThemeSnapshot(themeMode = ThemeMode.DARK, fontId = FontId.FRAUNCES)

        val actualBlank: ThemeImportSaveResult = repository.importTheme(
            name = "   ",
            snapshot = inputSnapshot,
            apply = false,
            wallpaperSource = null
        )
        val actualImported: ThemeImportSaveResult = repository.importTheme(
            name = "  Imported  ",
            snapshot = inputSnapshot,
            apply = false,
            wallpaperSource = null
        )

        assertEquals(ThemeImportSaveResult.BlankName, actualBlank)
        assertEquals(ThemeImportSaveResult.NotApplied, actualImported)
        val actualRow: ThemeRecord = database.getThemeDao().getAll().single()
        assertEquals("Imported", actualRow.name)
        assertEquals(inputSnapshot, parseThemeSnapshot(json = actualRow.snapshot))
        assertEquals(inputLiveAppearance, database.getAppearanceSettingsDao().getRow())
    }

    @Test
    fun `imports and applies a Theme returning the look it replaced`() = databaseTest {
        val inputLiveAppearance: AppearanceSettings = AppearanceSettings(themeMode = ThemeMode.LIGHT)
        seedThemeLook(database = database, appearance = inputLiveAppearance)
        val repository: IThemeRepository = createRepository()
        val expectedPreviousLook: ThemeSnapshot = ThemeSnapshot(themeMode = ThemeMode.LIGHT)
        val inputSnapshot: ThemeSnapshot = ThemeSnapshot(themeMode = ThemeMode.DARK, fontId = FontId.FRAUNCES)

        val actualImported: ThemeImportSaveResult = repository.importTheme(
            name = TEST_THEME_NAME,
            snapshot = inputSnapshot,
            apply = true,
            wallpaperSource = null
        )

        assertEquals(ThemeImportSaveResult.Applied(previousLook = expectedPreviousLook, wallpaper = null), actualImported)
        assertEquals(ThemeMode.DARK, database.getAppearanceSettingsDao().getRow()?.themeMode)
        assertEquals(FontId.FRAUNCES, database.getAppearanceSettingsDao().getRow()?.fontId)
        assertEquals(
            inputSnapshot,
            parseThemeSnapshot(json = database.getThemeDao().getAll().single().snapshot)
        )
    }

    @Test
    fun `saves a Theme with a wallpaper and duplicates share one file until both are deleted`() = databaseTest {
        val inputSource: File = createWallpaperImageFile(directory = context.cacheDir, width = 32, height = 32)
        val repository: IThemeRepository = createRepository()

        repository.saveTheme(name = TEST_THEME_NAME, snapshot = ThemeSnapshot(), wallpaperSource = inputSource)

        val inputTheme: Theme = repository.themes.first().single()
        val actualWallpaper: ThemeWallpaper.Stored = requireNotNull(inputTheme.wallpaper)
        val actualFile: File = requireNotNull(wallpaperStore.file(wallpaper = actualWallpaper))
        assertTrue(actualFile.isFile)
        assertEquals(listOf(actualWallpaper.fileName), privateWallpaperFiles(context = context).map { file -> file.name })
        repository.duplicateTheme(theme = inputTheme, formatDuplicateName = ::formatDuplicateThemeName)
        val actualDuplicates: List<Theme> = repository.themes.first()
        assertEquals(listOf(actualWallpaper, actualWallpaper), actualDuplicates.map { theme -> theme.wallpaper })

        repository.deleteTheme(theme = inputTheme)

        assertTrue(actualFile.isFile)
        val actualRemaining: Theme = repository.themes.first().single()
        repository.deleteTheme(theme = actualRemaining)

        assertFalse(actualFile.exists())
        assertEquals(emptyList<String>(), privateWallpaperFiles(context = context).map { file -> file.name })
    }

    @Test
    fun `replaces and removes a Theme wallpaper without deleting a file another Theme uses`() = databaseTest {
        val inputFirstSource: File = createWallpaperImageFile(directory = context.cacheDir, fileName = "first.png", width = 32, height = 32)
        val inputSecondSource: File =
            createWallpaperImageFile(directory = context.cacheDir, fileName = "second.png", width = 32, height = 32)
        val repository: IThemeRepository = createRepository()
        repository.saveTheme(name = TEST_THEME_NAME, snapshot = ThemeSnapshot(), wallpaperSource = inputFirstSource)
        val inputTheme: Theme = repository.themes.first().single()
        val inputSharedWallpaper: ThemeWallpaper.Stored = requireNotNull(inputTheme.wallpaper)
        val inputSharedFile: File = requireNotNull(wallpaperStore.file(inputSharedWallpaper))
        repository.duplicateTheme(theme = inputTheme, formatDuplicateName = ::formatDuplicateThemeName)
        val inputDuplicate: Theme = repository.themes.first().single { theme -> theme.id != inputTheme.id }

        repository.updateTheme(
            themeId = inputTheme.id,
            snapshot = ThemeSnapshot(themeMode = ThemeMode.LIGHT),
            wallpaper = ThemeWallpaperChange.New(inputSecondSource)
        )

        val actualReplacedTheme: Theme = repository.themes.first().single { theme -> theme.id == inputTheme.id }
        val actualNewWallpaper: ThemeWallpaper.Stored = requireNotNull(actualReplacedTheme.wallpaper)
        val actualNewFile: File = requireNotNull(wallpaperStore.file(actualNewWallpaper))
        assertNotEquals(inputSharedWallpaper, actualNewWallpaper)
        assertTrue(actualNewFile.isFile)
        assertTrue(inputSharedFile.isFile)
        repository.updateTheme(themeId = inputTheme.id, snapshot = actualReplacedTheme.snapshot, wallpaper = ThemeWallpaperChange.Remove)

        assertFalse(actualNewFile.exists())
        assertTrue(inputSharedFile.isFile)
        assertNull(repository.themes.first().single { theme -> theme.id == inputTheme.id }.wallpaper)
        repository.deleteTheme(theme = inputDuplicate)

        assertFalse(inputSharedFile.exists())
    }

    @Test
    fun `keeps the old wallpaper and row when storing a replacement fails halfway`() = databaseTest {
        val inputSource: File = createWallpaperImageFile(directory = context.cacheDir, fileName = "first.png", width = 32, height = 32)
        val inputReplacement: File =
            createWallpaperImageFile(directory = context.cacheDir, fileName = "replacement.png", width = 32, height = 32)
        val repository: IThemeRepository = createRepository()
        repository.saveTheme(name = TEST_THEME_NAME, snapshot = ThemeSnapshot(), wallpaperSource = inputSource)
        val inputTheme: Theme = repository.themes.first().single()
        val inputFile: File = requireNotNull(wallpaperStore.file(requireNotNull(inputTheme.wallpaper)))
        val mockFailingStore: IThemeWallpaperStore = createThemeWallpaperStoreMock(persistFile = { null })
        val failingRepository: IThemeRepository = createRepository(store = mockFailingStore)

        val actualFailure: Throwable? = runCatching {
            failingRepository.updateTheme(
                themeId = inputTheme.id,
                snapshot = ThemeSnapshot(themeMode = ThemeMode.LIGHT),
                wallpaper = ThemeWallpaperChange.New(inputReplacement)
            )
        }.exceptionOrNull()

        assertTrue(actualFailure is IOException)
        val actualTheme: Theme = repository.themes.first().single()
        assertEquals(inputTheme.snapshot, actualTheme.snapshot)
        assertEquals(inputTheme.wallpaper, actualTheme.wallpaper)
        assertTrue(inputFile.isFile)
    }

    @Test
    fun `prunes an unreferenced wallpaper file when saving a Theme without one`() = databaseTest {
        val inputStrayFile: File = File(privateWallpaperDirectory(context = context).apply { mkdirs() }, "stray.jpg").apply {
            writeBytes(byteArrayOf(1))
        }
        val inputSource: File = createWallpaperImageFile(directory = context.cacheDir, width = 32, height = 32)
        val repository: IThemeRepository = createRepository()
        repository.saveTheme(name = TEST_THEME_NAME, snapshot = ThemeSnapshot(), wallpaperSource = inputSource)
        val inputReferencedFile: File = requireNotNull(wallpaperStore.file(requireNotNull(repository.themes.first().single().wallpaper)))

        repository.saveTheme(name = TEST_OTHER_THEME_NAME)

        assertFalse(inputStrayFile.exists())
        assertTrue(inputReferencedFile.isFile)
    }

    @Test
    fun `duplicating before deleting keeps the duplicate and its wallpaper file`() = databaseTest {
        val inputSource: File = createWallpaperImageFile(directory = context.cacheDir, width = 32, height = 32)
        val repository: IThemeRepository = createRepository()
        repository.saveTheme(name = TEST_THEME_NAME, snapshot = ThemeSnapshot(), wallpaperSource = inputSource)
        val inputTheme: Theme = repository.themes.first().single()
        val inputFile: File = requireNotNull(wallpaperStore.file(requireNotNull(inputTheme.wallpaper)))

        val actualDuplicate: Deferred<Unit> =
            async { repository.duplicateTheme(theme = inputTheme, formatDuplicateName = ::formatDuplicateThemeName) }
        val actualDelete: Deferred<Unit> = async { repository.deleteTheme(theme = inputTheme) }
        actualDuplicate.await()
        actualDelete.await()

        val actualRecords: List<ThemeRecord> = database.getThemeDao().getAll()
        assertEquals(1, actualRecords.size)
        assertEquals(EXPECTED_DUPLICATE_THEME_NAME, actualRecords.single().name)
        assertEquals(inputTheme.wallpaper?.fileName, actualRecords.single().wallpaperFileName)
        assertTrue(inputFile.isFile)
    }

    @Test
    fun `deleting before duplicating leaves no Theme and removes its wallpaper file`() = databaseTest {
        val inputSource: File = createWallpaperImageFile(directory = context.cacheDir, width = 32, height = 32)
        val repository: IThemeRepository = createRepository()
        repository.saveTheme(name = TEST_THEME_NAME, snapshot = ThemeSnapshot(), wallpaperSource = inputSource)
        val inputTheme: Theme = repository.themes.first().single()
        val inputFile: File = requireNotNull(wallpaperStore.file(requireNotNull(inputTheme.wallpaper)))

        val actualDelete: Deferred<Unit> = async { repository.deleteTheme(theme = inputTheme) }
        val actualDuplicate: Deferred<Unit> =
            async { repository.duplicateTheme(theme = inputTheme, formatDuplicateName = ::formatDuplicateThemeName) }
        actualDelete.await()
        actualDuplicate.await()

        assertEquals(emptyList<ThemeRecord>(), database.getThemeDao().getAll())
        assertFalse(inputFile.exists())
    }

    @Test
    fun `keeps a saved Theme wallpaper when cancelled as the insert commits`() = databaseTest {
        val inputSource: File = createWallpaperImageFile(directory = context.cacheDir, width = 32, height = 32)
        val inputJob: CompletableDeferred<Job> = CompletableDeferred()
        val mockThemeDao: ThemeDao = spyk(database.getThemeDao())
        coEvery { mockThemeDao.insert(any()) } coAnswers {
            val actualId: Long = database.getThemeDao().insert(record = firstArg())
            inputJob.await().cancel()
            currentCoroutineContext().ensureActive()
            actualId
        }
        val repository: IThemeRepository = createRepository(themeDao = mockThemeDao)
        val actualJob: Job = launch(start = CoroutineStart.UNDISPATCHED) {
            inputJob.complete(currentCoroutineContext()[Job]!!)
            repository.saveTheme(name = TEST_THEME_NAME, snapshot = ThemeSnapshot(), wallpaperSource = inputSource)
        }
        advanceUntilIdle()
        actualJob.join()

        val actualRecord: ThemeRecord = database.getThemeDao().getAll().single()
        val actualFile: File =
            requireNotNull(wallpaperStore.file(ThemeWallpaper.Stored(fileName = requireNotNull(actualRecord.wallpaperFileName))))
        assertTrue(actualFile.isFile)
    }

    @Test
    fun `keeps an updated Theme wallpaper when cancelled as the update commits`() = databaseTest {
        val inputSource: File = createWallpaperImageFile(directory = context.cacheDir, fileName = "first.png", width = 32, height = 32)
        val inputReplacement: File =
            createWallpaperImageFile(directory = context.cacheDir, fileName = "replacement.png", width = 32, height = 32)
        val repository: IThemeRepository = createRepository()
        repository.saveTheme(name = TEST_THEME_NAME, snapshot = ThemeSnapshot(), wallpaperSource = inputSource)
        val inputTheme: Theme = repository.themes.first().single()
        val inputJob: CompletableDeferred<Job> = CompletableDeferred()
        val mockThemeDao: ThemeDao = spyk(database.getThemeDao())
        coEvery { mockThemeDao.update(any(), any(), any()) } coAnswers {
            database.getThemeDao().update(id = firstArg(), snapshot = secondArg(), wallpaperFileName = thirdArg())
            inputJob.await().cancel()
            currentCoroutineContext().ensureActive()
        }
        val updateRepository: IThemeRepository = createRepository(themeDao = mockThemeDao)
        val actualJob: Job = launch(start = CoroutineStart.UNDISPATCHED) {
            inputJob.complete(currentCoroutineContext()[Job]!!)
            updateRepository.updateTheme(
                themeId = inputTheme.id,
                snapshot = ThemeSnapshot(themeMode = ThemeMode.LIGHT),
                wallpaper = ThemeWallpaperChange.New(inputReplacement)
            )
        }
        advanceUntilIdle()
        actualJob.join()

        val actualRecord: ThemeRecord = database.getThemeDao().getAll().single()
        val actualFile: File =
            requireNotNull(wallpaperStore.file(ThemeWallpaper.Stored(fileName = requireNotNull(actualRecord.wallpaperFileName))))
        assertNotEquals(inputTheme.wallpaper?.fileName, actualRecord.wallpaperFileName)
        assertTrue(actualFile.isFile)
    }

    @Test
    fun `keeps an imported Theme wallpaper when pruning unreferenced files fails after commit`() = databaseTest {
        val inputSource: File = createWallpaperImageFile(directory = context.cacheDir, width = 32, height = 32)
        val mockThemeDao: ThemeDao = spyk(database.getThemeDao())
        coEvery { mockThemeDao.getAll() } throws IOException("Could not prune")
        val repository: IThemeRepository = createRepository(themeDao = mockThemeDao)

        val actualResult: Result<ThemeImportSaveResult> = runCatching {
            repository.importTheme(name = TEST_THEME_NAME, snapshot = ThemeSnapshot(), apply = false, wallpaperSource = inputSource)
        }

        assertEquals(ThemeImportSaveResult.NotApplied, actualResult.getOrNull())
        val actualRecord: ThemeRecord = database.getThemeDao().getAll().single()
        val actualFile: File =
            requireNotNull(wallpaperStore.file(ThemeWallpaper.Stored(fileName = requireNotNull(actualRecord.wallpaperFileName))))
        assertTrue(actualFile.isFile)
    }

    @Test
    fun `imports a Theme with a wallpaper file and returns the stored wallpaper when applied`() = databaseTest {
        val inputSource: File = createWallpaperImageFile(directory = context.cacheDir, width = 32, height = 32)
        seedThemeLook(database = database, appearance = AppearanceSettings(themeMode = ThemeMode.LIGHT))
        val repository: IThemeRepository = createRepository()

        val actualImported: ThemeImportSaveResult = repository.importTheme(
            name = TEST_THEME_NAME,
            snapshot = ThemeSnapshot(themeMode = ThemeMode.DARK),
            apply = true,
            wallpaperSource = inputSource
        )

        val actualApplied: ThemeImportSaveResult.Applied = actualImported as ThemeImportSaveResult.Applied
        assertEquals(ThemeSnapshot(themeMode = ThemeMode.LIGHT), actualApplied.previousLook)
        val actualWallpaper: ThemeWallpaper.Stored = requireNotNull(actualApplied.wallpaper)
        assertTrue(requireNotNull(wallpaperStore.file(actualWallpaper)).isFile)
        assertEquals(actualWallpaper.fileName, database.getThemeDao().getAll().single().wallpaperFileName)
    }

    private suspend fun createRepository(
        installedIconPacks: Set<IconPack> = setOf(IconPack.SystemIconPack),
        iconPacks: Flow<Set<IconPack>> = MutableStateFlow(installedIconPacks),
        readImportedFonts: Boolean = true,
        store: IThemeWallpaperStore = wallpaperStore,
        themeDao: ThemeDao = database.getThemeDao(),
        mockIconRepository: IIconRepository = createIconRepositoryMock(
            inputIcon = Icon.ApplicationIcon(packageName = TEST_ICON_PACK_PACKAGE),
            iconPacks = iconPacks,
            installedIconPacks = installedIconPacks
        )
    ): IThemeRepository {
        if (readImportedFonts) {
            importedFontStore.refresh()
        }
        return createThemeRepository(
            database = database,
            iconRepository = mockIconRepository,
            importedFontStore = importedFontStore,
            wallpaperStore = store,
            themeDao = themeDao
        )
    }
}
