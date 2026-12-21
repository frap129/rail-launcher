package core.ui.themes

import android.app.WallpaperColors
import android.content.res.Configuration
import android.graphics.Bitmap
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import core.data.images.decodeImageAtTargetSize
import java.io.File
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import timber.log.Timber

/** The wallpaper a Theme preview draws behind its mock Home. */
sealed interface ThemeWallpaperPreview {
    data object None : ThemeWallpaperPreview

    data object Loading : ThemeWallpaperPreview

    data class Ready(val bitmap: ImageBitmap, val wallpaperColorHints: Int?) : ThemeWallpaperPreview

    data object Unavailable : ThemeWallpaperPreview
}

/**
 * Loads [file]'s wallpaper off the main thread, downsampled to the preview's size. Returns
 * [ThemeWallpaperPreview.None] when [hasWallpaper] is false and
 * [ThemeWallpaperPreview.Unavailable] when a wallpaper is expected but its file is missing or
 * cannot be decoded.
 */
@Composable
fun rememberThemeWallpaperPreview(file: File?, hasWallpaper: Boolean): ThemeWallpaperPreview {
    val configuration: Configuration = LocalConfiguration.current
    val density: Density = LocalDensity.current
    val targetWidthPx: Int = with(density) { configuration.screenWidthDp.dp.roundToPx() }
    val targetHeightPx: Int = with(density) { configuration.screenHeightDp.dp.roundToPx() }
    val initialPreview: ThemeWallpaperPreview = when {
        !hasWallpaper -> ThemeWallpaperPreview.None
        file == null -> ThemeWallpaperPreview.Unavailable
        else -> ThemeWallpaperPreview.Loading
    }
    val preview: ThemeWallpaperPreview by produceState(
        initialValue = initialPreview,
        file,
        hasWallpaper,
        targetWidthPx,
        targetHeightPx
    ) {
        value = if (hasWallpaper && file != null) {
            withContext(Dispatchers.IO) {
                loadWallpaperPreview(file = file, targetWidth = targetWidthPx, targetHeight = targetHeightPx)
            }
        } else {
            initialPreview
        }
    }
    return preview
}

/** Decodes [file] downsampled for a [targetWidth] x [targetHeight] preview, returning [ThemeWallpaperPreview.Unavailable] when it cannot be decoded. */
internal fun loadWallpaperPreview(file: File, targetWidth: Int, targetHeight: Int): ThemeWallpaperPreview {
    val bitmap: Bitmap = decodeDownsampledWallpaper(file = file, targetWidth = targetWidth, targetHeight = targetHeight)
        ?: return ThemeWallpaperPreview.Unavailable
    val colorHints: Int? = runCatching { WallpaperColors.fromBitmap(bitmap)?.colorHints }
        .onFailure { Timber.w("Could not read the Theme wallpaper's colour hints") }
        .getOrNull()
    return ThemeWallpaperPreview.Ready(bitmap = bitmap.asImageBitmap(), wallpaperColorHints = colorHints)
}

/** Decodes [file] at the power-of-two sample size that fits a [targetWidth] x [targetHeight] surface, or null when incomplete or undecodable. */
internal fun decodeDownsampledWallpaper(file: File, targetWidth: Int, targetHeight: Int): Bitmap? {
    if (!file.isFile) return null
    return try {
        decodeImageAtTargetSize(file = file, targetWidth = targetWidth, targetHeight = targetHeight)
    } catch (_: Exception) {
        Timber.w("Could not decode the Theme wallpaper for its preview")
        null
    }
}
