package core.data.themes

import android.content.Context
import core.data.files.ZipArchive
import core.data.files.ZipArchiveReader
import core.data.files.ZipOpenResult
import core.data.files.ZipReadLog
import core.data.testing.TEST_SDK
import core.data.testing.createWallpaperImageFile
import core.data.testing.createZip
import core.data.wallpapers.WALLPAPER_FILE_NAME
import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@Config(manifest = Config.NONE, sdk = [TEST_SDK])
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class ThemeImportWallpaperTest {
    private val context: Context = RuntimeEnvironment.getApplication()

    @Test
    fun `a valid wallpaper Rail cannot store does not blame the Theme file's wallpaper`() {
        val inputImage: ByteArray = createWallpaperImageFile(directory = context.cacheDir).readBytes()
        val inputStagingDirectory: File = File(context.cacheDir, "blocked-staging")
        File(inputStagingDirectory, "$WALLPAPER_FILE_NAME/child").mkdirs()

        val actualResult: WallpaperExtractionResult = openArchive(wallpaper = inputImage).use { archive: ZipArchive ->
            extractManifestWallpaper(
                archive = archive,
                stagingDirectory = inputStagingDirectory,
                wallpaperEntryName = ThemeFileFormat.WALLPAPER_ENTRY,
                entriesByName = archive.entries.associateBy { entry -> entry.name }
            )
        }

        assertEquals(WallpaperExtractionResult.Rejected(rejection = ThemeImportRejection.READ_FAILED), actualResult)
    }

    private fun openArchive(wallpaper: ByteArray): ZipArchive {
        val reader: ZipArchiveReader = ZipArchiveReader(
            context = context,
            readFilePrefix = THEME_READ_FILE_PREFIX,
            maxFileSizeBytes = ThemeFileFormat.MAX_FILE_SIZE_BYTES,
            maxEntryCount = ThemeFileFormat.MAX_ENTRY_COUNT,
            log = ZipReadLog(formatName = "Theme", includesCause = false)
        )
        val inputZip: ByteArray = createZip(entries = listOf(ThemeFileFormat.WALLPAPER_ENTRY to wallpaper))
        return (reader.open(input = inputZip.inputStream()) as ZipOpenResult.Ready).archive
    }
}
