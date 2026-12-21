package core.data.wallpapers

import android.net.Uri
import core.data.themes.ThemeWallpaper
import java.io.File

/** The outcome of importing a picked or staged wallpaper image into a private draft file. */
sealed interface WallpaperImportResult {
    data class Imported(val fileName: String) : WallpaperImportResult

    data class Rejected(val failure: WallpaperImportFailure) : WallpaperImportResult
}

/**
 * Stores Theme wallpaper images in Rail's private files: normalized JPEG files under `filesDir`
 * for saved Themes and cache draft files for the editor until it saves or discards them.
 */
interface IThemeWallpaperStore {
    /**
     * Copies [uri]'s image into a new generated draft file, refusing images over Rail's byte or
     * pixel limits or that do not decode. Draft files older than the draft lifetime are removed,
     * except the ones this process picked or retained.
     */
    suspend fun importPickedImage(uri: Uri): WallpaperImportResult

    /** The existing file of [wallpaper], or null when its name is unsafe or the file is missing. */
    fun file(wallpaper: ThemeWallpaper): File?

    /** The existing file of [wallpaper] when it is a complete, usable image, else null. */
    suspend fun usableFile(wallpaper: ThemeWallpaper): File?

    /** Copies a validated normalized [source] image into a new stored wallpaper file, or returns null when it cannot. */
    suspend fun persistFile(source: File): ThemeWallpaper.Stored?

    /** Deletes the stored wallpaper file [wallpaper]. */
    suspend fun deleteStored(wallpaper: ThemeWallpaper.Stored)

    /**
     * Protects the draft file [fileName], which an earlier process picked and an editor restored,
     * from age cleanup until [deleteDraft], as every draft this process picked already is.
     */
    fun retainDraft(fileName: String)

    /** Deletes the draft file [fileName], if it exists. */
    fun deleteDraft(fileName: String)

    /** Deletes every stored wallpaper file whose name is not in [keepFileNames]. */
    suspend fun pruneStored(keepFileNames: Set<String>)
}

/** Deletes [wallpaper]'s file when it is an unsaved draft, leaving a stored wallpaper alone. */
fun IThemeWallpaperStore.deleteUnsavedWallpaper(wallpaper: ThemeWallpaper?) {
    if (wallpaper is ThemeWallpaper.Draft) deleteDraft(fileName = wallpaper.fileName)
}
