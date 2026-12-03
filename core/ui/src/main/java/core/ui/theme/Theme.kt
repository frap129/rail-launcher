package core.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import core.data.appearance.AppearanceSettings
import core.data.appearance.IAppearanceSettingsRepository
import core.data.appearance.ThemeMode
import org.koin.compose.koinInject

/** What AppTheme provides for one [AppearanceSettings]: the colour scheme and typography. */
data class ResolvedAppearance(val colorScheme: ColorScheme, val typography: Typography)

/**
 * Resolves what AppTheme provides from [appearanceSettings], the wallpaper colour schemes, the
 * system dark state and [typography]. The Theme mode overrides the system, so Always light stays
 * light in night mode and Always dark stays dark in day mode, while Follow the system picks the
 * wallpaper scheme that matches.
 */
fun resolveAppearance(
    appearanceSettings: AppearanceSettings,
    isSystemDark: Boolean,
    wallpaperLightColorScheme: ColorScheme,
    wallpaperDarkColorScheme: ColorScheme,
    typography: Typography
): ResolvedAppearance = ResolvedAppearance(
    colorScheme = when (appearanceSettings.themeMode) {
        ThemeMode.SYSTEM -> if (isSystemDark) wallpaperDarkColorScheme else wallpaperLightColorScheme
        ThemeMode.LIGHT -> wallpaperLightColorScheme
        ThemeMode.DARK -> wallpaperDarkColorScheme
    },
    typography = typography
)

@Composable
fun AppTheme(content: @Composable () -> Unit) {
    val appearanceSettingsRepository: IAppearanceSettingsRepository = koinInject()
    val appearanceSettings: AppearanceSettings? by appearanceSettingsRepository.appearanceSettings
        .collectAsState(initial = null)
    val storedSettings: AppearanceSettings = appearanceSettings ?: return
    val context = LocalContext.current
    val wallpaperLightColorScheme: ColorScheme = remember(context) {
        dynamicLightColorScheme(context).copy(background = Color.Transparent)
    }
    val wallpaperDarkColorScheme: ColorScheme = remember(context) {
        dynamicDarkColorScheme(context).copy(background = Color.Transparent)
    }
    val typography: Typography = getTypography()
    val isSystemDark: Boolean = isSystemInDarkTheme()
    val resolvedAppearance: ResolvedAppearance = remember(
        storedSettings,
        isSystemDark,
        wallpaperLightColorScheme,
        wallpaperDarkColorScheme,
        typography
    ) {
        resolveAppearance(
            appearanceSettings = storedSettings,
            isSystemDark = isSystemDark,
            wallpaperLightColorScheme = wallpaperLightColorScheme,
            wallpaperDarkColorScheme = wallpaperDarkColorScheme,
            typography = typography
        )
    }
    MaterialTheme(
        colorScheme = resolvedAppearance.colorScheme,
        typography = resolvedAppearance.typography,
        content = content
    )
}
