package core.ui.theme

import android.app.WallpaperColors
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.sp
import core.data.appearance.AccentColor
import core.data.appearance.AccentColorPalette
import core.data.appearance.AppearanceSettings
import core.data.appearance.DimLevel
import core.data.appearance.IconSize
import core.data.appearance.TextColor
import core.data.appearance.TextSize
import core.data.appearance.ThemeMode
import core.data.testing.TEST_ACCENT_COLOR
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class AppThemeResolutionTest {
    private val wallpaperLightColorScheme: ColorScheme = lightColorScheme(primary = Color.White)
    private val wallpaperDarkColorScheme: ColorScheme = darkColorScheme(primary = Color.Black)
    private val inputTypography: Typography = Typography(bodyLarge = TextStyle(fontSize = 40.sp, letterSpacing = 0.5.sp))
    private val inputDecorativeTypography: Typography = Typography(
        headlineMedium = TextStyle(fontSize = 48.sp, letterSpacing = 0.25.sp)
    )

    @Test
    fun `follows the system dark state while the Theme mode follows the system`() {
        val actualDarkAppearance: ResolvedAppearance = resolve(themeMode = ThemeMode.SYSTEM, isSystemDark = true)
        val actualLightAppearance: ResolvedAppearance = resolve(themeMode = ThemeMode.SYSTEM, isSystemDark = false)

        assertEquals(wallpaperDarkColorScheme, actualDarkAppearance.colorScheme)
        assertEquals(wallpaperLightColorScheme, actualLightAppearance.colorScheme)
    }

    @Test
    fun `always light overrides a dark system state`() {
        val actualAppearance: ResolvedAppearance = resolve(themeMode = ThemeMode.LIGHT, isSystemDark = true)

        assertEquals(wallpaperLightColorScheme, actualAppearance.colorScheme)
    }

    @Test
    fun `always dark overrides a light system state`() {
        val actualAppearance: ResolvedAppearance = resolve(themeMode = ThemeMode.DARK, isSystemDark = false)

        assertEquals(wallpaperDarkColorScheme, actualAppearance.colorScheme)
    }

    @Test
    fun `follows the wallpaper while the Accent colour is Material You`() {
        val actualAppearance: ResolvedAppearance = resolve(themeMode = ThemeMode.DARK, isSystemDark = false)

        assertEquals(wallpaperDarkColorScheme.primary, actualAppearance.colorScheme.primary)
    }

    @Test
    fun `uses the Accent colour for the accent roles instead of the wallpaper colours`() {
        val actualColorScheme: ColorScheme = resolve(
            themeMode = ThemeMode.DARK,
            isSystemDark = false,
            accentColor = TEST_ACCENT_COLOR
        ).colorScheme
        val expectedAccentColor: Color = Color(TEST_ACCENT_COLOR.argb)

        assertEquals(expectedAccentColor, actualColorScheme.surfaceTint)
        assertNotEquals(wallpaperDarkColorScheme.primary, actualColorScheme.primary)
        assertNotEquals(wallpaperDarkColorScheme.secondary, actualColorScheme.secondary)
        assertNotEquals(wallpaperDarkColorScheme.tertiary, actualColorScheme.tertiary)
        assertNotEquals(wallpaperDarkColorScheme.inversePrimary, actualColorScheme.inversePrimary)
        assertTrue(actualColorScheme.inversePrimary.contrastRatio(actualColorScheme.inverseSurface) >= 4.5f)
    }

    @Test
    fun `raises a light Accent colour to the minimum contrast on a light surface`() {
        val inputAccentColors: List<AccentColor.Custom> = listOf(AccentColorPalette.orange, AccentColorPalette.yellow)

        val actualColorSchemes: List<ColorScheme> = inputAccentColors.map { accentColor ->
            resolve(themeMode = ThemeMode.LIGHT, isSystemDark = false, accentColor = accentColor).colorScheme
        }

        actualColorSchemes.forEach { actualColorScheme ->
            assertTrue(actualColorScheme.primary.contrastRatio(actualColorScheme.surface) >= 4.5f)
            assertTrue(actualColorScheme.primary.contrastRatio(actualColorScheme.surfaceContainerHigh) >= 4.5f)
            assertTrue(actualColorScheme.primary.contrastRatio(actualColorScheme.surfaceContainerHighest) >= 4.5f)
            assertTrue(actualColorScheme.secondary.contrastRatio(actualColorScheme.surface) >= 4.5f)
            assertTrue(actualColorScheme.tertiary.contrastRatio(actualColorScheme.surface) >= 4.5f)
            assertEquals(Color.White, actualColorScheme.onPrimary)
            assertTrue(actualColorScheme.onPrimary.contrastRatio(actualColorScheme.primary) >= 4.5f)
        }
    }

    @Test
    fun `keeps an Accent colour that already reads on the light surface`() {
        val inputAccentColor: AccentColor.Custom = AccentColorPalette.indigo
        val expectedAccentColor: Color = Color(inputAccentColor.argb)

        val actualColorScheme: ColorScheme = resolve(
            themeMode = ThemeMode.LIGHT,
            isSystemDark = false,
            accentColor = inputAccentColor
        ).colorScheme

        assertEquals(expectedAccentColor, actualColorScheme.primary)
        assertEquals(expectedAccentColor, actualColorScheme.secondary)
        assertEquals(expectedAccentColor, actualColorScheme.tertiary)
    }

    @Test
    fun `raises a dark Accent colour to the minimum contrast on a dark surface`() {
        val inputAccentColor: AccentColor.Custom = AccentColorPalette.indigo

        val actualColorScheme: ColorScheme = resolve(
            themeMode = ThemeMode.DARK,
            isSystemDark = true,
            accentColor = inputAccentColor
        ).colorScheme

        assertNotEquals(Color(inputAccentColor.argb), actualColorScheme.primary)
        assertTrue(actualColorScheme.primary.contrastRatio(actualColorScheme.surface) >= 4.5f)
        assertEquals(Color.Black, actualColorScheme.onPrimary)
        assertTrue(actualColorScheme.onPrimary.contrastRatio(actualColorScheme.primary) >= 4.5f)
    }

    @Test
    fun `applies the provided typography`() {
        val actualAppearance: ResolvedAppearance = resolve(themeMode = ThemeMode.DARK, isSystemDark = false)

        assertEquals(inputTypography, actualAppearance.typography)
    }

    @Test
    fun `applies the decorative typography to the Header and group marks`() {
        val actualAppearance: ResolvedAppearance = resolve(themeMode = ThemeMode.DARK, isSystemDark = false)

        assertEquals(inputTypography, actualAppearance.typography)
        assertEquals(inputDecorativeTypography, actualAppearance.decorativeTypography)
    }

    @Test
    fun `scales the decorative typography by the Text size`() {
        val actualAppearance: ResolvedAppearance =
            resolve(themeMode = ThemeMode.DARK, isSystemDark = false, textSize = TextSize(130))

        assertEquals(62.4f, actualAppearance.decorativeTypography.headlineMedium.fontSize.value, 0.0001f)
        assertEquals(0.325f, actualAppearance.decorativeTypography.headlineMedium.letterSpacing.value, 0.0001f)
    }

    @Test
    fun `scales the typography to the Text size bounds`() {
        val actualSmallestAppearance: ResolvedAppearance =
            resolve(themeMode = ThemeMode.DARK, isSystemDark = false, textSize = TextSize(85))
        val actualLargestAppearance: ResolvedAppearance =
            resolve(themeMode = ThemeMode.DARK, isSystemDark = false, textSize = TextSize(130))

        assertEquals(34f, actualSmallestAppearance.typography.bodyLarge.fontSize.value)
        assertEquals(52f, actualLargestAppearance.typography.bodyLarge.fontSize.value)
        assertEquals(0.425f, actualSmallestAppearance.typography.bodyLarge.letterSpacing.value, 0.0001f)
        assertEquals(0.65f, actualLargestAppearance.typography.bodyLarge.letterSpacing.value, 0.0001f)
    }

    @Test
    fun `composes the Text size with the system font size`() {
        val inputAppearance: ResolvedAppearance =
            resolve(themeMode = ThemeMode.DARK, isSystemDark = false, textSize = TextSize(130))

        val actualPx: Float = with(Density(density = 1f, fontScale = 0.85f)) {
            inputAppearance.typography.bodyLarge.fontSize.toPx()
        }

        assertEquals(44.2f, actualPx, 0.001f)
    }

    @Test
    fun `maps the Icon size to the launcher row dimensions`() {
        val actualSmall: LaunchableIconMetrics = resolve(
            themeMode = ThemeMode.DARK,
            isSystemDark = false,
            iconSize = IconSize.SMALL
        ).iconMetrics
        val actualDefault: LaunchableIconMetrics =
            resolve(themeMode = ThemeMode.DARK, isSystemDark = false, iconSize = IconSize.DEFAULT).iconMetrics
        val actualLarge: LaunchableIconMetrics = resolve(
            themeMode = ThemeMode.DARK,
            isSystemDark = false,
            iconSize = IconSize.LARGE
        ).iconMetrics
        val actualExtraLarge: LaunchableIconMetrics =
            resolve(themeMode = ThemeMode.DARK, isSystemDark = false, iconSize = IconSize.EXTRA_LARGE).iconMetrics

        assertEquals(48f, actualSmall.slot.value, 0.001f)
        assertEquals(7.5f, actualSmall.padding.value, 0.001f)
        assertEquals(33f, actualSmall.artwork.value, 0.001f)
        assertEquals(24f, actualSmall.centerOffset.value, 0.001f)

        assertEquals(64f, actualDefault.slot.value, 0.001f)
        assertEquals(10f, actualDefault.padding.value, 0.001f)
        assertEquals(44f, actualDefault.artwork.value, 0.001f)
        assertEquals(32f, actualDefault.centerOffset.value, 0.001f)

        assertEquals(80f, actualLarge.slot.value, 0.001f)
        assertEquals(12.5f, actualLarge.padding.value, 0.001f)
        assertEquals(55f, actualLarge.artwork.value, 0.001f)
        assertEquals(40f, actualLarge.centerOffset.value, 0.001f)

        assertEquals(96f, actualExtraLarge.slot.value, 0.001f)
        assertEquals(15f, actualExtraLarge.padding.value, 0.001f)
        assertEquals(66f, actualExtraLarge.artwork.value, 0.001f)
        assertEquals(48f, actualExtraLarge.centerOffset.value, 0.001f)
    }

    @Test
    fun `carries the Hide status bar setting`() {
        val actualAppearance: ResolvedAppearance = resolve(themeMode = ThemeMode.DARK, isSystemDark = false, hideStatusBar = true)

        assertEquals(true, actualAppearance.hideStatusBar)
    }

    @Test
    fun `defaults the Hide status bar setting to off`() {
        val actualAppearance: ResolvedAppearance = resolve(themeMode = ThemeMode.DARK, isSystemDark = false)

        assertEquals(false, actualAppearance.hideStatusBar)
    }

    @Test
    fun `maps the Dim level to the Wallpaper scrim alpha`() {
        val actualNone: ResolvedAppearance = resolve(themeMode = ThemeMode.DARK, isSystemDark = false, dimLevel = DimLevel.DEFAULT)
        val actualWeak: ResolvedAppearance = resolve(themeMode = ThemeMode.DARK, isSystemDark = false, dimLevel = DimLevel(40))
        val actualStrong: ResolvedAppearance = resolve(themeMode = ThemeMode.DARK, isSystemDark = false, dimLevel = DimLevel(60))

        assertEquals(0f, actualNone.wallpaperScrimAlpha)
        assertEquals(0.4f, actualWeak.wallpaperScrimAlpha)
        assertEquals(0.6f, actualStrong.wallpaperScrimAlpha)
    }

    @Test
    fun `picks black launcher text for a light wallpaper scheme when hints are unknown`() {
        val actualAppearance: ResolvedAppearance = resolve(themeMode = ThemeMode.SYSTEM, isSystemDark = false)

        assertEquals(TextColor.AUTOMATIC, actualAppearance.textColor)
        assertEquals(Color.Black, actualAppearance.launcherTextColor)
    }

    @Test
    fun `picks white launcher text for a dark wallpaper scheme when hints are unknown`() {
        val actualAppearance: ResolvedAppearance = resolve(themeMode = ThemeMode.SYSTEM, isSystemDark = true)

        assertEquals(TextColor.AUTOMATIC, actualAppearance.textColor)
        assertEquals(Color.White, actualAppearance.launcherTextColor)
    }

    @Test
    fun `uses black launcher text on a light wallpaper in dark theme`() {
        val actualAppearance: ResolvedAppearance = resolve(
            themeMode = ThemeMode.DARK,
            isSystemDark = true,
            wallpaperColorHints = WallpaperColors.HINT_SUPPORTS_DARK_TEXT
        )

        assertEquals(Color.Black, actualAppearance.launcherTextColor)
    }

    @Test
    fun `uses white launcher text on a dark wallpaper in light theme`() {
        val actualAppearance: ResolvedAppearance = resolve(
            themeMode = ThemeMode.LIGHT,
            isSystemDark = false,
            wallpaperColorHints = WallpaperColors.HINT_SUPPORTS_DARK_THEME
        )

        assertEquals(Color.White, actualAppearance.launcherTextColor)
    }

    @Test
    fun `keeps white launcher text over a light wallpaper when chosen`() {
        val actualAppearance: ResolvedAppearance = resolve(
            themeMode = ThemeMode.SYSTEM,
            isSystemDark = false,
            textColor = TextColor.WHITE
        )

        assertEquals(TextColor.WHITE, actualAppearance.textColor)
        assertEquals(Color.White, actualAppearance.launcherTextColor)
    }

    @Test
    fun `keeps black launcher text over a dark wallpaper when chosen`() {
        val actualAppearance: ResolvedAppearance = resolve(
            themeMode = ThemeMode.SYSTEM,
            isSystemDark = true,
            textColor = TextColor.BLACK
        )

        assertEquals(TextColor.BLACK, actualAppearance.textColor)
        assertEquals(Color.Black, actualAppearance.launcherTextColor)
    }

    @Test
    fun `turns dimmed launcher text light as the Dim level crosses the contrast crossover`() {
        val actualWeak: ResolvedAppearance = resolve(
            themeMode = ThemeMode.DARK,
            isSystemDark = true,
            dimLevel = DimLevel(30),
            wallpaperColorHints = WallpaperColors.HINT_SUPPORTS_DARK_TEXT
        )
        val actualStrong: ResolvedAppearance = resolve(
            themeMode = ThemeMode.DARK,
            isSystemDark = true,
            dimLevel = DimLevel(40),
            wallpaperColorHints = WallpaperColors.HINT_SUPPORTS_DARK_TEXT
        )

        assertEquals(Color.Black, actualWeak.dimmedLauncherTextColor)
        assertEquals(Color.White, actualStrong.dimmedLauncherTextColor)
    }

    @Test
    fun `keeps Home launcher text black under a strong Dim level`() {
        val actualAppearance: ResolvedAppearance = resolve(
            themeMode = ThemeMode.DARK,
            isSystemDark = true,
            dimLevel = DimLevel(60),
            wallpaperColorHints = WallpaperColors.HINT_SUPPORTS_DARK_TEXT
        )

        assertEquals(Color.Black, actualAppearance.launcherTextColor)
        assertEquals(Color.White, actualAppearance.dimmedLauncherTextColor)
    }

    @Test
    fun `keeps white dimmed launcher text over a dark wallpaper`() {
        val actualAppearance: ResolvedAppearance = resolve(
            themeMode = ThemeMode.LIGHT,
            isSystemDark = false,
            dimLevel = DimLevel(60),
            wallpaperColorHints = WallpaperColors.HINT_SUPPORTS_DARK_THEME
        )

        assertEquals(Color.White, actualAppearance.launcherTextColor)
        assertEquals(Color.White, actualAppearance.dimmedLauncherTextColor)
    }

    @Test
    fun `keeps a chosen Text colour on the dimmed surfaces`() {
        val actualBlack: ResolvedAppearance = resolve(
            themeMode = ThemeMode.DARK,
            isSystemDark = true,
            textColor = TextColor.BLACK,
            dimLevel = DimLevel(60),
            wallpaperColorHints = WallpaperColors.HINT_SUPPORTS_DARK_TEXT
        )
        val actualWhite: ResolvedAppearance = resolve(
            themeMode = ThemeMode.DARK,
            isSystemDark = true,
            textColor = TextColor.WHITE,
            dimLevel = DimLevel(60),
            wallpaperColorHints = WallpaperColors.HINT_SUPPORTS_DARK_TEXT
        )

        assertEquals(Color.Black, actualBlack.dimmedLauncherTextColor)
        assertEquals(Color.White, actualWhite.dimmedLauncherTextColor)
    }

    private fun resolve(
        themeMode: ThemeMode,
        isSystemDark: Boolean,
        accentColor: AccentColor = AccentColor.MaterialYou,
        textColor: TextColor = TextColor.AUTOMATIC,
        textSize: TextSize = TextSize.DEFAULT,
        iconSize: IconSize = IconSize.DEFAULT,
        hideStatusBar: Boolean = false,
        dimLevel: DimLevel = DimLevel.DEFAULT,
        wallpaperColorHints: Int? = null
    ): ResolvedAppearance = resolveAppearance(
        appearanceSettings = AppearanceSettings(
            themeMode = themeMode,
            textColor = textColor,
            textSize = textSize,
            iconSize = iconSize,
            hideStatusBar = hideStatusBar,
            dimLevel = dimLevel
        ).withAccentColor(accentColor),
        isSystemDark = isSystemDark,
        wallpaperColorHints = wallpaperColorHints,
        wallpaperLightColorScheme = wallpaperLightColorScheme,
        wallpaperDarkColorScheme = wallpaperDarkColorScheme,
        typography = inputTypography,
        decorativeTypography = inputDecorativeTypography
    )
}
