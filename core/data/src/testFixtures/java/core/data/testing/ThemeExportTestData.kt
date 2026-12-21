package core.data.testing

import android.net.Uri
import core.data.appearance.FontId
import core.data.files.FileShareRequest
import core.data.themes.IThemeExportRepository
import core.data.themes.IThemeFileWriter
import core.data.themes.IThemeFileWriterImpl
import core.data.themes.Theme
import core.data.themes.ThemeExportState
import core.data.themes.ThemeFileFormat
import core.data.themes.ThemeFilePlan
import core.data.themes.ThemeSnapshot
import io.mockk.every
import io.mockk.mockk
import java.io.ByteArrayOutputStream
import java.io.File
import java.time.Instant
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.emptyFlow
import org.json.JSONObject

/** The Theme name Theme file and Themes screen tests share. */
const val TEST_THEME_NAME: String = "Work"

/** The second Theme name the Theme tests share. */
const val TEST_OTHER_THEME_NAME: String = "Weekend"

/** The display name the Theme export repository mocks report. */
const val TEST_THEME_FILE_NAME: String = "rail-theme-test" + ThemeFileFormat.FILE_EXTENSION

/** The content URI of the Theme file tests hand to Rail. */
val TEST_THEME_URI: Uri = Uri.parse("content://rail.test/theme" + ThemeFileFormat.FILE_EXTENSION)

/** The creation instant Theme file tests share. */
val TEST_THEME_FILE_CREATED_AT: Instant = Instant.parse("2026-12-21T10:15:30Z")

/** The second Imported font Theme file tests use. */
val TEST_SECOND_IMPORTED_FONT_ID: FontId = FontId("0d2c3b4a-5e6f-4a7b-8c9d-0e1f2a3b4c5d_Other Font.ttf")

/** The name the second Imported font Theme file tests use. */
const val TEST_SECOND_IMPORTED_FONT_NAME: String = "Other Font"

/** The small Theme file size limit tests use to leave out fonts. */
const val TEST_SMALL_THEME_FILE_LIMIT_BYTES: Long = 70_000L

/** The Manifest entry a Theme file starts with, as a literal. */
const val TEST_THEME_FILE_MANIFEST_ENTRY: String = "manifest.json"

/** The assets directory entry a Theme file always holds, as a literal. */
const val TEST_THEME_FILE_ASSETS_ENTRY: String = "assets/"

/** The fonts directory entry a Theme file always holds, as a literal. */
const val TEST_THEME_FILE_FONTS_ENTRY: String = "assets/fonts/"

/** The entries every Theme file holds before any font entry. */
val TEST_THEME_FILE_BASE_ENTRIES: List<String> = listOf(
    TEST_THEME_FILE_MANIFEST_ENTRY,
    TEST_THEME_FILE_ASSETS_ENTRY,
    TEST_THEME_FILE_FONTS_ENTRY
)

/** The snapshot with a primary and a decorative Imported font that Theme file tests share. */
val TEST_TWO_FONT_SNAPSHOT: ThemeSnapshot = ThemeSnapshot(
    fontId = TEST_IMPORTED_FONT_ID,
    twoFontMode = true,
    decorativeFontId = TEST_SECOND_IMPORTED_FONT_ID
)

/** The expected Theme file entry name for [fontId], as a literal. */
fun themeFileFontEntryName(fontId: FontId): String = TEST_THEME_FILE_FONTS_ENTRY + fontId.value

/** A Theme file font fixture for [fontId] in [directory]. */
fun createThemeFontFile(directory: File, fontId: FontId, bytes: ByteArray = TEST_FONT_BYTES): File =
    createTestFontFile(directory = directory, fileName = fontId.value, bytes = bytes)

/** A Theme file font fixture map for the primary Imported font in [directory]. */
fun createPrimaryFontFiles(directory: File): Map<FontId, File> = mapOf(
    TEST_IMPORTED_FONT_ID to createThemeFontFile(directory = directory, fontId = TEST_IMPORTED_FONT_ID)
)

/** The Theme file font fixtures for the primary and second Imported font in [directory]. */
fun createTwoFontFiles(directory: File): Map<FontId, File> = mapOf(
    TEST_IMPORTED_FONT_ID to createThemeFontFile(directory = directory, fontId = TEST_IMPORTED_FONT_ID),
    TEST_SECOND_IMPORTED_FONT_ID to createThemeFontFile(directory = directory, fontId = TEST_SECOND_IMPORTED_FONT_ID)
)

/** A Theme for Theme file, Themes screen and ViewModel tests. */
fun createTheme(
    id: Long = 1L,
    name: String = TEST_THEME_NAME,
    snapshot: ThemeSnapshot = ThemeSnapshot(),
    isCurrent: Boolean = true
): Theme = Theme(id = id, name = name, snapshot = snapshot, isCurrent = isCurrent)

/** The plan [writer] prepares for a Theme named [TEST_THEME_NAME], which must fit its size limit. */
fun prepareThemeFile(
    snapshot: ThemeSnapshot,
    fontFiles: Map<FontId, File> = emptyMap(),
    writer: IThemeFileWriter = IThemeFileWriterImpl()
): ThemeFilePlan = requireNotNull(
    writer.prepare(
        name = TEST_THEME_NAME,
        snapshot = snapshot,
        createdAt = TEST_THEME_FILE_CREATED_AT,
        fontFiles = fontFiles
    )
)

/** The bytes of the Theme file [writer] writes for [plan]. */
fun writeThemeFile(plan: ThemeFilePlan, writer: IThemeFileWriter = IThemeFileWriterImpl()): ByteArray {
    val output: ByteArrayOutputStream = ByteArrayOutputStream()
    writer.write(output = output, plan = plan)
    return output.toByteArray()
}

/** The Manifest of [entries], unzipped from a Theme file. */
fun themeFileManifest(entries: Map<String, ByteArray>): JSONObject =
    JSONObject(String(entries.getValue(TEST_THEME_FILE_MANIFEST_ENTRY), Charsets.UTF_8))

/**
 * A MockK [IThemeExportRepository] reading [state], reporting [shareRequests] and marking a
 * Theme file written when asked to save or share one.
 */
fun createThemeExportRepositoryMock(
    state: MutableStateFlow<ThemeExportState> = MutableStateFlow(ThemeExportState.Idle),
    shareRequests: Flow<FileShareRequest> = emptyFlow()
): IThemeExportRepository {
    val mockThemeExportRepository: IThemeExportRepository = mockk()
    val markWritten: () -> Unit = {
        state.value = ThemeExportState.Written(displayName = TEST_THEME_FILE_NAME, leftOutFontNames = emptyList())
    }
    every { mockThemeExportRepository.state } returns state
    every { mockThemeExportRepository.shareRequests } returns shareRequests
    every { mockThemeExportRepository.saveThemeToFile(any()) } answers { markWritten() }
    every { mockThemeExportRepository.shareTheme(any()) } answers { markWritten() }
    every { mockThemeExportRepository.reportShareFailure() } answers {
        state.value = ThemeExportState.ShareFailed(leftOutFontNames = emptyList())
    }
    return mockThemeExportRepository
}
