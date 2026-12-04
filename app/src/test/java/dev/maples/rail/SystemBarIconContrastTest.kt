package dev.maples.rail

import android.app.WallpaperColors
import core.data.appearance.DimLevel
import core.data.appearance.TextColor
import core.lifecycle.DimWallpaper
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class SystemBarIconContrastTest {
    @Test
    fun `uses dark icons on a light wallpaper`() {
        val inputIsWallpaperBacked: Boolean = true
        val inputIsSurfaceDark: Boolean = false
        val inputColorHints: Int = WallpaperColors.HINT_SUPPORTS_DARK_TEXT
        val inputIsNightMode: Boolean = true

        val actualUseDarkIcons: Boolean = shouldUseDarkSystemBarIcons(
            isWallpaperBacked = inputIsWallpaperBacked,
            isSurfaceDark = inputIsSurfaceDark,
            textColor = TextColor.AUTOMATIC,
            wallpaperColorHints = inputColorHints,
            isNightMode = inputIsNightMode,
            dimWallpaper = DimWallpaper(dimLevel = DimLevel.DEFAULT, isDimmedSurfaceShown = false)
        )

        assertTrue(actualUseDarkIcons)
    }

    @Test
    fun `uses light icons over a light wallpaper while the App List is dimmed`() {
        val inputIsWallpaperBacked: Boolean = true
        val inputIsSurfaceDark: Boolean = false
        val inputColorHints: Int = WallpaperColors.HINT_SUPPORTS_DARK_TEXT
        val inputIsNightMode: Boolean = true

        val actualUseDarkIcons: Boolean = shouldUseDarkSystemBarIcons(
            isWallpaperBacked = inputIsWallpaperBacked,
            isSurfaceDark = inputIsSurfaceDark,
            textColor = TextColor.AUTOMATIC,
            wallpaperColorHints = inputColorHints,
            isNightMode = inputIsNightMode,
            dimWallpaper = DimWallpaper(dimLevel = DimLevel(60), isDimmedSurfaceShown = true)
        )

        assertFalse(actualUseDarkIcons)
    }

    @Test
    fun `uses dark icons over a light wallpaper on Home under a strong Dim level`() {
        val inputIsWallpaperBacked: Boolean = true
        val inputIsSurfaceDark: Boolean = false
        val inputColorHints: Int = WallpaperColors.HINT_SUPPORTS_DARK_TEXT
        val inputIsNightMode: Boolean = true

        val actualUseDarkIcons: Boolean = shouldUseDarkSystemBarIcons(
            isWallpaperBacked = inputIsWallpaperBacked,
            isSurfaceDark = inputIsSurfaceDark,
            textColor = TextColor.AUTOMATIC,
            wallpaperColorHints = inputColorHints,
            isNightMode = inputIsNightMode,
            dimWallpaper = DimWallpaper(dimLevel = DimLevel(60), isDimmedSurfaceShown = false)
        )

        assertTrue(actualUseDarkIcons)
    }

    @Test
    fun `uses dark icons over a light wallpaper under a weak Dim level`() {
        val inputIsWallpaperBacked: Boolean = true
        val inputIsSurfaceDark: Boolean = false
        val inputColorHints: Int = WallpaperColors.HINT_SUPPORTS_DARK_TEXT
        val inputIsNightMode: Boolean = true

        val actualUseDarkIcons: Boolean = shouldUseDarkSystemBarIcons(
            isWallpaperBacked = inputIsWallpaperBacked,
            isSurfaceDark = inputIsSurfaceDark,
            textColor = TextColor.AUTOMATIC,
            wallpaperColorHints = inputColorHints,
            isNightMode = inputIsNightMode,
            dimWallpaper = DimWallpaper(dimLevel = DimLevel(30), isDimmedSurfaceShown = true)
        )

        assertTrue(actualUseDarkIcons)
    }

    @Test
    fun `uses light icons over a dark wallpaper while dimmed`() {
        val inputIsWallpaperBacked: Boolean = true
        val inputIsSurfaceDark: Boolean = false
        val inputColorHints: Int = WallpaperColors.HINT_SUPPORTS_DARK_THEME
        val inputIsNightMode: Boolean = false

        val actualUseDarkIcons: Boolean = shouldUseDarkSystemBarIcons(
            isWallpaperBacked = inputIsWallpaperBacked,
            isSurfaceDark = inputIsSurfaceDark,
            textColor = TextColor.AUTOMATIC,
            wallpaperColorHints = inputColorHints,
            isNightMode = inputIsNightMode,
            dimWallpaper = DimWallpaper(dimLevel = DimLevel(60), isDimmedSurfaceShown = true)
        )

        assertFalse(actualUseDarkIcons)
    }

    @Test
    fun `uses light icons on a dark wallpaper`() {
        val inputIsWallpaperBacked: Boolean = true
        val inputIsSurfaceDark: Boolean = false
        val inputColorHints: Int = WallpaperColors.HINT_SUPPORTS_DARK_THEME
        val inputIsNightMode: Boolean = false

        val actualUseDarkIcons: Boolean = shouldUseDarkSystemBarIcons(
            isWallpaperBacked = inputIsWallpaperBacked,
            isSurfaceDark = inputIsSurfaceDark,
            textColor = TextColor.AUTOMATIC,
            wallpaperColorHints = inputColorHints,
            isNightMode = inputIsNightMode,
            dimWallpaper = DimWallpaper(dimLevel = DimLevel.DEFAULT, isDimmedSurfaceShown = false)
        )

        assertFalse(actualUseDarkIcons)
    }

    @Test
    fun `uses dark icons when the wallpaper supports both dark text and a dark theme`() {
        val inputIsWallpaperBacked: Boolean = true
        val inputIsSurfaceDark: Boolean = false
        val inputColorHints: Int =
            WallpaperColors.HINT_SUPPORTS_DARK_TEXT or WallpaperColors.HINT_SUPPORTS_DARK_THEME
        val inputIsNightMode: Boolean = true

        val actualUseDarkIcons: Boolean = shouldUseDarkSystemBarIcons(
            isWallpaperBacked = inputIsWallpaperBacked,
            isSurfaceDark = inputIsSurfaceDark,
            textColor = TextColor.AUTOMATIC,
            wallpaperColorHints = inputColorHints,
            isNightMode = inputIsNightMode,
            dimWallpaper = DimWallpaper(dimLevel = DimLevel.DEFAULT, isDimmedSurfaceShown = false)
        )

        assertTrue(actualUseDarkIcons)
    }

    @Test
    fun `uses light icons when the wallpaper has no color hints`() {
        val inputIsWallpaperBacked: Boolean = true
        val inputIsSurfaceDark: Boolean = false
        val inputColorHints: Int = 0
        val inputIsNightMode: Boolean = false

        val actualUseDarkIcons: Boolean = shouldUseDarkSystemBarIcons(
            isWallpaperBacked = inputIsWallpaperBacked,
            isSurfaceDark = inputIsSurfaceDark,
            textColor = TextColor.AUTOMATIC,
            wallpaperColorHints = inputColorHints,
            isNightMode = inputIsNightMode,
            dimWallpaper = DimWallpaper(dimLevel = DimLevel.DEFAULT, isDimmedSurfaceShown = false)
        )

        assertFalse(actualUseDarkIcons)
    }

    @Test
    fun `falls back to dark icons on the launcher in light mode when the wallpaper colors are unknown`() {
        val inputIsWallpaperBacked: Boolean = true
        val inputIsSurfaceDark: Boolean = false
        val inputColorHints: Int? = null
        val inputIsNightMode: Boolean = false

        val actualUseDarkIcons: Boolean = shouldUseDarkSystemBarIcons(
            isWallpaperBacked = inputIsWallpaperBacked,
            isSurfaceDark = inputIsSurfaceDark,
            textColor = TextColor.AUTOMATIC,
            wallpaperColorHints = inputColorHints,
            isNightMode = inputIsNightMode,
            dimWallpaper = DimWallpaper(dimLevel = DimLevel.DEFAULT, isDimmedSurfaceShown = false)
        )

        assertTrue(actualUseDarkIcons)
    }

    @Test
    fun `falls back to light icons on the launcher in night mode when the wallpaper colors are unknown`() {
        val inputIsWallpaperBacked: Boolean = true
        val inputIsSurfaceDark: Boolean = false
        val inputColorHints: Int? = null
        val inputIsNightMode: Boolean = true

        val actualUseDarkIcons: Boolean = shouldUseDarkSystemBarIcons(
            isWallpaperBacked = inputIsWallpaperBacked,
            isSurfaceDark = inputIsSurfaceDark,
            textColor = TextColor.AUTOMATIC,
            wallpaperColorHints = inputColorHints,
            isNightMode = inputIsNightMode,
            dimWallpaper = DimWallpaper(dimLevel = DimLevel.DEFAULT, isDimmedSurfaceShown = false)
        )

        assertFalse(actualUseDarkIcons)
    }

    @Test
    fun `uses light icons over an opaque dark surface`() {
        val inputIsWallpaperBacked: Boolean = false
        val inputIsSurfaceDark: Boolean = true
        val inputColorHints: Int = WallpaperColors.HINT_SUPPORTS_DARK_TEXT
        val inputIsNightMode: Boolean = false

        val actualUseDarkIcons: Boolean = shouldUseDarkSystemBarIcons(
            isWallpaperBacked = inputIsWallpaperBacked,
            isSurfaceDark = inputIsSurfaceDark,
            textColor = TextColor.AUTOMATIC,
            wallpaperColorHints = inputColorHints,
            isNightMode = inputIsNightMode,
            dimWallpaper = DimWallpaper(dimLevel = DimLevel.DEFAULT, isDimmedSurfaceShown = false)
        )

        assertFalse(actualUseDarkIcons)
    }

    @Test
    fun `uses dark icons over an opaque light surface`() {
        val inputIsWallpaperBacked: Boolean = false
        val inputIsSurfaceDark: Boolean = false
        val inputColorHints: Int = WallpaperColors.HINT_SUPPORTS_DARK_THEME
        val inputIsNightMode: Boolean = true

        val actualUseDarkIcons: Boolean = shouldUseDarkSystemBarIcons(
            isWallpaperBacked = inputIsWallpaperBacked,
            isSurfaceDark = inputIsSurfaceDark,
            textColor = TextColor.AUTOMATIC,
            wallpaperColorHints = inputColorHints,
            isNightMode = inputIsNightMode,
            dimWallpaper = DimWallpaper(dimLevel = DimLevel.DEFAULT, isDimmedSurfaceShown = false)
        )

        assertTrue(actualUseDarkIcons)
    }

    @Test
    fun `keeps dark icons over a light wallpaper when the Text colour is white`() {
        val inputIsWallpaperBacked: Boolean = true
        val inputIsSurfaceDark: Boolean = false
        val inputTextColor: TextColor = TextColor.WHITE
        val inputColorHints: Int = WallpaperColors.HINT_SUPPORTS_DARK_TEXT
        val inputIsNightMode: Boolean = false

        val actualUseDarkIcons: Boolean = shouldUseDarkSystemBarIcons(
            isWallpaperBacked = inputIsWallpaperBacked,
            isSurfaceDark = inputIsSurfaceDark,
            textColor = inputTextColor,
            wallpaperColorHints = inputColorHints,
            isNightMode = inputIsNightMode,
            dimWallpaper = DimWallpaper(dimLevel = DimLevel.DEFAULT, isDimmedSurfaceShown = false)
        )

        assertTrue(actualUseDarkIcons)
    }

    @Test
    fun `keeps light icons over a dark wallpaper when the Text colour is black`() {
        val inputIsWallpaperBacked: Boolean = true
        val inputIsSurfaceDark: Boolean = false
        val inputTextColor: TextColor = TextColor.BLACK
        val inputColorHints: Int = WallpaperColors.HINT_SUPPORTS_DARK_THEME
        val inputIsNightMode: Boolean = true

        val actualUseDarkIcons: Boolean = shouldUseDarkSystemBarIcons(
            isWallpaperBacked = inputIsWallpaperBacked,
            isSurfaceDark = inputIsSurfaceDark,
            textColor = inputTextColor,
            wallpaperColorHints = inputColorHints,
            isNightMode = inputIsNightMode,
            dimWallpaper = DimWallpaper(dimLevel = DimLevel.DEFAULT, isDimmedSurfaceShown = false)
        )

        assertFalse(actualUseDarkIcons)
    }

    @Test
    fun `uses light icons for white text when the wallpaper has no color hints`() {
        val inputIsWallpaperBacked: Boolean = true
        val inputIsSurfaceDark: Boolean = false
        val inputTextColor: TextColor = TextColor.WHITE
        val inputColorHints: Int? = null
        val inputIsNightMode: Boolean = true

        val actualUseDarkIcons: Boolean = shouldUseDarkSystemBarIcons(
            isWallpaperBacked = inputIsWallpaperBacked,
            isSurfaceDark = inputIsSurfaceDark,
            textColor = inputTextColor,
            wallpaperColorHints = inputColorHints,
            isNightMode = inputIsNightMode,
            dimWallpaper = DimWallpaper(dimLevel = DimLevel.DEFAULT, isDimmedSurfaceShown = false)
        )

        assertFalse(actualUseDarkIcons)
    }

    @Test
    fun `uses dark icons for black text when the wallpaper has no color hints`() {
        val inputIsWallpaperBacked: Boolean = true
        val inputIsSurfaceDark: Boolean = false
        val inputTextColor: TextColor = TextColor.BLACK
        val inputColorHints: Int? = null
        val inputIsNightMode: Boolean = false

        val actualUseDarkIcons: Boolean = shouldUseDarkSystemBarIcons(
            isWallpaperBacked = inputIsWallpaperBacked,
            isSurfaceDark = inputIsSurfaceDark,
            textColor = inputTextColor,
            wallpaperColorHints = inputColorHints,
            isNightMode = inputIsNightMode,
            dimWallpaper = DimWallpaper(dimLevel = DimLevel.DEFAULT, isDimmedSurfaceShown = false)
        )

        assertTrue(actualUseDarkIcons)
    }

    @Test
    fun `ignores the Text colour over an opaque surface`() {
        val inputIsWallpaperBacked: Boolean = false
        val inputIsSurfaceDark: Boolean = true
        val inputTextColor: TextColor = TextColor.BLACK
        val inputColorHints: Int? = null
        val inputIsNightMode: Boolean = false

        val actualUseDarkIcons: Boolean = shouldUseDarkSystemBarIcons(
            isWallpaperBacked = inputIsWallpaperBacked,
            isSurfaceDark = inputIsSurfaceDark,
            textColor = inputTextColor,
            wallpaperColorHints = inputColorHints,
            isNightMode = inputIsNightMode,
            dimWallpaper = DimWallpaper(dimLevel = DimLevel.DEFAULT, isDimmedSurfaceShown = false)
        )

        assertFalse(actualUseDarkIcons)
    }
}
