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
import core.data.appearance.DimLevel
import core.data.appearance.FontId
import core.data.appearance.IAppearanceSettingsRepository
import core.data.appearance.TextColor
import core.data.appearance.isImportedFont
import core.data.fonts.IImportedFontStore
import core.ui.composables.wallpaperScrimColor
import java.io.File
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.koin.compose.koinInject
import timber.log.Timber

private const val ACCENT_CONTAINER_ALPHA: Float = 0.16f
private const val MINIMUM_CONTRAST_RATIO: Float = 4.5f
private const val CONTRAST_BLEND_STEP: Float = 0.1f

/**
 * The sRGB colour of a wallpaper at the dimmest relative luminance the system reports as
 * supporting dark text (0.5), so Automatic launcher text and system bar icons can stay legible
 * under the Wallpaper scrim without knowing the wallpaper's exact colour.
 */
private val DARK_TEXT_WALLPAPER_COLOR: Color = Color(red = 0.735f, green = 0.735f, blue = 0.735f)

/**
 * What AppTheme provides for one [AppearanceSettings]: the colour scheme, typography, the
 * Header and group marks' typography, the Text colour setting, the launcher text colours it
 * resolves to over the undimmed wallpaper and over the Wallpaper scrim, the launcher row icon
 * metrics, the alpha of the Wallpaper scrim Dim wallpaper draws behind the App List and Search,
 * and whether Rail hides the status bar on Home and the App List.
 */
data class ResolvedAppearance(
    val colorScheme: ColorScheme,
    val typography: Typography,
    val decorativeTypography: Typography,
    val textColor: TextColor,
    val launcherTextColor: Color,
    val dimmedLauncherTextColor: Color,
    val iconMetrics: LaunchableIconMetrics,
    val wallpaperScrimAlpha: Float,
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
 * unknown, and turns light once the Dim level makes light content the more legible choice on the
 * dimmed surfaces. The Text size scales [typography] and [decorativeTypography] over the system
 * font size; the caller chooses [decorativeTypography] from the resolved Font ids. The Icon size
 * sets the launcher row icon metrics, the Dim level sets the Wallpaper scrim alpha, and the Hide
 * status bar setting carries through so the launcher can stay clear of the transient bars.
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
    val wallpaperColorScheme: ColorScheme =
        if (appearanceSettings.themeMode.isDark(isSystemDark = isSystemDark)) wallpaperDarkColorScheme else wallpaperLightColorScheme
    val colorScheme: ColorScheme = when (val accentColor = appearanceSettings.accentColor) {
        AccentColor.MaterialYou -> wallpaperColorScheme
        is AccentColor.Custom -> wallpaperColorScheme.withAccentColor(accentColor = accentColor)
    }
    val launcherTextColor: Color = resolveLauncherTextColor(
        textColor = appearanceSettings.textColor,
        wallpaperColorHints = wallpaperColorHints,
        wallpaperColorScheme = wallpaperColorScheme,
        dimLevel = DimLevel.DEFAULT
    )
    val dimmedLauncherTextColor: Color = resolveLauncherTextColor(
        textColor = appearanceSettings.textColor,
        wallpaperColorHints = wallpaperColorHints,
        wallpaperColorScheme = wallpaperColorScheme,
        dimLevel = appearanceSettings.dimLevel
    )
    val scaledTypography: Typography = typography.withTextSize(textSize = appearanceSettings.textSize)
    return ResolvedAppearance(
        colorScheme = colorScheme,
        typography = scaledTypography,
        decorativeTypography = decorativeTypography.withTextSize(textSize = appearanceSettings.textSize),
        textColor = appearanceSettings.textColor,
        launcherTextColor = launcherTextColor,
        dimmedLauncherTextColor = dimmedLauncherTextColor,
        iconMetrics = resolveLaunchableIconMetrics(iconSize = appearanceSettings.iconSize),
        wallpaperScrimAlpha = appearanceSettings.dimLevel.fraction,
        hideStatusBar = appearanceSettings.hideStatusBar
    )
}

/**
 * Whether dark content, such as Automatic launcher text or system bar icons, has a higher WCAG
 * contrast than light content on a wallpaper that supports dark text, dimmed by [dimLevel]. It
 * assumes the dimmest wallpaper the hint allows, so a stronger Dim level turns content light
 * before a brighter wallpaper would need it.
 */
private fun isDarkContentMoreLegibleOnDimmedWallpaper(dimLevel: DimLevel): Boolean =
    DARK_TEXT_WALLPAPER_COLOR.withWallpaperScrim(dimLevel = dimLevel).contrastingContentColor() == Color.Black

/**
 * Whether dark content, such as Automatic launcher text or system bar icons, is the legible choice
 * over the wallpaper dimmed by [dimLevel], from its [wallpaperColorHints]; null when the hints are
 * unknown, so the caller decides.
 */
fun isDarkContentLegibleOnWallpaper(wallpaperColorHints: Int?, dimLevel: DimLevel): Boolean? =
    isWallpaperDarkTextSupported(wallpaperColorHints)?.let { isDarkTextSupported: Boolean ->
        isDarkTextSupported && isDarkContentMoreLegibleOnDimmedWallpaper(dimLevel = dimLevel)
    }

/** The colour Automatic launcher text draws in over the wallpaper at [dimLevel]. */
private fun resolveLauncherTextColor(
    textColor: TextColor,
    wallpaperColorHints: Int?,
    wallpaperColorScheme: ColorScheme,
    dimLevel: DimLevel
): Color = when (textColor) {
    TextColor.AUTOMATIC -> when (isDarkContentLegibleOnWallpaper(wallpaperColorHints = wallpaperColorHints, dimLevel = dimLevel)) {
        true -> Color.Black
        false -> Color.White
        null -> wallpaperColorScheme.surface.withWallpaperScrim(dimLevel = dimLevel).contrastingContentColor()
    }

    TextColor.WHITE -> Color.White

    TextColor.BLACK -> Color.Black
}

/** This colour with the Wallpaper scrim composited over it at [dimLevel]. */
private fun Color.withWallpaperScrim(dimLevel: DimLevel): Color = wallpaperScrimColor(alpha = dimLevel.fraction).compositeOver(this)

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
    AppTheme(
        appearanceSettings = storedSettings,
        wallpaperColorHints = wallpaperColorHints,
        importedFontStore = importedFontStore,
        content = content
    )
}

/**
 * Draws [content] with [appearanceSettings]'s colour scheme, fonts, Text colour, Text size, Icon
 * size, Dim level and Hide status bar, loading Imported font files from [importedFontStore]. It
 * reads no live Appearance settings, so a Theme preview can draw its snapshot through it.
 */
@Composable
fun AppTheme(
    appearanceSettings: AppearanceSettings,
    wallpaperColorHints: Int? = null,
    importedFontStore: IImportedFontStore = koinInject(),
    previewFontFiles: Map<FontId, File> = emptyMap(),
    content: @Composable () -> Unit
) {
    val appearanceFontIds: AppearanceFontIds = resolveAppearanceFontIds(
        fontId = appearanceSettings.fontId,
        decorativeFontId = appearanceSettings.decorativeFontId,
        twoFontMode = appearanceSettings.twoFontMode
    )
    val fontFamilyResolver: FontFamily.Resolver = LocalFontFamilyResolver.current
    val initialTypography: ResolvedTypography? = remember { resolveTypographyWithoutFiles(fontIds = appearanceFontIds) }
    val resolvedTypography: ResolvedTypography? by produceState(
        initialValue = initialTypography,
        appearanceFontIds,
        fontFamilyResolver,
        importedFontStore,
        previewFontFiles
    ) {
        value = withContext(Dispatchers.IO) {
            resolveTypography(fontIds = appearanceFontIds) { fontId: FontId ->
                val importedFontFile: File? = previewFontFiles[fontId] ?: importedFontStore.fontFile(fontId = fontId)
                loadTypography(
                    fontId = fontId,
                    fontFamilyResolver = fontFamilyResolver,
                    importedFontFile = importedFontFile
                )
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
        appearanceSettings,
        isSystemDark,
        wallpaperColorHints,
        wallpaperLightColorScheme,
        wallpaperDarkColorScheme,
        fonts
    ) {
        resolveAppearance(
            appearanceSettings = appearanceSettings,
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
 * The typography [fontId] draws in, from [importedFontFile] the store or a Theme preview keeps
 * for it, with its typefaces loaded by [fontFamilyResolver] so the first text layout does not
 * read the file.
 */
private suspend fun loadTypography(fontId: FontId, fontFamilyResolver: FontFamily.Resolver, importedFontFile: File?): Typography {
    val typography: Typography = getTypography(fontId = fontId, importedFontFile = importedFontFile)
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
