package core.data.appearance

import androidx.core.content.ContextCompat
import core.data.prefs.AppListOrder
import core.data.prefs.RailSide
import core.data.prefs.ScrubEdges
import core.data.prefs.Settings
import core.data.room.dao.AppearanceSettingsDao
import core.data.room.dao.SettingsDao
import core.data.testing.InMemoryDatabaseTest
import core.data.testing.TEST_ACCENT_COLOR
import core.data.testing.TEST_ICON_PACK_PACKAGE
import core.data.testing.TEST_SDK_33
import core.data.testing.nightModeToggled
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.TestScope
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

class IAppearanceSettingsRepositoryImplTest : InMemoryDatabaseTest() {
    @Test
    fun `defaults the Theme mode to always dark`() = databaseTest {
        val repository: IAppearanceSettingsRepository = createAppearanceSettingsRepository()

        val actualSettings: AppearanceSettings = repository.appearanceSettings.first()

        assertEquals(AppearanceSettings(themeMode = ThemeMode.DARK), actualSettings)
    }

    @Test
    fun `resolves Material You to the wallpaper primary of the Theme mode scheme on Android 14 and later`() = databaseTest {
        // Arrange
        val inputContext: android.app.Application = RuntimeEnvironment.getApplication()
        val expectedDarkPrimary: Int = ContextCompat.getColor(inputContext, android.R.color.system_primary_dark)
        val expectedLightPrimary: Int = ContextCompat.getColor(inputContext, android.R.color.system_primary_light)

        // Act & Assert
        assertMaterialYouPrimaries(expectedDarkPrimary = expectedDarkPrimary, expectedLightPrimary = expectedLightPrimary)
    }

    @Test
    @Config(sdk = [TEST_SDK_33])
    fun `resolves Material You to the accent1 tones of the Theme mode scheme before Android 14`() = databaseTest {
        // Arrange
        val inputContext: android.app.Application = RuntimeEnvironment.getApplication()
        val expectedDarkPrimary: Int = ContextCompat.getColor(inputContext, android.R.color.system_accent1_200)
        val expectedLightPrimary: Int = ContextCompat.getColor(inputContext, android.R.color.system_accent1_600)

        // Act & Assert
        assertMaterialYouPrimaries(expectedDarkPrimary = expectedDarkPrimary, expectedLightPrimary = expectedLightPrimary)
    }

    @Test
    fun `resolves Material You in the system Theme mode from the system night mode live`() = databaseTest {
        // Arrange
        val inputContext: android.app.Application = RuntimeEnvironment.getApplication()
        val repository: IAppearanceSettingsRepository = createAppearanceSettingsRepository()
        repository.setThemeMode(ThemeMode.SYSTEM)
        val actualInitialAccentColorArgb: Int = repository.accentColorArgb.first()

        // Act
        inputContext.onConfigurationChanged(nightModeToggled(configuration = inputContext.resources.configuration))
        val actualToggledAccentColorArgb: Int = repository.accentColorArgb.first { accentColorArgb ->
            accentColorArgb != actualInitialAccentColorArgb
        }

        // Assert: flipping the night mode recolours Material You to the other scheme's primary.
        assertEquals(
            setOf(
                ContextCompat.getColor(inputContext, android.R.color.system_primary_light),
                ContextCompat.getColor(inputContext, android.R.color.system_primary_dark)
            ),
            setOf(actualInitialAccentColorArgb, actualToggledAccentColorArgb)
        )
    }

    @Test
    fun `resolves a custom Accent colour to itself`() = databaseTest {
        val repository: IAppearanceSettingsRepository = createAppearanceSettingsRepository()

        repository.setAccentColor(AccentColor.Custom(TEST_ACCENT_COLOR.argb))

        assertEquals(
            TEST_ACCENT_COLOR.argb,
            repository.accentColorArgb.first { accentColorArgb -> accentColorArgb == TEST_ACCENT_COLOR.argb }
        )
    }

    @Test
    fun `keeps the latest Appearance settings once it has read them`() = databaseTest {
        val repository: IAppearanceSettingsRepository = createAppearanceSettingsRepository()
        repository.setThemeMode(ThemeMode.LIGHT)

        repository.appearanceSettings.first { settings -> settings.themeMode == ThemeMode.LIGHT }

        assertEquals(AppearanceSettings(themeMode = ThemeMode.LIGHT), repository.latestAppearanceSettings)
    }

    @Test
    fun `defaults the Text colour to automatic`() = databaseTest {
        val repository: IAppearanceSettingsRepository = createAppearanceSettingsRepository()

        val actualSettings: AppearanceSettings = repository.appearanceSettings.first()

        assertEquals(TextColor.AUTOMATIC, actualSettings.textColor)
    }

    @Test
    fun `defaults the Text size to 100 percent`() = databaseTest {
        val repository: IAppearanceSettingsRepository = createAppearanceSettingsRepository()

        val actualSettings: AppearanceSettings = repository.appearanceSettings.first()

        assertEquals(TextSize(100), actualSettings.textSize)
    }

    @Test
    fun `defaults the Icon size to the default size`() = databaseTest {
        val repository: IAppearanceSettingsRepository = createAppearanceSettingsRepository()

        val actualSettings: AppearanceSettings = repository.appearanceSettings.first()

        assertEquals("DEFAULT", actualSettings.iconSize.name)
    }

    @Test
    fun `defaults the Hide status bar setting to off`() = databaseTest {
        val repository: IAppearanceSettingsRepository = createAppearanceSettingsRepository()

        val actualSettings: AppearanceSettings = repository.appearanceSettings.first()

        assertEquals(false, actualSettings.hideStatusBar)
    }

    @Test
    fun `defaults the Dim level to none`() = databaseTest {
        val repository: IAppearanceSettingsRepository = createAppearanceSettingsRepository()

        val actualSettings: AppearanceSettings = repository.appearanceSettings.first()

        assertEquals(0, actualSettings.dimLevel.percent)
        assertEquals(0f, actualSettings.dimLevel.fraction)
    }

    @Test
    fun `defaults the Font to the system font`() = databaseTest {
        val repository: IAppearanceSettingsRepository = createAppearanceSettingsRepository()

        val actualSettings: AppearanceSettings = repository.appearanceSettings.first()

        assertEquals(FontId.SYSTEM, actualSettings.fontId)
    }

    @Test
    fun `defaults Two-font mode to off with the Decorative font unset`() = databaseTest {
        val repository: IAppearanceSettingsRepository = createAppearanceSettingsRepository()

        val actualSettings: AppearanceSettings = repository.appearanceSettings.first()

        assertEquals(false, actualSettings.twoFontMode)
        assertNull(actualSettings.decorativeFontId)
    }

    @Test
    fun `defaults the Accent colour to Material You`() = databaseTest {
        val repository: IAppearanceSettingsRepository = createAppearanceSettingsRepository()

        val actualSettings: AppearanceSettings = repository.appearanceSettings.first()

        assertEquals(AccentColor.MaterialYou, actualSettings.accentColor)
    }

    @Test
    fun `stores the chosen Theme mode`() = databaseTest {
        val repository: IAppearanceSettingsRepository = createAppearanceSettingsRepository()

        repository.setThemeMode(ThemeMode.LIGHT)

        val actualSettings: AppearanceSettings = awaitAppearanceSettings { settings -> settings.themeMode == ThemeMode.LIGHT }
        assertEquals(AppearanceSettings(themeMode = ThemeMode.LIGHT), actualSettings)
    }

    @Test
    fun `stores the chosen Text colour`() = databaseTest {
        val repository: IAppearanceSettingsRepository = createAppearanceSettingsRepository()

        repository.setTextColor(TextColor.WHITE)

        val actualSettings: AppearanceSettings = awaitAppearanceSettings { settings -> settings.textColor == TextColor.WHITE }
        assertEquals(TextColor.WHITE, actualSettings.textColor)
    }

    @Test
    fun `stores the chosen Text size`() = databaseTest {
        val repository: IAppearanceSettingsRepository = createAppearanceSettingsRepository()

        repository.setTextSize(TextSize(115))

        val actualSettings: AppearanceSettings = awaitAppearanceSettings { settings -> settings.textSize == TextSize(115) }
        assertEquals(TextSize(115), actualSettings.textSize)
    }

    @Test
    fun `reads a stored Text size outside the range as the nearest bound`() = databaseTest {
        database.getAppearanceSettingsDao().upsert(AppearanceSettings())
        val inputPercents: List<Int> = listOf(TextSize.MIN_PERCENT - 1, TextSize.MAX_PERCENT + 1)
        val expectedTextSizes: List<TextSize> = listOf(TextSize(TextSize.MIN_PERCENT), TextSize(TextSize.MAX_PERCENT))

        inputPercents.zip(expectedTextSizes).forEach { (inputPercent, expectedTextSize) ->
            database.openHelper.writableDatabase.execSQL(
                "UPDATE ${AppearanceSettings.TABLE_NAME} SET ${AppearanceSettings.COLUMN_TEXT_SIZE} = $inputPercent WHERE id = 0"
            )

            val repository: IAppearanceSettingsRepository = createAppearanceSettingsRepository()

            val actualSettings: AppearanceSettings = repository.appearanceSettings.first()

            assertEquals(expectedTextSize, actualSettings.textSize)
        }
    }

    @Test
    fun `stores the chosen Icon size`() = databaseTest {
        val repository: IAppearanceSettingsRepository = createAppearanceSettingsRepository()

        repository.setIconSize(IconSize.EXTRA_LARGE)

        val actualSettings: AppearanceSettings = awaitAppearanceSettings { settings -> settings.iconSize == IconSize.EXTRA_LARGE }
        assertEquals(IconSize.EXTRA_LARGE, actualSettings.iconSize)
    }

    @Test
    fun `stores the Hide status bar setting`() = databaseTest {
        val repository: IAppearanceSettingsRepository = createAppearanceSettingsRepository()

        repository.setHideStatusBar(true)

        val actualSettings: AppearanceSettings = awaitAppearanceSettings { settings -> settings.hideStatusBar }
        assertEquals(true, actualSettings.hideStatusBar)
    }

    @Test
    fun `stores the chosen Dim level`() = databaseTest {
        val repository: IAppearanceSettingsRepository = createAppearanceSettingsRepository()

        repository.setDimLevel(DimLevel(40))

        val actualSettings: AppearanceSettings = awaitAppearanceSettings { settings -> settings.dimLevel == DimLevel(40) }
        assertEquals(0.4f, actualSettings.dimLevel.fraction)
    }

    @Test
    fun `stores the chosen Font`() = databaseTest {
        val repository: IAppearanceSettingsRepository = createAppearanceSettingsRepository()

        repository.setFont(FontId.SPACE_GROTESK)

        val actualSettings: AppearanceSettings = awaitAppearanceSettings { settings -> settings.fontId == FontId.SPACE_GROTESK }
        assertEquals(FontId.SPACE_GROTESK, actualSettings.fontId)
    }

    @Test
    fun `stores Two-font mode`() = databaseTest {
        val repository: IAppearanceSettingsRepository = createAppearanceSettingsRepository()

        repository.setTwoFontMode(true)

        val actualSettings: AppearanceSettings = awaitAppearanceSettings { settings -> settings.twoFontMode }
        assertEquals(true, actualSettings.twoFontMode)
    }

    @Test
    fun `stores the chosen Decorative font`() = databaseTest {
        val repository: IAppearanceSettingsRepository = createAppearanceSettingsRepository()

        repository.setDecorativeFont(FontId.SPACE_GROTESK)

        val actualSettings: AppearanceSettings =
            awaitAppearanceSettings { settings -> settings.decorativeFontId == FontId.SPACE_GROTESK }
        assertEquals(FontId.SPACE_GROTESK, actualSettings.decorativeFontId)
    }

    @Test
    fun `clears the Decorative font so the Header and group marks follow the Font`() = databaseTest {
        val repository: IAppearanceSettingsRepository = createAppearanceSettingsRepository()
        repository.setDecorativeFont(FontId.SPACE_GROTESK)

        repository.setDecorativeFont(null)

        val actualSettings: AppearanceSettings =
            awaitAppearanceSettings { settings -> settings.decorativeFontId == null }
        assertNull(actualSettings.decorativeFontId)
    }

    @Test
    fun `stores the chosen Accent colour`() = databaseTest {
        val repository: IAppearanceSettingsRepository = createAppearanceSettingsRepository()

        repository.setAccentColor(TEST_ACCENT_COLOR)

        val actualSettings: AppearanceSettings =
            awaitAppearanceSettings { settings -> settings.accentColor == TEST_ACCENT_COLOR }
        assertEquals(TEST_ACCENT_COLOR, actualSettings.accentColor)
    }

    @Test
    fun `clears the Accent colour back to Material You`() = databaseTest {
        val repository: IAppearanceSettingsRepository = createAppearanceSettingsRepository()
        repository.setAccentColor(TEST_ACCENT_COLOR)

        repository.setAccentColor(AccentColor.MaterialYou)

        val actualSettings: AppearanceSettings =
            awaitAppearanceSettings { settings -> settings.accentColor == AccentColor.MaterialYou }
        assertEquals(AccentColor.MaterialYou, actualSettings.accentColor)
    }

    @Test
    fun `reset restores only the Appearance settings and keeps every other setting`() = databaseTest {
        val appearanceSettingsDao: AppearanceSettingsDao = database.getAppearanceSettingsDao()
        val settingsDao: SettingsDao = database.getSettingsDao()
        appearanceSettingsDao.upsert(
            AppearanceSettings(
                themeMode = ThemeMode.LIGHT,
                textColor = TextColor.BLACK,
                textSize = TextSize(115),
                iconSize = IconSize.EXTRA_LARGE,
                hideStatusBar = true,
                dimLevel = DimLevel(40),
                fontId = FontId.SPACE_GROTESK,
                twoFontMode = true,
                decorativeFontId = FontId.SPACE_GROTESK
            ).withAccentColor(TEST_ACCENT_COLOR)
        )
        val inputSettings: Settings = Settings(
            iconPack = TEST_ICON_PACK_PACKAGE,
            scrubEdges = ScrubEdges.START,
            railSide = RailSide.START,
            appListOrder = AppListOrder.MOST_USED,
            rankFoldersByUse = false,
            showRecentlyInstalled = true,
            railHaptics = false,
            showRail = false,
            suggestOftenUsedApps = false,
            rotateHome = true,
            homeNotificationsEnabled = false
        )
        settingsDao.upsert(inputSettings)
        val repository: IAppearanceSettingsRepository = createAppearanceSettingsRepository()

        repository.reset()

        val actualAppearanceSettings: AppearanceSettings =
            awaitAppearanceSettings { settings -> settings.themeMode == ThemeMode.DARK }
        val actualSettings: Settings = requireNotNull(settingsDao.observeRow().first { row -> row != null })
        assertEquals(AppearanceSettings(), actualAppearanceSettings)
        assertEquals(inputSettings, actualSettings)
    }

    /** Material You resolves to [expectedDarkPrimary] in the dark Theme mode and [expectedLightPrimary] in the light one. */
    private suspend fun TestScope.assertMaterialYouPrimaries(expectedDarkPrimary: Int, expectedLightPrimary: Int) {
        val repository: IAppearanceSettingsRepository = createAppearanceSettingsRepository()
        assertEquals(expectedDarkPrimary, repository.accentColorArgb.first())
        repository.setThemeMode(ThemeMode.LIGHT)
        assertEquals(
            expectedLightPrimary,
            repository.accentColorArgb.first { accentColorArgb ->
                accentColorArgb == expectedLightPrimary
            }
        )
    }

    private fun TestScope.createAppearanceSettingsRepository(): IAppearanceSettingsRepository = IAppearanceSettingsRepositoryImpl(
        context = RuntimeEnvironment.getApplication(),
        appearanceSettingsDao = database.getAppearanceSettingsDao(),
        scope = backgroundScope
    )

    private suspend fun awaitAppearanceSettings(predicate: (AppearanceSettings) -> Boolean): AppearanceSettings =
        requireNotNull(database.getAppearanceSettingsDao().observeRow().first { row -> row != null && predicate(row) })
}
