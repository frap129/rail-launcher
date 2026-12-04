package feature.launcher

import core.data.launchables.model.LaunchableGroup
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class LauncherWallpaperDimTest {
    @Test
    fun `draws no Wallpaper scrim on Home`() {
        val inputUiState: LauncherUiState = createHomeState(favorites = emptyList())

        val actualDrawsWallpaperScrim: Boolean = inputUiState.drawsWallpaperScrim()

        assertFalse(actualDrawsWallpaperScrim)
    }

    @Test
    fun `draws the Wallpaper scrim behind the App List`() {
        val inputUiState: LauncherUiState = createAppListBrowsingState()

        val actualDrawsWallpaperScrim: Boolean = inputUiState.drawsWallpaperScrim()

        assertTrue(actualDrawsWallpaperScrim)
    }

    @Test
    fun `draws the Wallpaper scrim behind a Rail preview group`() {
        val inputUiState: LauncherUiState = LauncherUiState.AppList.Scrolling(
            group = LaunchableGroup.InitialGroup(label = "A", items = emptyList()),
            railIndex = 1,
            isEditingFavorites = false
        )

        val actualDrawsWallpaperScrim: Boolean = inputUiState.drawsWallpaperScrim()

        assertTrue(actualDrawsWallpaperScrim)
    }

    @Test
    fun `draws the Wallpaper scrim behind Search`() {
        val inputUiState: LauncherUiState = createSearchState()

        val actualDrawsWallpaperScrim: Boolean = inputUiState.drawsWallpaperScrim()

        assertTrue(actualDrawsWallpaperScrim)
    }

    @Test
    fun `draws no Wallpaper scrim while Loading`() {
        val actualDrawsWallpaperScrim: Boolean = LauncherUiState.Loading.drawsWallpaperScrim()

        assertFalse(actualDrawsWallpaperScrim)
    }
}
