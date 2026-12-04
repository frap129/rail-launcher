package core.ui.theme

import android.app.WallpaperColors
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.ProvidableCompositionLocal
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color

/** The Text colour for launcher text over the wallpaper, or null on a surface that does not show it. */
val LocalLauncherTextColor: ProvidableCompositionLocal<Color?> = staticCompositionLocalOf { null }

/** The colour for text drawn over the wallpaper, falling back to the theme's onSurface elsewhere. */
@Composable
fun launcherTextColor(): Color = LocalLauncherTextColor.current ?: MaterialTheme.colorScheme.onSurface

/**
 * Provides the resolved launcher text colour to [content], for the wallpaper-backed launcher
 * surfaces only. Pass [isDimmed] on the App List and Search so text reads over the Wallpaper
 * scrim. Pop-ups, sheets and every other surface keep the theme's onSurface.
 */
@Composable
fun ProvideLauncherTextColor(isDimmed: Boolean = false, content: @Composable () -> Unit) {
    val resolvedAppearance: ResolvedAppearance = LocalResolvedAppearance.current
    val launcherTextColor: Color = if (isDimmed) {
        resolvedAppearance.dimmedLauncherTextColor
    } else {
        resolvedAppearance.launcherTextColor
    }
    CompositionLocalProvider(LocalLauncherTextColor provides launcherTextColor, content = content)
}

/** Whether [wallpaperColorHints] say the wallpaper is light enough for dark text; null when unknown. */
fun isWallpaperDarkTextSupported(wallpaperColorHints: Int?): Boolean? =
    wallpaperColorHints?.let { hints -> (hints and WallpaperColors.HINT_SUPPORTS_DARK_TEXT) != 0 }
