package core.ui.theme

import android.app.WallpaperColors
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.sp
import core.data.appearance.AccentColor
import core.data.appearance.AccentColorPalette
import core.data.appearance.AppearanceSettings
import core.data.appearance.TextColor
import core.data.appearance.ThemeMode
import core.data.testing.TEST_ACCENT_COLOR
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class AppThemeResolutionTest {
    private val wallpaperLightColorScheme: ColorScheme = lightColorScheme(primary = Color.White)
    private val wallpaperDarkColorScheme: ColorScheme = darkColorScheme(primary = Color.Black)
    private val inputTypography: Typography = Typography(bodyLarge = TextStyle(fontSize = 40.sp))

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

    private fun resolve(
        themeMode: ThemeMode,
        isSystemDark: Boolean,
        accentColor: AccentColor = AccentColor.MaterialYou,
        textColor: TextColor = TextColor.AUTOMATIC,
        wallpaperColorHints: Int? = null
    ): ResolvedAppearance = resolveAppearance(
        appearanceSettings = AppearanceSettings(themeMode = themeMode, textColor = textColor).withAccentColor(accentColor),
        isSystemDark = isSystemDark,
        wallpaperColorHints = wallpaperColorHints,
        wallpaperLightColorScheme = wallpaperLightColorScheme,
        wallpaperDarkColorScheme = wallpaperDarkColorScheme,
        typography = inputTypography
    )
}
