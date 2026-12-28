package core.data.themes

import android.content.ContentResolver
import android.content.Context
import android.net.Uri
import android.os.Environment
import android.provider.MediaStore
import app.cash.turbine.test
import core.data.appearance.FontId
import core.data.files.FileShareRequest
import core.data.files.IDownloadsFileWriterImpl
import core.data.fonts.IImportedFontStore
import core.data.testing.EXPECTED_DOWNLOADS_ENTRY_MIME_TYPE
import core.data.testing.FontDirectoryRule
import core.data.testing.TEST_CORRUPT_FONT_BYTES
import core.data.testing.TEST_DOWNLOADS_URI
import core.data.testing.TEST_FONT_BYTES
import core.data.testing.TEST_IMPORTED_FONT_ID
import core.data.testing.TEST_IMPORTED_FONT_NAME
import core.data.testing.TEST_SDK
import core.data.testing.TEST_SECOND_IMPORTED_FONT_ID
import core.data.testing.TEST_SECOND_IMPORTED_FONT_NAME
import core.data.testing.TEST_SINGLE_FONT_ZIP_SIZE_BYTES
import core.data.testing.TEST_SMALL_THEME_FILE_LIMIT_BYTES
import core.data.testing.TEST_THEME_FILE_BASE_ENTRIES
import core.data.testing.TEST_THEME_FILE_CREATED_AT
import core.data.testing.TEST_THEME_NAME
import core.data.testing.TEST_TWO_FONT_SNAPSHOT
import core.data.testing.TEST_WALLPAPER_STORED_NAME
import core.data.testing.TimberLogRecorder
import core.data.testing.createClockReading
import core.data.testing.createClockSourceMock
import core.data.testing.createDownloadsContext
import core.data.testing.createImportedFontStoreMock
import core.data.testing.createPrimaryFontFiles
import core.data.testing.createTheme
import core.data.testing.createThemeWallpaperStoreMock
import core.data.testing.createTruncatedJpeg
import core.data.testing.createTwoFontFiles
import core.data.testing.createWallpaperImageFile
import core.data.testing.finishPendingWork
import core.data.testing.recordDownloadNamesAcrossZones
import core.data.testing.stubDownloadsEntry
import core.data.testing.stubStoredDisplayName
import core.data.testing.themeFileFontEntryName
import core.data.testing.themeFileManifest
import core.data.testing.unzipEntries
import core.data.time.IClockSource
import core.data.wallpapers.IThemeWallpaperStore
import io.mockk.every
import io.mockk.mockk
import io.mockk.verify
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.IOException
import java.io.OutputStream
import java.time.ZoneId
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.runTest
import org.json.JSONArray
import org.json.JSONObject
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

private val EXPECTED_ZONE_FILE_NAMES: List<String> = listOf("rail-theme-2026-12-21-021530.rlt", "rail-theme-2026-12-21-191530.rlt")
private const val EXPECTED_REQUESTED_FILE_NAME: String = "rail-theme-2026-12-21-101530.rlt"
private const val EXPECTED_STORED_FILE_NAME: String = "rail-theme-2026-12-21-101530 (1).rlt"
private const val EXPECTED_FONT_LIMIT_MARGIN_BYTES: Long = 400L

@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
@Config(manifest = Config.NONE, sdk = [TEST_SDK])
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class IThemeExportRepositoryImplTest {
    private val mockContentResolver: ContentResolver = mockk(relaxed = true)
    private val context: Context = createDownloadsContext(contentResolver = mockContentResolver)
    private var output: ByteArrayOutputStream = ByteArrayOutputStream()
    private val inputDownloadUri: Uri = TEST_DOWNLOADS_URI

    @get:Rule
    val fontDirectoryRule: FontDirectoryRule = FontDirectoryRule()
    private val fontDirectory: File get() = fontDirectoryRule.directory

    @Test
    fun `writes the stored theme snapshot to a timestamped rlt file in Downloads`() = runTest {
        stubCompletedDownloads()
        val inputSnapshot: ThemeSnapshot = ThemeSnapshot(
            fontId = TEST_IMPORTED_FONT_ID,
            iconPack = "com.example.iconpack"
        )
        val inputTheme: Theme = createTheme(name = TEST_THEME_NAME, snapshot = inputSnapshot)
        val inputFontFiles: Map<FontId, File> = createPrimaryFontFiles(fontDirectory)
        val repository: IThemeExportRepositoryImpl = createRepository(
            importedFontStore = createImportedFontStoreMock(fontFile = { fontId: FontId -> inputFontFiles[fontId] })
        )

        repository.saveThemeToFile(theme = inputTheme)
        finishPendingWork()

        assertEquals(
            ThemeExportState.Written(displayName = EXPECTED_STORED_FILE_NAME, leftOutFontNames = emptyList(), isWallpaperLeftOut = false),
            repository.state.value
        )
        verify {
            mockContentResolver.insert(
                MediaStore.Downloads.EXTERNAL_CONTENT_URI,
                match { values ->
                    values.getAsString(MediaStore.Downloads.DISPLAY_NAME) == EXPECTED_REQUESTED_FILE_NAME &&
                        values.getAsString(MediaStore.Downloads.MIME_TYPE) == EXPECTED_DOWNLOADS_ENTRY_MIME_TYPE &&
                        values.getAsString(MediaStore.Downloads.RELATIVE_PATH) == Environment.DIRECTORY_DOWNLOADS &&
                        values.getAsInteger(MediaStore.Downloads.IS_PENDING) == 1
                }
            )
        }
        verify {
            mockContentResolver.update(
                inputDownloadUri,
                match { values -> values.getAsInteger(MediaStore.Downloads.IS_PENDING) == 0 },
                null,
                null
            )
        }
        val actualEntries: Map<String, ByteArray> = unzipEntries(bytes = output.toByteArray())
        assertEquals(
            TEST_THEME_FILE_BASE_ENTRIES + themeFileFontEntryName(TEST_IMPORTED_FONT_ID),
            actualEntries.keys.toList()
        )
        assertArrayEquals(TEST_FONT_BYTES, actualEntries.getValue(themeFileFontEntryName(TEST_IMPORTED_FONT_ID)))
        val actualManifest: JSONObject = themeFileManifest(actualEntries)
        assertEquals(TEST_THEME_NAME, actualManifest.getString("name"))
        assertEquals(TEST_THEME_FILE_CREATED_AT.toString(), actualManifest.getString("created_at"))
        assertEquals(inputSnapshot, parseThemeSnapshot(json = actualManifest.getJSONObject("theme").toString()))
    }

    @Test
    fun `uses a fixed rlt file name for a theme name with path characters`() = runTest {
        stubCompletedDownloads()
        val repository: IThemeExportRepositoryImpl = createRepository()

        repository.saveThemeToFile(theme = createTheme(name = "../Work/Theme"))
        finishPendingWork()

        verify {
            mockContentResolver.insert(
                MediaStore.Downloads.EXTERNAL_CONTENT_URI,
                match { values -> values.getAsString(MediaStore.Downloads.DISPLAY_NAME) == EXPECTED_REQUESTED_FILE_NAME }
            )
        }
        val actualManifest: JSONObject = themeFileManifest(unzipEntries(bytes = output.toByteArray()))
        assertEquals("../Work/Theme", actualManifest.getString("name"))
    }

    @Test
    fun `names each Theme file in the time zone the phone has when it is written`() = runTest {
        stubCompletedDownloads()
        val repository: IThemeExportRepositoryImpl = createRepository(timeZone = ZoneId::systemDefault)

        val actualNames: List<String> = mockContentResolver.recordDownloadNamesAcrossZones {
            repository.saveThemeToFile(theme = createTheme())
            finishPendingWork()
        }

        assertEquals(EXPECTED_ZONE_FILE_NAMES, actualNames)
    }

    @Test
    fun `ignores a second export request while one is running`() = runTest {
        stubCompletedDownloads()
        val repository: IThemeExportRepositoryImpl = createRepository()

        repository.saveThemeToFile(theme = createTheme())
        repository.saveThemeToFile(theme = createTheme())
        finishPendingWork()

        verify(exactly = 1) {
            mockContentResolver.insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, any())
        }
    }

    @Test
    fun `reports a failure and removes the Downloads entry when the theme file cannot be written`() = runTest {
        mockContentResolver.stubDownloadsEntry(uri = inputDownloadUri, output = output)
        every { mockContentResolver.openOutputStream(inputDownloadUri) } throws IOException("No space left")
        every { mockContentResolver.delete(inputDownloadUri, null, null) } returns 1
        val repository: IThemeExportRepositoryImpl = createRepository()

        repository.saveThemeToFile(theme = createTheme())
        finishPendingWork()

        assertEquals(ThemeExportState.Failed, repository.state.value)
        verify { mockContentResolver.delete(inputDownloadUri, null, null) }
    }

    @Test
    fun `leaves no Downloads entry when the theme file cannot fit the limit`() = runTest {
        val repository: IThemeExportRepositoryImpl = createRepository(maxFileSizeBytes = 10L)

        repository.saveThemeToFile(theme = createTheme())
        finishPendingWork()

        assertEquals(ThemeExportState.Failed, repository.state.value)
        verify(exactly = 0) {
            mockContentResolver.insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, any())
        }
    }

    @Test
    fun `writes a stored wallpaper into the Theme file`() = runTest {
        stubCompletedDownloads()
        val inputWallpaper: File = createWallpaperImageFile(directory = fontDirectory, width = 64, height = 64)
        val mockWallpaperStore: IThemeWallpaperStore = createThemeWallpaperStoreMock(file = { _: ThemeWallpaper -> inputWallpaper })
        val repository: IThemeExportRepositoryImpl = createRepository(wallpaperStore = mockWallpaperStore)
        val inputTheme: Theme = createTheme(
            wallpaper = ThemeWallpaper.Stored(fileName = TEST_WALLPAPER_STORED_NAME)
        )
        repository.saveThemeToFile(theme = inputTheme)
        finishPendingWork()
        assertEquals(
            ThemeExportState.Written(displayName = EXPECTED_STORED_FILE_NAME, leftOutFontNames = emptyList(), isWallpaperLeftOut = false),
            repository.state.value
        )
        val actualEntries: Map<String, ByteArray> = unzipEntries(bytes = output.toByteArray())
        assertEquals(
            TEST_THEME_FILE_BASE_ENTRIES + "assets/wallpaper.jpg",
            actualEntries.keys.toList()
        )
        assertArrayEquals(inputWallpaper.readBytes(), actualEntries.getValue("assets/wallpaper.jpg"))
        val actualManifest: JSONObject = themeFileManifest(actualEntries)
        assertEquals("assets/wallpaper.jpg", actualManifest.getJSONObject("wallpaper").getString("entry"))
    }

    @Test
    fun `reports a missing, unreadable or truncated wallpaper as left out`() = runTest {
        val inputCorrupt: File = File(fontDirectory, "corrupt.jpg").apply { writeText("not an image") }
        val inputTruncated: File = createTruncatedJpeg(directory = fontDirectory)
        listOf<File?>(null, inputCorrupt, inputTruncated).forEach { inputWallpaper: File? ->
            val outputStream: ByteArrayOutputStream = ByteArrayOutputStream()
            output = outputStream
            stubCompletedDownloads()
            val mockWallpaperStore: IThemeWallpaperStore = createThemeWallpaperStoreMock(file = { _: ThemeWallpaper -> inputWallpaper })
            val repository: IThemeExportRepositoryImpl = createRepository(wallpaperStore = mockWallpaperStore)
            val inputTheme: Theme = createTheme(
                wallpaper = ThemeWallpaper.Stored(fileName = TEST_WALLPAPER_STORED_NAME)
            )
            repository.saveThemeToFile(theme = inputTheme)
            finishPendingWork()
            assertEquals(
                ThemeExportState.Written(
                    displayName = EXPECTED_STORED_FILE_NAME,
                    leftOutFontNames = emptyList(),
                    isWallpaperLeftOut = true
                ),
                repository.state.value
            )
            val actualEntries: Map<String, ByteArray> = unzipEntries(bytes = outputStream.toByteArray())
            assertEquals(TEST_THEME_FILE_BASE_ENTRIES, actualEntries.keys.toList())
            assertEquals(true, themeFileManifest(actualEntries).getBoolean("omitted_wallpaper"))
        }
    }

    @Test
    fun `reports a wallpaper that does not fit the limit as left out while keeping fonts`() = runTest {
        stubCompletedDownloads()
        val inputWallpaper: File = createWallpaperImageFile(directory = fontDirectory, width = 512, height = 512)
        val inputFontFiles: Map<FontId, File> = createPrimaryFontFiles(fontDirectory)
        val mockWallpaperStore: IThemeWallpaperStore = createThemeWallpaperStoreMock(file = { _: ThemeWallpaper -> inputWallpaper })
        val fontOnlyLimit: Long = TEST_SINGLE_FONT_ZIP_SIZE_BYTES + EXPECTED_FONT_LIMIT_MARGIN_BYTES
        val repository: IThemeExportRepositoryImpl = createRepository(
            importedFontStore = createImportedFontStoreMock(fontFile = { fontId: FontId -> inputFontFiles[fontId] }),
            maxFileSizeBytes = fontOnlyLimit,
            wallpaperStore = mockWallpaperStore
        )
        val inputTheme: Theme = createTheme(
            snapshot = ThemeSnapshot(fontId = TEST_IMPORTED_FONT_ID),
            wallpaper = ThemeWallpaper.Stored(fileName = TEST_WALLPAPER_STORED_NAME)
        )
        repository.saveThemeToFile(theme = inputTheme)
        finishPendingWork()
        assertEquals(
            ThemeExportState.Written(
                displayName = EXPECTED_STORED_FILE_NAME,
                leftOutFontNames = emptyList(),
                isWallpaperLeftOut = true
            ),
            repository.state.value
        )
        val actualEntries: Map<String, ByteArray> = unzipEntries(bytes = output.toByteArray())
        assertEquals(
            TEST_THEME_FILE_BASE_ENTRIES + themeFileFontEntryName(TEST_IMPORTED_FONT_ID),
            actualEntries.keys.toList()
        )
        assertEquals(true, themeFileManifest(actualEntries).getBoolean("omitted_wallpaper"))
    }

    @Test
    fun `reports a failure when Downloads offers no entry`() = runTest {
        every { mockContentResolver.insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, any()) } returns null
        val repository: IThemeExportRepositoryImpl = createRepository()

        repository.saveThemeToFile(theme = createTheme())
        finishPendingWork()

        assertEquals(ThemeExportState.Failed, repository.state.value)
    }

    @Test
    fun `removes the Downloads entry when a font file changes before writing`() = runTest {
        mockContentResolver.stubDownloadsEntry(uri = inputDownloadUri, output = output)
        every { mockContentResolver.delete(inputDownloadUri, null, null) } returns 1
        val inputFontFiles: Map<FontId, File> = createPrimaryFontFiles(fontDirectory)
        val inputFontFile: File = inputFontFiles.getValue(TEST_IMPORTED_FONT_ID)
        every { mockContentResolver.openOutputStream(inputDownloadUri) } answers {
            inputFontFile.writeBytes(TEST_CORRUPT_FONT_BYTES.copyOf(TEST_FONT_BYTES.size))
            output
        }
        val repository: IThemeExportRepositoryImpl = createRepository(
            importedFontStore = createImportedFontStoreMock(fontFile = { fontId: FontId -> inputFontFiles[fontId] })
        )

        repository.saveThemeToFile(theme = createTheme(snapshot = ThemeSnapshot(fontId = TEST_IMPORTED_FONT_ID)))
        finishPendingWork()

        assertEquals(ThemeExportState.Failed, repository.state.value)
        verify { mockContentResolver.delete(inputDownloadUri, null, null) }
    }

    @Test
    fun `tells the user when an Imported font file is missing`() = runTest {
        stubCompletedDownloads()
        val inputSnapshot: ThemeSnapshot = ThemeSnapshot(fontId = TEST_IMPORTED_FONT_ID)
        val repository: IThemeExportRepositoryImpl = createRepository()

        repository.saveThemeToFile(theme = createTheme(snapshot = inputSnapshot))
        finishPendingWork()

        assertEquals(
            ThemeExportState.Written(
                displayName = EXPECTED_STORED_FILE_NAME,
                leftOutFontNames = listOf(TEST_IMPORTED_FONT_NAME),
                isWallpaperLeftOut = false
            ),
            repository.state.value
        )
        val actualEntries: Map<String, ByteArray> = unzipEntries(bytes = output.toByteArray())
        assertEquals(
            TEST_THEME_FILE_BASE_ENTRIES,
            actualEntries.keys.toList()
        )
    }

    @Test
    fun `tells the user which font was left out by the limit`() = runTest {
        stubCompletedDownloads()
        val inputFontFiles: Map<FontId, File> = createTwoFontFiles(fontDirectory)
        val repository: IThemeExportRepositoryImpl = createRepository(
            importedFontStore = createImportedFontStoreMock(fontFile = { fontId: FontId -> inputFontFiles[fontId] }),
            maxFileSizeBytes = TEST_SMALL_THEME_FILE_LIMIT_BYTES
        )

        repository.saveThemeToFile(theme = createTheme(snapshot = TEST_TWO_FONT_SNAPSHOT))
        finishPendingWork()

        assertEquals(
            ThemeExportState.Written(
                displayName = EXPECTED_STORED_FILE_NAME,
                leftOutFontNames = listOf(TEST_SECOND_IMPORTED_FONT_NAME),
                isWallpaperLeftOut = false
            ),
            repository.state.value
        )
        val actualEntries: Map<String, ByteArray> = unzipEntries(bytes = output.toByteArray())
        assertEquals(
            TEST_THEME_FILE_BASE_ENTRIES + themeFileFontEntryName(TEST_IMPORTED_FONT_ID),
            actualEntries.keys.toList()
        )
        val actualManifest: JSONObject = themeFileManifest(actualEntries)
        val actualOmittedFonts: JSONArray = actualManifest.getJSONArray("omitted_fonts")
        assertEquals(1, actualOmittedFonts.length())
        assertEquals(TEST_SECOND_IMPORTED_FONT_ID.value, actualOmittedFonts.getJSONObject(0).getString("id"))
        assertEquals(TEST_SECOND_IMPORTED_FONT_NAME, actualOmittedFonts.getJSONObject(0).getString("name"))
    }

    @Test
    fun `shares the exported theme file from Downloads`() = runTest {
        stubCompletedDownloads()
        val repository: IThemeExportRepositoryImpl = createRepository()

        repository.shareRequests.test {
            repository.shareTheme(theme = createTheme())
            finishPendingWork()
            assertEquals(FileShareRequest(contentUri = inputDownloadUri), awaitItem())
        }
        assertEquals(
            ThemeExportState.Written(displayName = EXPECTED_STORED_FILE_NAME, leftOutFontNames = emptyList(), isWallpaperLeftOut = false),
            repository.state.value
        )
    }

    @Test
    fun `drops a share request when no UI is listening`() = runTest {
        stubCompletedDownloads()
        val actualLogRecorder: TimberLogRecorder = TimberLogRecorder()
        val repository: IThemeExportRepositoryImpl = createRepository()

        actualLogRecorder.record {
            repository.shareTheme(theme = createTheme())
            finishPendingWork()
        }

        assertEquals(
            ThemeExportState.Written(displayName = EXPECTED_STORED_FILE_NAME, leftOutFontNames = emptyList(), isWallpaperLeftOut = false),
            repository.state.value
        )
        actualLogRecorder.assertLogged("Dropped the Theme file's share request")
        repository.shareRequests.test {
            expectNoEvents()
        }
    }

    @Test
    fun `does not share a theme file saved without sharing`() = runTest {
        stubCompletedDownloads()
        val repository: IThemeExportRepositoryImpl = createRepository()

        repository.shareRequests.test {
            repository.saveThemeToFile(theme = createTheme())
            finishPendingWork()
            expectNoEvents()
        }
        assertEquals(
            ThemeExportState.Written(displayName = EXPECTED_STORED_FILE_NAME, leftOutFontNames = emptyList(), isWallpaperLeftOut = false),
            repository.state.value
        )
    }

    @Test
    fun `shares nothing when the theme file cannot be written`() = runTest {
        mockContentResolver.stubDownloadsEntry(uri = inputDownloadUri, output = output)
        every { mockContentResolver.openOutputStream(inputDownloadUri) } throws IOException("No space left")
        val repository: IThemeExportRepositoryImpl = createRepository()

        repository.shareRequests.test {
            repository.shareTheme(theme = createTheme())
            finishPendingWork()
            expectNoEvents()
        }
        assertEquals(ThemeExportState.Failed, repository.state.value)
    }

    @Test
    fun `reports a Theme file that could not be shared and keeps its left-out fonts`() = runTest {
        stubCompletedDownloads()
        val inputFontFiles: Map<FontId, File> = createTwoFontFiles(fontDirectory)
        val repository: IThemeExportRepositoryImpl = createRepository(
            importedFontStore = createImportedFontStoreMock(fontFile = { fontId: FontId -> inputFontFiles[fontId] }),
            maxFileSizeBytes = TEST_SMALL_THEME_FILE_LIMIT_BYTES
        )

        repository.saveThemeToFile(theme = createTheme(snapshot = TEST_TWO_FONT_SNAPSHOT))
        finishPendingWork()
        repository.reportShareFailure()

        assertEquals(
            ThemeExportState.ShareFailed(leftOutFontNames = listOf(TEST_SECOND_IMPORTED_FONT_NAME), isWallpaperLeftOut = false),
            repository.state.value
        )
    }

    @Test
    fun `keeps a left-out wallpaper when sharing fails`() = runTest {
        stubCompletedDownloads()
        val repository: IThemeExportRepositoryImpl = createRepository(
            wallpaperStore = createThemeWallpaperStoreMock(file = { _: ThemeWallpaper -> null })
        )
        repository.saveThemeToFile(theme = createTheme(wallpaper = ThemeWallpaper.Stored(fileName = TEST_WALLPAPER_STORED_NAME)))
        finishPendingWork()
        repository.reportShareFailure()
        assertEquals(
            ThemeExportState.ShareFailed(leftOutFontNames = emptyList(), isWallpaperLeftOut = true),
            repository.state.value
        )
    }

    @Test
    fun `keeps a running export when a late share failure is reported`() = runTest {
        stubCompletedDownloads()
        val repository: IThemeExportRepositoryImpl = createRepository()

        repository.saveThemeToFile(theme = createTheme())
        assertEquals(ThemeExportState.Running, repository.state.value)
        repository.reportShareFailure()
        assertEquals(ThemeExportState.Running, repository.state.value)
        finishPendingWork()

        assertEquals(
            ThemeExportState.Written(displayName = EXPECTED_STORED_FILE_NAME, leftOutFontNames = emptyList(), isWallpaperLeftOut = false),
            repository.state.value
        )
    }

    @Test
    fun `fails without logging a font path when the font file disappears before writing`() = runTest {
        mockContentResolver.stubDownloadsEntry(uri = inputDownloadUri, output = output)
        every { mockContentResolver.delete(inputDownloadUri, null, null) } returns 1
        val inputFontFiles: Map<FontId, File> = createPrimaryFontFiles(fontDirectory)
        val inputFontFile: File = inputFontFiles.getValue(TEST_IMPORTED_FONT_ID)
        every { mockContentResolver.openOutputStream(inputDownloadUri) } answers {
            inputFontFile.delete()
            output
        }
        val repository: IThemeExportRepositoryImpl = createRepository(
            importedFontStore = createImportedFontStoreMock(fontFile = { fontId: FontId -> inputFontFiles[fontId] })
        )
        val actualLogRecorder: TimberLogRecorder = TimberLogRecorder()

        actualLogRecorder.record {
            repository.saveThemeToFile(theme = createTheme(snapshot = ThemeSnapshot(fontId = TEST_IMPORTED_FONT_ID)))
            finishPendingWork()
        }

        assertEquals(ThemeExportState.Failed, repository.state.value)
        verify { mockContentResolver.delete(inputDownloadUri, null, null) }
        actualLogRecorder.assertLoggedWithout(inputFontFile.absolutePath, inputFontFile.name)
    }

    @Test
    fun `fails and removes the Downloads entry when closing the output fails`() = runTest {
        var closeAttempts: Int = 0
        val inputOutput: OutputStream = object : ByteArrayOutputStream() {
            override fun close() {
                closeAttempts++
                if (closeAttempts == 1) throw IOException("Close failed")
            }
        }
        mockContentResolver.stubDownloadsEntry(uri = inputDownloadUri, output = inputOutput)
        every { mockContentResolver.delete(inputDownloadUri, null, null) } returns 1
        val repository: IThemeExportRepositoryImpl = createRepository()

        repository.saveThemeToFile(theme = createTheme())
        finishPendingWork()

        assertEquals(ThemeExportState.Failed, repository.state.value)
        verify { mockContentResolver.delete(inputDownloadUri, null, null) }
    }

    private fun stubCompletedDownloads() {
        mockContentResolver.stubDownloadsEntry(uri = inputDownloadUri, output = output)
        mockContentResolver.stubStoredDisplayName(uri = inputDownloadUri, name = EXPECTED_STORED_FILE_NAME)
    }

    private fun TestScope.createRepository(
        timeZone: () -> ZoneId = { ZoneId.of("UTC") },
        importedFontStore: IImportedFontStore = createImportedFontStoreMock(),
        clockSource: IClockSource = createClockSourceMock(reading = createClockReading(instant = TEST_THEME_FILE_CREATED_AT)),
        maxFileSizeBytes: Long = ThemeFileFormat.MAX_FILE_SIZE_BYTES,
        wallpaperStore: IThemeWallpaperStore = createThemeWallpaperStoreMock()
    ): IThemeExportRepositoryImpl = IThemeExportRepositoryImpl(
        clockSource = clockSource,
        importedFontStore = importedFontStore,
        themeFileWriter = IThemeFileWriterImpl(maxFileSizeBytes = maxFileSizeBytes),
        wallpaperStore = wallpaperStore,
        downloadsFileWriter = IDownloadsFileWriterImpl(context = context, timeZone = timeZone),
        scope = backgroundScope,
        dispatcher = StandardTestDispatcher(testScheduler)
    )
}
