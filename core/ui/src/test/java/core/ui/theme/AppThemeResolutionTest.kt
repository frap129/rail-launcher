package core.ui.theme

import androidx.compose.material3.ColorScheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.sp
import core.data.appearance.AppearanceSettings
import core.data.appearance.ThemeMode
import org.junit.Assert.assertEquals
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
    fun `applies the provided typography`() {
        val actualAppearance: ResolvedAppearance = resolve(themeMode = ThemeMode.DARK, isSystemDark = false)

        assertEquals(inputTypography, actualAppearance.typography)
    }

    private fun resolve(themeMode: ThemeMode, isSystemDark: Boolean): ResolvedAppearance = resolveAppearance(
        appearanceSettings = AppearanceSettings(themeMode = themeMode),
        isSystemDark = isSystemDark,
        wallpaperLightColorScheme = wallpaperLightColorScheme,
        wallpaperDarkColorScheme = wallpaperDarkColorScheme,
        typography = inputTypography
    )
}
