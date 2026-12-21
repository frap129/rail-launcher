package core.data.themes

import core.data.files.FileShareRequest
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.StateFlow

/** Writes a saved Theme as a `.rlt` file in Downloads and asks the UI to share it when sharing. */
interface IThemeExportRepository {
    /** Whether a Theme file is being written, and the last Theme file, write failure or share failure. */
    val state: StateFlow<ThemeExportState>

    /** Requests to show a written Theme file in the system share sheet, delivered only while the UI collects. */
    val shareRequests: Flow<FileShareRequest>

    /** Starts writing the saved [theme]'s stored snapshot to a timestamped `.rlt` file in Downloads. */
    fun saveThemeToFile(theme: Theme)

    /** Starts writing the saved [theme]'s stored snapshot to Downloads and asks the UI to share it. */
    fun shareTheme(theme: Theme)

    /** Records that the written Theme file could not be shown in the system share sheet. */
    fun reportShareFailure()
}

/** What the Theme export repository last did. */
sealed interface ThemeExportState {
    data object Idle : ThemeExportState

    data object Running : ThemeExportState

    /** The Theme file named [displayName] is in Downloads, leaving out [leftOutFontNames] and the wallpaper when [isWallpaperLeftOut]. */
    data class Written(val displayName: String, val leftOutFontNames: List<String>, val isWallpaperLeftOut: Boolean) :
        ThemeExportState

    data object Failed : ThemeExportState

    /** The Theme file is in Downloads, but the system share sheet could not open for it. */
    data class ShareFailed(val leftOutFontNames: List<String>, val isWallpaperLeftOut: Boolean) : ThemeExportState
}
