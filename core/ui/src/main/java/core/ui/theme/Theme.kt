package core.ui.theme

import android.content.Context
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.ProvidableCompositionLocal
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFontFamilyResolver
import androidx.compose.ui.text.font.FontFamily
import core.data.appearance.AccentColor
import core.data.appearance.AppearanceSettings
import core.data.appearance.FontId
import core.data.appearance.IAppearanceSettingsRepository
import core.data.appearance.TextColor
import core.data.appearance.ThemeMode
import core.data.fonts.IImportedFontStore
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.koin.compose.koinInject
import timber.log.Timber

private const val ACCENT_CONTAINER_ALPHA: Float = 0.16f
private const val MINIMUM_CONTRAST_RATIO: Float = 4.5f
private const val CONTRAST_BLEND_STEP: Float = 0.1f

/**
 * What AppTheme provides for one [AppearanceSettings]: the colour scheme, typography, the
 * Header and group marks' typography, the Text colour setting, the launcher text colour it
 * resolves to, the launcher row icon metrics and whether Rail hides the status bar on Home and
 * the App List.
 */
data class ResolvedAppearance(
    val colorScheme: ColorScheme,
    val typography: Typography,
    val decorativeTypography: Typography,
    val textColor: TextColor,
    val launcherTextColor: Color,
    val iconMetrics: LaunchableIconMetrics,
    val hideStatusBar: Boolean
)

/** The resolved appearance AppTheme provides to its content. */
val LocalResolvedAppearance: ProvidableCompositionLocal<ResolvedAppearance> = staticCompositionLocalOf {
    error("LocalResolvedAppearance is only provided by AppTheme")
}

/**
 * Resolves what AppTheme provides from [appearanceSettings], the wallpaper colour schemes, the
 * system dark state, [wallpaperColorHints] and [typography]. The Theme mode overrides the system,
 * so Always light stays light in night mode and Always dark stays dark in day mode, while Follow
 * the system picks the wallpaper scheme that matches. A stored Accent colour replaces the
 * wallpaper scheme's accent roles and keeps them legible on every surface role, while Material
 * You keeps the wallpaper scheme untouched. A stored Text colour keeps white or black, while
 * Automatic follows the live wallpaper hints, or the wallpaper scheme's contrast when they are
 * unknown. The Text size scales [typography] and [decorativeTypography] over the system font
 * size; the caller chooses [decorativeTypography] from the resolved Font ids. The Icon size sets
 * the launcher row icon metrics, and the Hide status bar setting carries through so the launcher
 * can stay clear of the transient bars.
 */
fun resolveAppearance(
    appearanceSettings: AppearanceSettings,
    isSystemDark: Boolean,
    wallpaperColorHints: Int?,
    wallpaperLightColorScheme: ColorScheme,
    wallpaperDarkColorScheme: ColorScheme,
    typography: Typography,
    decorativeTypography: Typography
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
    val launcherTextColor: Color = when (appearanceSettings.textColor) {
        TextColor.AUTOMATIC -> when (isWallpaperDarkTextSupported(wallpaperColorHints)) {
            true -> Color.Black
            false -> Color.White
            null -> wallpaperColorScheme.surface.contrastingContentColor()
        }

        TextColor.WHITE -> Color.White

        TextColor.BLACK -> Color.Black
    }
    val scaledTypography: Typography = typography.withTextSize(textSize = appearanceSettings.textSize)
    return ResolvedAppearance(
        colorScheme = colorScheme,
        typography = scaledTypography,
        decorativeTypography = decorativeTypography.withTextSize(textSize = appearanceSettings.textSize),
        textColor = appearanceSettings.textColor,
        launcherTextColor = launcherTextColor,
        iconMetrics = resolveLaunchableIconMetrics(iconSize = appearanceSettings.iconSize),
        hideStatusBar = appearanceSettings.hideStatusBar
    )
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
fun AppTheme(wallpaperColorHints: Int? = null, content: @Composable () -> Unit) {
    val appearanceSettingsRepository: IAppearanceSettingsRepository = koinInject()
    val importedFontStore: IImportedFontStore = koinInject()
    val appearanceSettings: AppearanceSettings? by appearanceSettingsRepository.appearanceSettings
        .collectAsState(initial = appearanceSettingsRepository.latestAppearanceSettings)
    val storedSettings: AppearanceSettings = appearanceSettings ?: return
    val appearanceFontIds: AppearanceFontIds = resolveAppearanceFontIds(
        fontId = storedSettings.fontId,
        decorativeFontId = storedSettings.decorativeFontId,
        twoFontMode = storedSettings.twoFontMode
    )
    val fontFamilyResolver: FontFamily.Resolver = LocalFontFamilyResolver.current
    val initialTypography: ResolvedTypography? = remember { resolveTypographyWithoutFiles(fontIds = appearanceFontIds) }
    val resolvedTypography: ResolvedTypography? by produceState(
        initialValue = initialTypography,
        appearanceFontIds,
        fontFamilyResolver
    ) {
        value = withContext(Dispatchers.IO) {
            resolveTypography(fontIds = appearanceFontIds) { fontId: FontId ->
                importedFontStore.loadTypography(fontId = fontId, fontFamilyResolver = fontFamilyResolver)
            }
        }
    }
    val fonts: ResolvedTypography = resolvedTypography ?: return
    val context: Context = LocalContext.current
    val wallpaperLightColorScheme: ColorScheme = remember(context, wallpaperColorHints) {
        dynamicLightColorScheme(context).copy(background = Color.Transparent)
    }
    val wallpaperDarkColorScheme: ColorScheme = remember(context, wallpaperColorHints) {
        dynamicDarkColorScheme(context).copy(background = Color.Transparent)
    }
    val isSystemDark: Boolean = isSystemInDarkTheme()
    val resolvedAppearance: ResolvedAppearance = remember(
        storedSettings,
        isSystemDark,
        wallpaperColorHints,
        wallpaperLightColorScheme,
        wallpaperDarkColorScheme,
        fonts
    ) {
        resolveAppearance(
            appearanceSettings = storedSettings,
            isSystemDark = isSystemDark,
            wallpaperColorHints = wallpaperColorHints,
            wallpaperLightColorScheme = wallpaperLightColorScheme,
            wallpaperDarkColorScheme = wallpaperDarkColorScheme,
            typography = fonts.typography,
            decorativeTypography = fonts.decorativeTypography
        )
    }
    MaterialTheme(
        colorScheme = resolvedAppearance.colorScheme,
        typography = resolvedAppearance.typography
    ) {
        CompositionLocalProvider(LocalResolvedAppearance provides resolvedAppearance, content = content)
    }
}

/** The typographies one Font pair resolves to: the main Font and the Decorative font. */
private data class ResolvedTypography(val typography: Typography, val decorativeTypography: Typography)

/** The typographies [fontIds] resolve to, resolving a Font shared by both slots once. */
private inline fun resolveTypography(fontIds: AppearanceFontIds, resolve: (FontId) -> Typography): ResolvedTypography {
    val typography: Typography = resolve(fontIds.main)
    return ResolvedTypography(
        typography = typography,
        decorativeTypography = if (fontIds.decorative == fontIds.main) typography else resolve(fontIds.decorative)
    )
}

/**
 * The typographies [fontIds] resolve to when neither is an Imported font, so the first frame can
 * draw without reading a file; null when an Imported font must be read first.
 */
private fun resolveTypographyWithoutFiles(fontIds: AppearanceFontIds): ResolvedTypography? =
    if (isImportedFont(fontId = fontIds.main) || isImportedFont(fontId = fontIds.decorative)) {
        null
    } else {
        resolveTypography(fontIds = fontIds) { fontId: FontId -> getTypography(fontId = fontId) }
    }

/**
 * The typography [fontId] draws in, from the Imported font file the store keeps for it, with its
 * typefaces loaded by [fontFamilyResolver] so the first text layout does not read the file.
 */
private suspend fun IImportedFontStore.loadTypography(fontId: FontId, fontFamilyResolver: FontFamily.Resolver): Typography {
    val typography: Typography = getTypography(fontId = fontId, importedFontFile = fontFile(fontId = fontId))
    val fontFamily: FontFamily = typography.bodyLarge.fontFamily ?: return typography
    return try {
        fontFamilyResolver.preload(fontFamily)
        typography
    } catch (exception: CancellationException) {
        throw exception
    } catch (exception: Exception) {
        Timber.e(exception, "Could not load the Font %s", fontId.value)
        getTypography(fontId = FontId.SYSTEM)
    }
}
