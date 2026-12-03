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
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.platform.LocalContext
import core.data.appearance.AccentColor
import core.data.appearance.AppearanceSettings
import core.data.appearance.IAppearanceSettingsRepository
import core.data.appearance.ThemeMode
import org.koin.compose.koinInject

private const val ACCENT_CONTAINER_ALPHA: Float = 0.16f
private const val MINIMUM_CONTRAST_RATIO: Float = 4.5f
private const val CONTRAST_BLEND_STEP: Float = 0.1f

/** What AppTheme provides for one [AppearanceSettings]: the colour scheme and typography. */
data class ResolvedAppearance(val colorScheme: ColorScheme, val typography: Typography)

/**
 * Resolves what AppTheme provides from [appearanceSettings], the wallpaper colour schemes, the
 * system dark state and [typography]. The Theme mode overrides the system, so Always light stays
 * light in night mode and Always dark stays dark in day mode, while Follow the system picks the
 * wallpaper scheme that matches. A stored Accent colour replaces the wallpaper scheme's accent
 * roles and keeps them legible on every surface role, while Material You keeps the wallpaper
 * scheme untouched.
 */
fun resolveAppearance(
    appearanceSettings: AppearanceSettings,
    isSystemDark: Boolean,
    wallpaperLightColorScheme: ColorScheme,
    wallpaperDarkColorScheme: ColorScheme,
    typography: Typography
): ResolvedAppearance {
    val wallpaperColorScheme: ColorScheme = when (appearanceSettings.themeMode) {
        ThemeMode.SYSTEM -> if (isSystemDark) wallpaperDarkColorScheme else wallpaperLightColorScheme
        ThemeMode.LIGHT -> wallpaperLightColorScheme
        ThemeMode.DARK -> wallpaperDarkColorScheme
    }
    val colorScheme: ColorScheme = when (val accentColor = appearanceSettings.accentColor) {
        AccentColor.MaterialYou -> wallpaperColorScheme
        is AccentColor.Custom -> wallpaperColorScheme.withAccentColor(accentColor = accentColor)
    }
    return ResolvedAppearance(colorScheme = colorScheme, typography = typography)
}

/**
 * This wallpaper scheme with its primary, secondary and tertiary roles replaced by [accentColor],
 * keeping the wallpaper's neutrals. The accent roles draw content such as button labels on
 * surfaces and their containers, so they stay legible on every surface role, and their content
 * and containers follow the legible accent.
 */
private fun ColorScheme.withAccentColor(accentColor: AccentColor.Custom): ColorScheme {
    val accent: Color = Color(accentColor.argb)
    val legibleAccent: Color = accent.legibleAccentOn(
        backgrounds = listOf(
            surface,
            surfaceContainerLowest,
            surfaceContainerLow,
            surfaceContainer,
            surfaceContainerHigh,
            surfaceContainerHighest,
            surfaceVariant
        )
    )
    val onAccent: Color = legibleAccent.contrastingContentColor()
    val accentContainer: Color = legibleAccent.copy(alpha = ACCENT_CONTAINER_ALPHA).compositeOver(background = surface)
    val onAccentContainer: Color = accentContainer.contrastingContentColor()
    return copy(
        primary = legibleAccent,
        onPrimary = onAccent,
        primaryContainer = accentContainer,
        onPrimaryContainer = onAccentContainer,
        inversePrimary = accent.legibleAccentOn(backgrounds = listOf(inverseSurface)),
        secondary = legibleAccent,
        onSecondary = onAccent,
        secondaryContainer = accentContainer,
        onSecondaryContainer = onAccentContainer,
        tertiary = legibleAccent,
        onTertiary = onAccent,
        tertiaryContainer = accentContainer,
        onTertiaryContainer = onAccentContainer,
        surfaceTint = accent
    )
}

/** Black or white, whichever has the higher WCAG contrast ratio against this colour. */
private fun Color.contrastingContentColor(): Color =
    if (contrastRatio(Color.Black) >= contrastRatio(Color.White)) Color.Black else Color.White

/**
 * This accent blended toward white or black until it reads at the minimum contrast ratio on every
 * one of [backgrounds].
 */
private fun Color.legibleAccentOn(backgrounds: List<Color>): Color {
    if (backgrounds.all { background -> contrastRatio(background) >= MINIMUM_CONTRAST_RATIO }) return this
    val leastFavourableBackground: Color = backgrounds.minBy { background -> contrastRatio(background) }
    val target: Color = if (leastFavourableBackground.isDarkSurface()) Color.White else Color.Black
    var result: Color = this
    var blend: Float = 0f
    while (backgrounds.any { background -> result.contrastRatio(background) < MINIMUM_CONTRAST_RATIO } && blend < 1f) {
        blend = minOf(blend + CONTRAST_BLEND_STEP, 1f)
        result = lerp(this, target, blend)
    }
    return result
}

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
