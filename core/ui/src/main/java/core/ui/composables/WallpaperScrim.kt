package core.ui.composables

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color

/** The colour of the Wallpaper scrim Dim wallpaper draws over the wallpaper. */
private val WallpaperScrimColor: Color = Color.Black

/** The Wallpaper scrim colour at [alpha], shared by the scrim composable and the theme. */
internal fun wallpaperScrimColor(alpha: Float): Color = WallpaperScrimColor.copy(alpha = alpha)

/**
 * The Wallpaper scrim Dim wallpaper draws over the wallpaper behind the App List and Search, at
 * [alpha]. It draws nothing at an alpha of 0, so a Dim level of none leaves the wallpaper
 * undimmed.
 */
@Composable
fun WallpaperScrim(alpha: Float, modifier: Modifier = Modifier) {
    Box(modifier = modifier.fillMaxSize().background(wallpaperScrimColor(alpha = alpha)))
}
