package core.data.themes

import core.data.files.PRIVATE_FILE_TEMP_SUFFIX
import core.data.files.ZipArchive
import core.data.files.ZipRejection
import core.data.wallpapers.WALLPAPER_FILE_NAME
import core.data.wallpapers.WallpaperImportFailure
import core.data.wallpapers.normalizeWallpaperImage
import java.io.File
import java.io.FileOutputStream
import java.util.zip.ZipEntry

internal const val STAGED_WALLPAPER_SOURCE_NAME: String = "wallpaper-source$PRIVATE_FILE_TEMP_SUFFIX"

internal sealed interface WallpaperExtractionResult {
    data class Extracted(val stagedFile: File) : WallpaperExtractionResult

    data class Rejected(val rejection: ThemeImportRejection) : WallpaperExtractionResult
}

/** Validates the Manifest's wallpaper entry and stores a normalized copy in the import staging directory. */
internal fun extractManifestWallpaper(
    archive: ZipArchive,
    stagingDirectory: File,
    wallpaperEntryName: String,
    entriesByName: Map<String, ZipEntry>
): WallpaperExtractionResult {
    val entry: ZipEntry = entriesByName[wallpaperEntryName]
        ?: return WallpaperExtractionResult.Rejected(rejection = ThemeImportRejection.UNLOADABLE_WALLPAPER)
    val sourceFile: File = File(stagingDirectory, STAGED_WALLPAPER_SOURCE_NAME)
    try {
        val rejection: ZipRejection? = FileOutputStream(sourceFile).use { output: FileOutputStream ->
            archive.extractEntry(entry = entry, output = output)
        }
        if (rejection != null) {
            return WallpaperExtractionResult.Rejected(rejection = rejection.toThemeRejection())
        }
        val stagedFile: File = File(stagingDirectory, WALLPAPER_FILE_NAME)
        val failure: WallpaperImportFailure? = normalizeWallpaperImage(source = sourceFile, target = stagedFile, requireJpeg = true)
        if (failure != null) {
            stagedFile.delete()
            return WallpaperExtractionResult.Rejected(rejection = failure.toThemeRejection())
        }
        return WallpaperExtractionResult.Extracted(stagedFile = stagedFile)
    } finally {
        sourceFile.delete()
    }
}

private fun WallpaperImportFailure.toThemeRejection(): ThemeImportRejection = when (this) {
    WallpaperImportFailure.SAVE_FAILED -> ThemeImportRejection.READ_FAILED

    WallpaperImportFailure.TOO_LARGE,
    WallpaperImportFailure.NOT_AN_IMAGE,
    WallpaperImportFailure.READ_FAILED -> ThemeImportRejection.UNLOADABLE_WALLPAPER
}
