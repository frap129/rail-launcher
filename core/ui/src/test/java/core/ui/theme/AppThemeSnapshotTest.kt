package core.ui.theme

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.test.junit4.ComposeContentTestRule
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontListFontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import core.data.appearance.AccentColorPalette
import core.data.appearance.AppearanceSettings
import core.data.appearance.DimLevel
import core.data.appearance.FontId
import core.data.appearance.IAppearanceSettingsRepository
import core.data.appearance.IconSize
import core.data.appearance.TextColor
import core.data.appearance.TextSize
import core.data.appearance.ThemeMode
import core.data.fonts.IImportedFontStore
import core.data.testing.TEST_FONT_BYTES
import core.data.testing.TEST_IMPORTED_FONT_ID
import core.data.testing.TEST_SDK
import core.data.testing.createImportedFontStoreMock
import core.data.testing.createTestFontFile
import core.ui.testing.KoinRule
import core.ui.testing.UI_WAIT_TIMEOUT_MILLIS
import core.ui.testing.createResolvedAppearance
import core.ui.testing.createThrowingAppearanceSettingsRepository
import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.koin.dsl.module
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

private const val EXPECTED_130_PERCENT_FONT_SIZE: Float = 20.8f

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [TEST_SDK])
class AppThemeSnapshotTest {
    @get:Rule
    val composeRule: ComposeContentTestRule = createComposeRule()

    private val liveSettingsRepository: IAppearanceSettingsRepository = createThrowingAppearanceSettingsRepository()

    @get:Rule
    val koinRule: KoinRule = KoinRule(
        listOf(module { single<IAppearanceSettingsRepository> { liveSettingsRepository } })
    )

    @Test
    fun `draws the Appearance settings it is given instead of the live ones`() {
        val inputSettings: AppearanceSettings = AppearanceSettings(
            themeMode = ThemeMode.LIGHT,
            textColor = TextColor.BLACK,
            textSize = TextSize(130),
            iconSize = IconSize.EXTRA_LARGE,
            hideStatusBar = true,
            dimLevel = DimLevel(60),
            fontId = FontId.SPACE_GROTESK,
            twoFontMode = true,
            decorativeFontId = FontId.FRAUNCES
        ).withAccentColor(AccentColorPalette.indigo)
        val mockImportedFontStore: IImportedFontStore = createImportedFontStoreMock()
        val captured: CapturedTheme = CapturedTheme()
        setAppThemeContent(appearanceSettings = inputSettings, importedFontStore = mockImportedFontStore, captured = captured)
        composeRule.waitForIdle()

        val actualResolved: ResolvedAppearance = captured.requireAppearance()
        val actualColorScheme: ColorScheme = captured.requireColorScheme()
        val actualTypography: Typography = captured.requireTypography()
        assertTrue(!actualColorScheme.surface.isDarkSurface())
        assertEquals(TextColor.BLACK, actualResolved.textColor)
        assertEquals(Color.Black, actualResolved.launcherTextColor)
        assertEquals(0.6f, actualResolved.wallpaperScrimAlpha, 0.0001f)
        assertEquals(true, actualResolved.hideStatusBar)
        assertEquals(96.dp, actualResolved.iconMetrics.slot)
        assertEquals(15.dp, actualResolved.iconMetrics.padding)
        assertEquals(EXPECTED_130_PERCENT_FONT_SIZE, actualTypography.bodyLarge.fontSize.value, 0.001f)
        assertEquals(Color(AccentColorPalette.indigo.argb), actualColorScheme.surfaceTint)
        assertNotEquals(FontFamily.Default, actualTypography.bodyLarge.fontFamily)
        assertNotEquals(FontFamily.Default, actualResolved.decorativeTypography.bodyLarge.fontFamily)
        assertNotEquals(actualTypography.bodyLarge.fontFamily, actualResolved.decorativeTypography.bodyLarge.fontFamily)
    }

    @Test
    @GraphicsMode(GraphicsMode.Mode.NATIVE)
    fun `draws an Imported font from previewFontFiles before it is stored`() {
        val inputFontFile: File = createTestFontFile(
            directory = RuntimeEnvironment.getApplication().cacheDir,
            bytes = TEST_FONT_BYTES
        )
        val inputSettings: AppearanceSettings = AppearanceSettings(fontId = TEST_IMPORTED_FONT_ID)
        val mockImportedFontStore: IImportedFontStore = createImportedFontStoreMock()
        val captured: CapturedTheme = CapturedTheme()
        setAppThemeContent(
            appearanceSettings = inputSettings,
            importedFontStore = mockImportedFontStore,
            captured = captured,
            previewFontFiles = mapOf(TEST_IMPORTED_FONT_ID to inputFontFile)
        )

        composeRule.waitUntil(timeoutMillis = UI_WAIT_TIMEOUT_MILLIS) { captured.resolvedAppearance != null }

        val actualFontFamily: FontFamily? = captured.requireTypography().bodyLarge.fontFamily
        assertTrue(actualFontFamily is FontListFontFamily)
        val actualFonts = (actualFontFamily as FontListFontFamily).fonts
        assertEquals(listOf(FontWeight.Normal), actualFonts.map { font -> font.weight })
    }

    @Test
    fun `draws the system font when the snapshot names an Imported font whose file is missing`() {
        val inputSettings: AppearanceSettings = AppearanceSettings(fontId = TEST_IMPORTED_FONT_ID)
        val mockImportedFontStore: IImportedFontStore = createImportedFontStoreMock()
        val captured: CapturedTheme = CapturedTheme()
        setAppThemeContent(appearanceSettings = inputSettings, importedFontStore = mockImportedFontStore, captured = captured)

        composeRule.waitUntil(timeoutMillis = UI_WAIT_TIMEOUT_MILLIS) { captured.resolvedAppearance != null }

        val actualResolved: ResolvedAppearance = captured.requireAppearance()
        assertSame(FontFamily.Default, actualResolved.typography.bodyLarge.fontFamily)
    }

    @Test
    fun `keeps the decorative font following the main font when Two-font mode is off`() {
        val inputSettings: AppearanceSettings = AppearanceSettings(
            fontId = FontId.SPACE_GROTESK,
            twoFontMode = false,
            decorativeFontId = FontId.FRAUNCES
        )
        val mockImportedFontStore: IImportedFontStore = createImportedFontStoreMock()
        val captured: CapturedTheme = CapturedTheme()
        setAppThemeContent(appearanceSettings = inputSettings, importedFontStore = mockImportedFontStore, captured = captured)

        composeRule.waitForIdle()

        val actualResolved: ResolvedAppearance = captured.requireAppearance()
        assertEquals(actualResolved.typography.bodyLarge.fontFamily, actualResolved.decorativeTypography.bodyLarge.fontFamily)
    }

    @Test
    fun `draws a dark scheme for the snapshot Theme mode`() {
        val inputSettings: AppearanceSettings = AppearanceSettings(themeMode = ThemeMode.DARK)
        val mockImportedFontStore: IImportedFontStore = createImportedFontStoreMock()
        val captured: CapturedTheme = CapturedTheme()
        setAppThemeContent(appearanceSettings = inputSettings, importedFontStore = mockImportedFontStore, captured = captured)

        composeRule.waitForIdle()

        val actualColorScheme: ColorScheme = captured.requireColorScheme()
        assertTrue(actualColorScheme.surface.isDarkSurface())
    }

    private fun setAppThemeContent(
        appearanceSettings: AppearanceSettings,
        importedFontStore: IImportedFontStore,
        captured: CapturedTheme,
        previewFontFiles: Map<FontId, File> = emptyMap()
    ) {
        composeRule.setContent {
            CompositionLocalProvider(LocalResolvedAppearance provides createResolvedAppearance(launcherTextColor = Color.White)) {
                AppTheme(
                    appearanceSettings = appearanceSettings,
                    importedFontStore = importedFontStore,
                    previewFontFiles = previewFontFiles
                ) {
                    captured.resolvedAppearance = LocalResolvedAppearance.current
                    captured.colorScheme = MaterialTheme.colorScheme
                    captured.typography = MaterialTheme.typography
                    Box(modifier = Modifier.fillMaxSize())
                }
            }
        }
    }
}

private class CapturedTheme {
    var resolvedAppearance: ResolvedAppearance? = null
    var colorScheme: ColorScheme? = null
    var typography: Typography? = null

    fun requireAppearance(): ResolvedAppearance = requireNotNull(resolvedAppearance) { "AppTheme did not provide its appearance" }

    fun requireColorScheme(): ColorScheme = requireNotNull(colorScheme) { "AppTheme did not provide a colour scheme" }

    fun requireTypography(): Typography = requireNotNull(typography) { "AppTheme did not provide typography" }
}
