package core.data.themes

import core.data.appearance.FontId
import core.data.testing.FontDirectoryRule
import core.data.testing.TEST_CORRUPT_FONT_BYTES
import core.data.testing.TEST_FONT_BYTES
import core.data.testing.TEST_IMPORTED_FONT_ID
import core.data.testing.TEST_IMPORTED_FONT_NAME
import core.data.testing.TEST_SDK
import core.data.testing.TEST_SECOND_IMPORTED_FONT_ID
import core.data.testing.TEST_SECOND_IMPORTED_FONT_NAME
import core.data.testing.TEST_SINGLE_FONT_ZIP_SIZE_BYTES
import core.data.testing.TEST_SMALL_THEME_FILE_LIMIT_BYTES
import core.data.testing.TEST_THEME_FILE_ASSETS_ENTRY
import core.data.testing.TEST_THEME_FILE_BASE_ENTRIES
import core.data.testing.TEST_THEME_FILE_CREATED_AT
import core.data.testing.TEST_THEME_FILE_FONTS_ENTRY
import core.data.testing.TEST_THEME_FILE_MANIFEST_ENTRY
import core.data.testing.TEST_THEME_NAME
import core.data.testing.TEST_TWO_FONT_SNAPSHOT
import core.data.testing.createPrimaryFontFiles
import core.data.testing.createThemeFontFile
import core.data.testing.createTruncatedJpeg
import core.data.testing.createTwoFontFiles
import core.data.testing.createWallpaperImageFile
import core.data.testing.prepareThemeFile
import core.data.testing.themeFileFontEntryName
import core.data.testing.themeFileManifest
import core.data.testing.unzipEntries
import core.data.testing.withDefaultTimeZone
import core.data.testing.writeThemeFile
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.IOException
import java.io.RandomAccessFile
import java.util.zip.ZipEntry
import java.util.zip.ZipInputStream
import org.json.JSONArray
import org.json.JSONObject
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

private const val EXPECTED_FORMAT_VERSION: Int = 1
private const val EXPECTED_UTC_ZIP_ENTRY_TIME_MS: Long = 318_211_200_000L
private const val GENEROUS_LIMIT_BYTES: Long = 10L * 1024L * 1024L
private const val EXPECTED_WALLPAPER_ENTRY: String = "assets/wallpaper.jpg"
private const val WALLPAPER_SIZE: Int = 512
private val EXPECTED_MANIFEST_KEYS: Set<String> = setOf(
    "format_version",
    "created_at",
    "name",
    "theme",
    "fonts",
    "omitted_fonts"
)

@RunWith(RobolectricTestRunner::class)
@Config(manifest = Config.NONE, sdk = [TEST_SDK])
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class IThemeFileWriterImplTest {
    @get:Rule
    val fontDirectoryRule: FontDirectoryRule = FontDirectoryRule()
    private val fontDirectory: File get() = fontDirectoryRule.directory

    @Test
    fun `writes the manifest first and only the used font bytes under assets`() {
        val unusedFontId: FontId = FontId("ffffffff-ffff-ffff-ffff-ffffffffffff_Unused.ttf")
        val inputFontFiles: Map<FontId, File> = createTwoFontFiles(fontDirectory) +
            (unusedFontId to createThemeFontFile(directory = fontDirectory, fontId = unusedFontId))

        val actualResult: ZipWriteResult = withDefaultTimeZone(zoneId = "UTC") {
            writeZip(
                snapshot = TEST_TWO_FONT_SNAPSHOT,
                fontFiles = inputFontFiles,
                maxFileSizeBytes = GENEROUS_LIMIT_BYTES
            )
        }

        assertWritten(actualResult, emptyList())
        assertEquals(
            TEST_THEME_FILE_BASE_ENTRIES + listOf(
                themeFileFontEntryName(TEST_IMPORTED_FONT_ID),
                themeFileFontEntryName(TEST_SECOND_IMPORTED_FONT_ID)
            ),
            actualResult.entries.keys.toList()
        )
        assertArrayEquals(TEST_FONT_BYTES, actualResult.entries.getValue(themeFileFontEntryName(TEST_IMPORTED_FONT_ID)))
        assertArrayEquals(TEST_FONT_BYTES, actualResult.entries.getValue(themeFileFontEntryName(TEST_SECOND_IMPORTED_FONT_ID)))
        val actualManifest: JSONObject = themeFileManifest(actualResult.entries)
        assertEquals(EXPECTED_MANIFEST_KEYS, actualManifest.keys().asSequence().toSet())
        assertEquals(EXPECTED_FORMAT_VERSION, actualManifest.getInt("format_version"))
        assertEquals(TEST_THEME_FILE_CREATED_AT.toString(), actualManifest.getString("created_at"))
        assertEquals(TEST_THEME_NAME, actualManifest.getString("name"))
        assertEquals(TEST_TWO_FONT_SNAPSHOT, parseThemeSnapshot(json = actualManifest.getJSONObject("theme").toString()))
        val actualFonts: JSONArray = actualManifest.getJSONArray("fonts")
        assertEquals(2, actualFonts.length())
        assertEquals(setOf("id", "entry"), actualFonts.getJSONObject(0).keys().asSequence().toSet())
        assertEquals(TEST_IMPORTED_FONT_ID.value, actualFonts.getJSONObject(0).getString("id"))
        assertEquals(themeFileFontEntryName(TEST_IMPORTED_FONT_ID), actualFonts.getJSONObject(0).getString("entry"))
        assertEquals(TEST_SECOND_IMPORTED_FONT_ID.value, actualFonts.getJSONObject(1).getString("id"))
        assertEquals(themeFileFontEntryName(TEST_SECOND_IMPORTED_FONT_ID), actualFonts.getJSONObject(1).getString("entry"))
        assertEquals(0, actualManifest.getJSONArray("omitted_fonts").length())
        assertEquals(
            listOf(
                ZipEntryMetadata(name = TEST_THEME_FILE_MANIFEST_ENTRY, time = EXPECTED_UTC_ZIP_ENTRY_TIME_MS, comment = null),
                ZipEntryMetadata(name = TEST_THEME_FILE_ASSETS_ENTRY, time = EXPECTED_UTC_ZIP_ENTRY_TIME_MS, comment = null),
                ZipEntryMetadata(name = TEST_THEME_FILE_FONTS_ENTRY, time = EXPECTED_UTC_ZIP_ENTRY_TIME_MS, comment = null),
                ZipEntryMetadata(
                    name = themeFileFontEntryName(TEST_IMPORTED_FONT_ID),
                    time = EXPECTED_UTC_ZIP_ENTRY_TIME_MS,
                    comment = null
                ),
                ZipEntryMetadata(
                    name = themeFileFontEntryName(TEST_SECOND_IMPORTED_FONT_ID),
                    time = EXPECTED_UTC_ZIP_ENTRY_TIME_MS,
                    comment = null
                )
            ),
            actualResult.metadata
        )
    }

    @Test
    fun `includes a decorative font only while two-font mode is on`() {
        val inputSnapshot: ThemeSnapshot = TEST_TWO_FONT_SNAPSHOT.copy(twoFontMode = false)

        val actualResult: ZipWriteResult = writeZip(
            snapshot = inputSnapshot,
            fontFiles = createTwoFontFiles(fontDirectory),
            maxFileSizeBytes = GENEROUS_LIMIT_BYTES
        )

        assertWritten(actualResult, emptyList())
        assertEquals(
            TEST_THEME_FILE_BASE_ENTRIES + themeFileFontEntryName(TEST_IMPORTED_FONT_ID),
            actualResult.entries.keys.toList()
        )
        val actualManifest: JSONObject = themeFileManifest(actualResult.entries)
        val actualFonts: JSONArray = actualManifest.getJSONArray("fonts")
        assertEquals(1, actualFonts.length())
        assertEquals(TEST_IMPORTED_FONT_ID.value, actualFonts.getJSONObject(0).getString("id"))
        assertEquals(0, actualManifest.getJSONArray("omitted_fonts").length())
    }

    @Test
    fun `stores a font used in both slots once`() {
        val inputSnapshot: ThemeSnapshot = TEST_TWO_FONT_SNAPSHOT.copy(decorativeFontId = TEST_IMPORTED_FONT_ID)
        val inputFontFiles: Map<FontId, File> = createPrimaryFontFiles(fontDirectory)

        val actualResult: ZipWriteResult = writeZip(
            snapshot = inputSnapshot,
            fontFiles = inputFontFiles,
            maxFileSizeBytes = GENEROUS_LIMIT_BYTES
        )

        assertWritten(actualResult, emptyList())
        assertEquals(
            TEST_THEME_FILE_BASE_ENTRIES + themeFileFontEntryName(TEST_IMPORTED_FONT_ID),
            actualResult.entries.keys.toList()
        )
        val actualManifest: JSONObject = themeFileManifest(actualResult.entries)
        assertEquals(1, actualManifest.getJSONArray("fonts").length())
        assertEquals(0, actualManifest.getJSONArray("omitted_fonts").length())
    }

    @Test
    fun `never includes bundled or system fonts`() {
        val inputSnapshot: ThemeSnapshot = ThemeSnapshot(
            fontId = FontId.FRAUNCES,
            twoFontMode = true,
            decorativeFontId = FontId.SPACE_GROTESK
        )

        val actualResult: ZipWriteResult = writeZip(
            snapshot = inputSnapshot,
            fontFiles = emptyMap(),
            maxFileSizeBytes = GENEROUS_LIMIT_BYTES
        )

        assertWritten(actualResult, emptyList())
        assertEquals(
            TEST_THEME_FILE_BASE_ENTRIES,
            actualResult.entries.keys.toList()
        )
        val actualManifest: JSONObject = themeFileManifest(actualResult.entries)
        assertEquals(0, actualManifest.getJSONArray("fonts").length())
        assertEquals(0, actualManifest.getJSONArray("omitted_fonts").length())
    }

    @Test
    fun `leaves out a missing Imported font and names it`() {
        val inputSnapshot: ThemeSnapshot = ThemeSnapshot(fontId = TEST_IMPORTED_FONT_ID)

        val actualResult: ZipWriteResult = writeZip(
            snapshot = inputSnapshot,
            fontFiles = emptyMap(),
            maxFileSizeBytes = GENEROUS_LIMIT_BYTES
        )

        assertWritten(actualResult, listOf(TEST_IMPORTED_FONT_NAME))
        assertEquals(
            TEST_THEME_FILE_BASE_ENTRIES,
            actualResult.entries.keys.toList()
        )
        val actualManifest: JSONObject = themeFileManifest(actualResult.entries)
        assertEquals(0, actualManifest.getJSONArray("fonts").length())
        val actualOmittedFonts: JSONArray = actualManifest.getJSONArray("omitted_fonts")
        assertEquals(1, actualOmittedFonts.length())
        assertEquals(setOf("id", "name"), actualOmittedFonts.getJSONObject(0).keys().asSequence().toSet())
        assertEquals(TEST_IMPORTED_FONT_ID.value, actualOmittedFonts.getJSONObject(0).getString("id"))
        assertEquals(TEST_IMPORTED_FONT_NAME, actualOmittedFonts.getJSONObject(0).getString("name"))
    }

    @Test
    fun `leaves out an unreadable Imported font and names it`() {
        val inputSnapshot: ThemeSnapshot = ThemeSnapshot(fontId = TEST_IMPORTED_FONT_ID)
        val inputFontFiles: Map<FontId, File> = mapOf(
            TEST_IMPORTED_FONT_ID to createThemeFontFile(
                directory = fontDirectory,
                fontId = TEST_IMPORTED_FONT_ID,
                bytes = TEST_CORRUPT_FONT_BYTES
            )
        )

        val actualResult: ZipWriteResult = writeZip(
            snapshot = inputSnapshot,
            fontFiles = inputFontFiles,
            maxFileSizeBytes = GENEROUS_LIMIT_BYTES
        )

        assertWritten(actualResult, listOf(TEST_IMPORTED_FONT_NAME))
        assertEquals(
            TEST_THEME_FILE_BASE_ENTRIES,
            actualResult.entries.keys.toList()
        )
        val actualManifest: JSONObject = themeFileManifest(actualResult.entries)
        assertEquals(0, actualManifest.getJSONArray("fonts").length())
        assertEquals(1, actualManifest.getJSONArray("omitted_fonts").length())
        assertEquals(TEST_IMPORTED_FONT_NAME, actualManifest.getJSONArray("omitted_fonts").getJSONObject(0).getString("name"))
    }

    @Test
    fun `leaves out a font that does not fit and keeps the primary font`() {
        val actualResult: ZipWriteResult = writeZip(
            snapshot = TEST_TWO_FONT_SNAPSHOT,
            fontFiles = createTwoFontFiles(fontDirectory),
            maxFileSizeBytes = TEST_SMALL_THEME_FILE_LIMIT_BYTES
        )

        assertWritten(actualResult, listOf(TEST_SECOND_IMPORTED_FONT_NAME))
        assertTrue(actualResult.bytes.size <= TEST_SMALL_THEME_FILE_LIMIT_BYTES)
        assertEquals(
            TEST_THEME_FILE_BASE_ENTRIES + themeFileFontEntryName(TEST_IMPORTED_FONT_ID),
            actualResult.entries.keys.toList()
        )
        val actualManifest: JSONObject = themeFileManifest(actualResult.entries)
        val actualFonts: JSONArray = actualManifest.getJSONArray("fonts")
        assertEquals(1, actualFonts.length())
        assertEquals(TEST_IMPORTED_FONT_ID.value, actualFonts.getJSONObject(0).getString("id"))
        val actualOmittedFonts: JSONArray = actualManifest.getJSONArray("omitted_fonts")
        assertEquals(1, actualOmittedFonts.length())
        assertEquals(TEST_SECOND_IMPORTED_FONT_ID.value, actualOmittedFonts.getJSONObject(0).getString("id"))
        assertEquals(TEST_SECOND_IMPORTED_FONT_NAME, actualOmittedFonts.getJSONObject(0).getString("name"))
    }

    @Test
    fun `keeps a font whose finished file fits exactly and leaves it out one byte over`() {
        val inputSnapshot: ThemeSnapshot = ThemeSnapshot(fontId = TEST_IMPORTED_FONT_ID)
        val inputFontFiles: Map<FontId, File> = createPrimaryFontFiles(fontDirectory)
        val inputFullZip: ZipWriteResult = writeZip(
            snapshot = inputSnapshot,
            fontFiles = inputFontFiles,
            maxFileSizeBytes = GENEROUS_LIMIT_BYTES
        )
        assertWritten(inputFullZip, emptyList())
        assertEquals(TEST_SINGLE_FONT_ZIP_SIZE_BYTES, inputFullZip.bytes.size)
        val inputExactLimit: Long = TEST_SINGLE_FONT_ZIP_SIZE_BYTES.toLong()

        val actualFitting: ZipWriteResult = writeZip(
            snapshot = inputSnapshot,
            fontFiles = inputFontFiles,
            maxFileSizeBytes = inputExactLimit
        )
        val actualOverLimit: ZipWriteResult = writeZip(
            snapshot = inputSnapshot,
            fontFiles = inputFontFiles,
            maxFileSizeBytes = inputExactLimit - 1L
        )

        assertArrayEquals(inputFullZip.bytes, actualFitting.bytes)
        assertWritten(actualFitting, emptyList())
        assertWritten(actualOverLimit, listOf(TEST_IMPORTED_FONT_NAME))
        assertTrue(actualOverLimit.bytes.size <= inputExactLimit - 1L)
        assertFalse(actualOverLimit.entries.containsKey(themeFileFontEntryName(TEST_IMPORTED_FONT_ID)))
    }

    @Test
    fun `writes the wallpaper after the used fonts and references it in the manifest`() {
        val inputWallpaper: File = createWallpaperImageFile(directory = fontDirectory, width = WALLPAPER_SIZE, height = WALLPAPER_SIZE)
        val actualResult: ZipWriteResult = writeZip(
            snapshot = TEST_TWO_FONT_SNAPSHOT,
            fontFiles = createTwoFontFiles(fontDirectory),
            wallpaper = ThemeFileWallpaperInput(file = inputWallpaper),
            maxFileSizeBytes = GENEROUS_LIMIT_BYTES
        )
        assertWritten(actualResult, emptyList())
        assertFalse(actualResult.plan.isWallpaperLeftOut)
        assertEquals(
            TEST_THEME_FILE_BASE_ENTRIES + listOf(
                themeFileFontEntryName(TEST_IMPORTED_FONT_ID),
                themeFileFontEntryName(TEST_SECOND_IMPORTED_FONT_ID),
                EXPECTED_WALLPAPER_ENTRY
            ),
            actualResult.entries.keys.toList()
        )
        assertArrayEquals(inputWallpaper.readBytes(), actualResult.entries.getValue(EXPECTED_WALLPAPER_ENTRY))
        val actualManifest: JSONObject = themeFileManifest(actualResult.entries)
        assertEquals(EXPECTED_MANIFEST_KEYS + "wallpaper", actualManifest.keys().asSequence().toSet())
        assertEquals(
            "assets/wallpaper.jpg",
            actualManifest.getJSONObject("wallpaper").getString("entry")
        )
    }

    @Test
    fun `leaves out a wallpaper that does not fit after the fonts and records it`() {
        val inputWallpaper: File = createWallpaperImageFile(directory = fontDirectory, width = WALLPAPER_SIZE, height = WALLPAPER_SIZE)
        val inputFontFiles: Map<FontId, File> = createPrimaryFontFiles(fontDirectory)
        val fontOnlyBytes: ByteArray = writeZip(
            snapshot = ThemeSnapshot(fontId = TEST_IMPORTED_FONT_ID),
            fontFiles = inputFontFiles,
            maxFileSizeBytes = GENEROUS_LIMIT_BYTES
        ).bytes
        val inputLimit: Long = fontOnlyBytes.size + inputWallpaper.length() - 1L
        val actualResult: ZipWriteResult = writeZip(
            snapshot = ThemeSnapshot(fontId = TEST_IMPORTED_FONT_ID),
            fontFiles = inputFontFiles,
            wallpaper = ThemeFileWallpaperInput(file = inputWallpaper),
            maxFileSizeBytes = inputLimit
        )
        assertWritten(actualResult, emptyList())
        assertTrue(actualResult.plan.isWallpaperLeftOut)
        assertTrue(actualResult.bytes.size <= inputLimit)
        assertEquals(
            TEST_THEME_FILE_BASE_ENTRIES + themeFileFontEntryName(TEST_IMPORTED_FONT_ID),
            actualResult.entries.keys.toList()
        )
        val actualManifest: JSONObject = themeFileManifest(actualResult.entries)
        assertEquals(EXPECTED_MANIFEST_KEYS + "omitted_wallpaper", actualManifest.keys().asSequence().toSet())
        assertEquals(true, actualManifest.getBoolean("omitted_wallpaper"))
    }

    @Test
    fun `keeps a wallpaper whose finished file fits exactly and leaves it out one byte over`() {
        val inputWallpaper: File = createWallpaperImageFile(directory = fontDirectory, width = WALLPAPER_SIZE, height = WALLPAPER_SIZE)
        val inputWallpaperInput: ThemeFileWallpaperInput = ThemeFileWallpaperInput(file = inputWallpaper)
        val inputFullZip: ZipWriteResult = writeZip(
            snapshot = ThemeSnapshot(),
            fontFiles = emptyMap(),
            wallpaper = inputWallpaperInput,
            maxFileSizeBytes = GENEROUS_LIMIT_BYTES
        )
        assertWritten(inputFullZip, emptyList())
        assertFalse(inputFullZip.plan.isWallpaperLeftOut)
        val inputExactLimit: Long = inputFullZip.bytes.size.toLong()

        val actualFitting: ZipWriteResult = writeZip(
            snapshot = ThemeSnapshot(),
            fontFiles = emptyMap(),
            wallpaper = inputWallpaperInput,
            maxFileSizeBytes = inputExactLimit
        )
        val actualOverLimit: ZipWriteResult = writeZip(
            snapshot = ThemeSnapshot(),
            fontFiles = emptyMap(),
            wallpaper = inputWallpaperInput,
            maxFileSizeBytes = inputExactLimit - 1L
        )

        assertArrayEquals(inputFullZip.bytes, actualFitting.bytes)
        assertWritten(actualFitting, emptyList())
        assertFalse(actualFitting.plan.isWallpaperLeftOut)
        assertTrue(actualOverLimit.plan.isWallpaperLeftOut)
        assertTrue(actualOverLimit.bytes.size <= inputExactLimit - 1L)
        assertFalse(actualOverLimit.entries.containsKey(EXPECTED_WALLPAPER_ENTRY))
        assertEquals(true, themeFileManifest(actualOverLimit.entries).getBoolean("omitted_wallpaper"))
    }

    @Test
    fun `leaves out a missing or unreadable wallpaper and records it`() {
        val inputUnreadable: File = File(fontDirectory, "unreadable.jpg").apply { writeText("not an image") }
        val inputTruncated: File = createTruncatedJpeg(directory = fontDirectory)
        listOf<ThemeFileWallpaperInput>(
            ThemeFileWallpaperInput(file = null),
            ThemeFileWallpaperInput(file = inputUnreadable),
            ThemeFileWallpaperInput(file = inputTruncated)
        ).forEach { inputWallpaper: ThemeFileWallpaperInput ->
            val actualResult: ZipWriteResult = writeZip(
                snapshot = ThemeSnapshot(),
                fontFiles = emptyMap(),
                wallpaper = inputWallpaper,
                maxFileSizeBytes = GENEROUS_LIMIT_BYTES
            )
            assertWritten(actualResult, emptyList())
            assertTrue(actualResult.plan.isWallpaperLeftOut)
            assertEquals(TEST_THEME_FILE_BASE_ENTRIES, actualResult.entries.keys.toList())
            assertEquals(true, themeFileManifest(actualResult.entries).getBoolean("omitted_wallpaper"))
        }
    }

    @Test
    fun `fails when the wallpaper changes between prepare and write`() {
        val inputWallpaper: File = createWallpaperImageFile(directory = fontDirectory, width = WALLPAPER_SIZE, height = WALLPAPER_SIZE)
        val writer: IThemeFileWriter = IThemeFileWriterImpl(maxFileSizeBytes = GENEROUS_LIMIT_BYTES)
        val inputPlan: ThemeFilePlan = prepareThemeFile(
            snapshot = ThemeSnapshot(),
            wallpaper = ThemeFileWallpaperInput(file = inputWallpaper),
            writer = writer
        )
        inputWallpaper.appendBytes(byteArrayOf(0))
        assertThrows(IOException::class.java) {
            writer.write(output = ByteArrayOutputStream(), plan = inputPlan)
        }
    }

    @Test
    fun `fails when a font file changes between prepare and write`() {
        assertWriteFailsAfterChangingFont { fontFile ->
            fontFile.writeBytes(TEST_CORRUPT_FONT_BYTES.copyOf(TEST_FONT_BYTES.size))
        }
    }

    @Test
    fun `fails when a font file grows between prepare and write`() {
        assertWriteFailsAfterChangingFont { fontFile -> fontFile.appendBytes(byteArrayOf(0)) }
    }

    @Test
    fun `fails when a font file shrinks between prepare and write`() {
        assertWriteFailsAfterChangingFont { fontFile -> fontFile.writeBytes(TEST_FONT_BYTES.copyOf(TEST_FONT_BYTES.size - 1)) }
    }

    @Test
    fun `writes no more than the size limit when writing a prepared plan`() {
        val generousWriter: IThemeFileWriter = IThemeFileWriterImpl(maxFileSizeBytes = GENEROUS_LIMIT_BYTES)
        val inputPlan: ThemeFilePlan = prepareThemeFile(
            snapshot = ThemeSnapshot(fontId = TEST_IMPORTED_FONT_ID),
            fontFiles = createPrimaryFontFiles(fontDirectory),
            writer = generousWriter
        )
        val smallerLimit: Long = 100L
        val actualOutput: ByteArrayOutputStream = ByteArrayOutputStream()

        assertThrows(IOException::class.java) {
            IThemeFileWriterImpl(maxFileSizeBytes = smallerLimit).write(output = actualOutput, plan = inputPlan)
        }

        assertTrue(actualOutput.size() <= smallerLimit)
    }

    @Test
    fun `returns no plan when the file cannot fit without fonts`() {
        val actualPlan: ThemeFilePlan? = IThemeFileWriterImpl(maxFileSizeBytes = 10L).prepare(
            name = TEST_THEME_NAME,
            snapshot = ThemeSnapshot(),
            createdAt = TEST_THEME_FILE_CREATED_AT,
            fontFiles = emptyMap(),
            wallpaper = null
        )

        assertNull(actualPlan)
    }

    @Test
    fun `writes identical bytes in time zones west and east of UTC`() {
        val inputSnapshot: ThemeSnapshot = ThemeSnapshot(fontId = TEST_IMPORTED_FONT_ID)
        val inputFontFiles: Map<FontId, File> = createPrimaryFontFiles(fontDirectory)
        val actualWest: ByteArray = withDefaultTimeZone(zoneId = "America/Los_Angeles") {
            writeZip(snapshot = inputSnapshot, fontFiles = inputFontFiles, maxFileSizeBytes = GENEROUS_LIMIT_BYTES).bytes
        }
        val actualEast: ByteArray = withDefaultTimeZone(zoneId = "Asia/Tokyo") {
            writeZip(snapshot = inputSnapshot, fontFiles = inputFontFiles, maxFileSizeBytes = GENEROUS_LIMIT_BYTES).bytes
        }

        assertArrayEquals(actualWest, actualEast)
    }

    @Test
    fun `uses the real 20 MB limit`() {
        assertEquals(20L * 1024L * 1024L, ThemeFileFormat.MAX_FILE_SIZE_BYTES)
        val inputOversizedFont: File = createThemeFontFile(directory = fontDirectory, fontId = TEST_IMPORTED_FONT_ID)
        RandomAccessFile(inputOversizedFont, "rw").use { file -> file.setLength(ThemeFileFormat.MAX_FILE_SIZE_BYTES + 1L) }

        val actualResult: ZipWriteResult = writeZip(
            snapshot = ThemeSnapshot(fontId = TEST_IMPORTED_FONT_ID),
            fontFiles = mapOf(TEST_IMPORTED_FONT_ID to inputOversizedFont),
            writer = IThemeFileWriterImpl()
        )

        assertWritten(actualResult, listOf(TEST_IMPORTED_FONT_NAME))
        assertTrue(actualResult.bytes.size <= ThemeFileFormat.MAX_FILE_SIZE_BYTES)
        assertEquals(
            TEST_THEME_FILE_BASE_ENTRIES,
            actualResult.entries.keys.toList()
        )
    }

    private fun assertWriteFailsAfterChangingFont(changeFont: (File) -> Unit) {
        val inputFontFiles: Map<FontId, File> = createPrimaryFontFiles(fontDirectory)
        val inputFontFile: File = inputFontFiles.getValue(TEST_IMPORTED_FONT_ID)
        val writer: IThemeFileWriter = IThemeFileWriterImpl(maxFileSizeBytes = GENEROUS_LIMIT_BYTES)
        val inputPlan: ThemeFilePlan = prepareThemeFile(
            snapshot = ThemeSnapshot(fontId = TEST_IMPORTED_FONT_ID),
            fontFiles = inputFontFiles,
            writer = writer
        )
        changeFont(inputFontFile)

        assertThrows(IOException::class.java) {
            writer.write(output = ByteArrayOutputStream(), plan = inputPlan)
        }
    }

    private fun writeZip(
        snapshot: ThemeSnapshot,
        fontFiles: Map<FontId, File>,
        maxFileSizeBytes: Long,
        wallpaper: ThemeFileWallpaperInput? = null
    ): ZipWriteResult = writeZip(
        snapshot = snapshot,
        fontFiles = fontFiles,
        writer = IThemeFileWriterImpl(maxFileSizeBytes),
        wallpaper = wallpaper
    )

    private fun writeZip(
        snapshot: ThemeSnapshot,
        fontFiles: Map<FontId, File>,
        writer: IThemeFileWriter,
        wallpaper: ThemeFileWallpaperInput? = null
    ): ZipWriteResult {
        val plan: ThemeFilePlan = prepareThemeFile(
            snapshot = snapshot,
            fontFiles = fontFiles,
            wallpaper = wallpaper,
            writer = writer
        )
        val bytes: ByteArray = writeThemeFile(plan = plan, writer = writer)
        return ZipWriteResult(
            plan = plan,
            bytes = bytes,
            entries = unzipEntries(bytes = bytes),
            metadata = zipEntryMetadata(bytes = bytes)
        )
    }

    private fun assertWritten(result: ZipWriteResult, leftOutFontNames: List<String>) {
        assertEquals(leftOutFontNames, result.plan.leftOutFontNames)
    }

    private fun zipEntryMetadata(bytes: ByteArray): List<ZipEntryMetadata> = ZipInputStream(ByteArrayInputStream(bytes)).use { zip ->
        buildList {
            while (true) {
                val entry: ZipEntry = zip.nextEntry ?: break
                add(ZipEntryMetadata(name = entry.name, time = entry.time, comment = entry.comment))
                zip.closeEntry()
            }
        }
    }

    private data class ZipEntryMetadata(val name: String, val time: Long, val comment: String?)

    private data class ZipWriteResult(
        val plan: ThemeFilePlan,
        val bytes: ByteArray,
        val entries: Map<String, ByteArray>,
        val metadata: List<ZipEntryMetadata>
    )
}
