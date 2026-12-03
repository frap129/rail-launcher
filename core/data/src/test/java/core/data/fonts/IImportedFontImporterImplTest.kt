package core.data.fonts

import android.content.ContentProvider
import android.content.ContentValues
import android.database.Cursor
import android.database.MatrixCursor
import android.net.Uri
import android.os.ParcelFileDescriptor
import android.provider.OpenableColumns
import core.data.testing.TEST_CORRUPT_FONT_BYTES
import core.data.testing.TEST_FONT_BYTES
import core.data.testing.TEST_SDK
import core.data.testing.TimberLogRecorder
import core.data.testing.createImportedFontStoreMock
import core.data.testing.createTestFontFile
import core.data.testing.privateFontDirectory
import core.data.testing.privateFontFiles
import io.mockk.coEvery
import io.mockk.coVerify
import java.io.File
import java.io.FileNotFoundException
import java.util.UUID
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

private const val FONT_PROVIDER_AUTHORITY: String = "core.data.fonts.test"
private val FONT_PROVIDER_URI: Uri = Uri.parse("content://$FONT_PROVIDER_AUTHORITY/font")
private const val GENERATED_FONT_NAME_PATTERN: String =
    "[0-9a-f]{8}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{12}_Test Font\\.ttf"
private const val SOURCE_FONT_NAME: String = "Test Font.ttf"
private const val MAX_FILE_BYTES_FOR_TEST: Long = 1024L

@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
@Config(manifest = Config.NONE, sdk = [TEST_SDK])
class IImportedFontImporterImplTest {
    private val inputContext = RuntimeEnvironment.getApplication()
    private val inputFontStore: IImportedFontStore = IImportedFontStoreImpl(
        context = inputContext,
        dispatcher = UnconfinedTestDispatcher()
    )
    private val inputFontProvider: FakeFontProvider = Robolectric.buildContentProvider(FakeFontProvider::class.java)
        .create(FONT_PROVIDER_AUTHORITY)
        .get()
    private val importer: IImportedFontImporter = IImportedFontImporterImpl(
        context = inputContext,
        fontStore = inputFontStore,
        dispatcher = UnconfinedTestDispatcher()
    )

    @Test
    fun `imports a font file under a generated Font id`() = runTest {
        val inputUri: Uri = inputFontProvider.provideFont(displayName = SOURCE_FONT_NAME, bytes = TEST_FONT_BYTES)

        val actualResult: FontImportResult = importer.importFont(uri = inputUri)

        assertTrue(actualResult is FontImportResult.Success)
        val actualImportedFont: ImportedFont = (actualResult as FontImportResult.Success).importedFont
        assertEquals("Test Font", actualImportedFont.name)
        assertTrue(actualImportedFont.fontId.value.matches(Regex(GENERATED_FONT_NAME_PATTERN)))
        val actualFile: File = requireNotNull(inputFontStore.fontFile(fontId = actualImportedFont.fontId))
        assertTrue(actualFile.isFile)
        assertEquals(privateFontDirectory(context = inputContext), actualFile.parentFile)
        assertEquals(listOf(actualImportedFont), inputFontStore.importedFonts.value)
    }

    @Test
    fun `rejects a file that is not a font and deletes its copy`() = runTest {
        val inputUri: Uri = inputFontProvider.provideFont(displayName = SOURCE_FONT_NAME, bytes = TEST_CORRUPT_FONT_BYTES)
        val logRecorder: TimberLogRecorder = TimberLogRecorder()
        var actualResult: FontImportResult? = null

        logRecorder.recordSuspending { actualResult = importer.importFont(uri = inputUri) }

        assertEquals(FontImportResult.NotAFont, actualResult)
        assertEquals(emptyList<ImportedFont>(), inputFontStore.importedFonts.value)
        assertEquals(emptyList<File>(), privateFontFiles(context = inputContext))
        logRecorder.assertLogged("it is not a font Rail can read")
    }

    @Test
    fun `rejects a file that is not a ttf or otf font`() = runTest {
        inputFontStore.refresh()
        val inputUri: Uri = inputFontProvider.provideFont(displayName = "Font.png", bytes = TEST_FONT_BYTES)
        val logRecorder: TimberLogRecorder = TimberLogRecorder()
        var actualResult: FontImportResult? = null

        logRecorder.recordSuspending { actualResult = importer.importFont(uri = inputUri) }

        assertEquals(FontImportResult.NotAFont, actualResult)
        assertEquals(emptyList<ImportedFont>(), inputFontStore.importedFonts.value)
        logRecorder.assertLogged("not a .ttf or .otf")
    }

    @Test
    fun `rejects a font file over the per-file limit with its own result`() = runTest {
        inputFontStore.refresh()
        val inputUri: Uri = inputFontProvider.provideFont(displayName = SOURCE_FONT_NAME, bytes = TEST_FONT_BYTES)
        val smallFontImporter: IImportedFontImporter = IImportedFontImporterImpl(
            context = inputContext,
            fontStore = inputFontStore,
            dispatcher = UnconfinedTestDispatcher(),
            maxFontBytes = MAX_FILE_BYTES_FOR_TEST
        )
        val logRecorder: TimberLogRecorder = TimberLogRecorder()
        var actualResult: FontImportResult? = null

        logRecorder.recordSuspending { actualResult = smallFontImporter.importFont(uri = inputUri) }

        assertEquals(FontImportResult.TooLarge, actualResult)
        assertEquals(emptyList<ImportedFont>(), inputFontStore.importedFonts.value)
        assertEquals(emptyList<File>(), privateFontFiles(context = inputContext))
        logRecorder.assertLogged("it is too large")
    }

    @Test
    fun `does not delete an oversized font again after the store rejected it`() =
        assertStoreWriteRejected(writeResult = FontWriteResult.TooLarge, expectedResult = FontImportResult.TooLarge)

    @Test
    fun `does not delete a font again after the store failed to write it`() =
        assertStoreWriteRejected(writeResult = FontWriteResult.Failed, expectedResult = FontImportResult.NotAFont)

    @Test
    fun `deletes the stored font non-cancellably when the import is cancelled`() = runTest {
        val mockFontStore: IImportedFontStore = createImportedFontStoreMock()
        val writeStarted: CompletableDeferred<Unit> = CompletableDeferred()
        coEvery { mockFontStore.write(any(), any(), any()) } coAnswers {
            writeStarted.complete(Unit)
            awaitCancellation()
        }
        coEvery { mockFontStore.deleteFont(any()) } coAnswers {
            assertTrue("Cleanup ran in a cancelled coroutine", currentCoroutineContext().isActive)
        }
        val importerWithMockStore: IImportedFontImporter = IImportedFontImporterImpl(
            context = inputContext,
            fontStore = mockFontStore,
            dispatcher = UnconfinedTestDispatcher()
        )
        val inputUri: Uri = inputFontProvider.provideFont(displayName = SOURCE_FONT_NAME, bytes = TEST_FONT_BYTES)
        val importJob = launch(start = CoroutineStart.UNDISPATCHED) {
            importerWithMockStore.importFont(uri = inputUri)
        }

        writeStarted.await()
        importJob.cancel()
        importJob.join()

        coVerify(exactly = 1) { mockFontStore.deleteFont(any()) }
    }

    @Test
    fun `keeps an imported font inside the private fonts directory`() = runTest {
        val inputUri: Uri = inputFontProvider.provideFont(displayName = "../../evil.ttf", bytes = TEST_FONT_BYTES)

        val actualResult: FontImportResult = importer.importFont(uri = inputUri)

        assertTrue(actualResult is FontImportResult.Success)
        val actualImportedFont: ImportedFont = (actualResult as FontImportResult.Success).importedFont
        assertEquals("evil", actualImportedFont.name)
        val actualFile: File = requireNotNull(inputFontStore.fontFile(fontId = actualImportedFont.fontId))
        assertEquals(privateFontDirectory(context = inputContext), actualFile.parentFile)
        assertTrue(actualFile.canonicalPath.startsWith(privateFontDirectory(context = inputContext).canonicalPath))
    }

    @Test
    fun `leaves no file when the picked font cannot be read`() = runTest {
        val inputUri: Uri = inputFontProvider.provideFont(displayName = SOURCE_FONT_NAME, bytes = TEST_FONT_BYTES)
        inputFontProvider.failToOpen = true

        val actualResult: FontImportResult = importer.importFont(uri = inputUri)

        assertEquals(FontImportResult.NotAFont, actualResult)
        assertEquals(emptyList<File>(), privateFontFiles(context = inputContext))
    }

    private fun assertStoreWriteRejected(writeResult: FontWriteResult, expectedResult: FontImportResult) = runTest {
        val mockFontStore: IImportedFontStore = createImportedFontStoreMock()
        coEvery { mockFontStore.write(any(), any(), any()) } returns writeResult
        val importerWithMockStore: IImportedFontImporter = IImportedFontImporterImpl(
            context = inputContext,
            fontStore = mockFontStore,
            dispatcher = UnconfinedTestDispatcher()
        )
        val inputUri: Uri = inputFontProvider.provideFont(displayName = SOURCE_FONT_NAME, bytes = TEST_FONT_BYTES)

        val actualResult: FontImportResult = importerWithMockStore.importFont(uri = inputUri)

        assertEquals(expectedResult, actualResult)
        coVerify(exactly = 0) { mockFontStore.deleteFont(any()) }
    }
}

/** A content provider that hands out [sourceFile] as a picked font named [displayName]. */
class FakeFontProvider : ContentProvider() {
    var displayName: String = ""
    var sourceFile: File? = null
    var failToOpen: Boolean = false

    /** Points this provider at [bytes] named [displayName] and returns the URI picking them. */
    fun provideFont(displayName: String, bytes: ByteArray): Uri {
        this.displayName = displayName
        sourceFile = createTestFontFile(
            directory = requireNotNull(context).cacheDir,
            fileName = "source-font-${UUID.randomUUID()}.ttf",
            bytes = bytes
        )
        return FONT_PROVIDER_URI
    }

    override fun onCreate(): Boolean = true

    override fun query(
        uri: Uri,
        projection: Array<out String>?,
        selection: String?,
        selectionArgs: Array<out String>?,
        sortOrder: String?
    ): Cursor = MatrixCursor(arrayOf(OpenableColumns.DISPLAY_NAME)).apply { addRow(arrayOf(displayName)) }

    override fun openFile(uri: Uri, mode: String): ParcelFileDescriptor {
        if (failToOpen) throw FileNotFoundException("The picked font cannot be read")
        return ParcelFileDescriptor.open(requireNotNull(sourceFile), ParcelFileDescriptor.MODE_READ_ONLY)
    }

    override fun getType(uri: Uri): String = "font/ttf"

    override fun insert(uri: Uri, values: ContentValues?): Uri? = null

    override fun delete(uri: Uri, selection: String?, selectionArgs: Array<out String>?): Int = 0

    override fun update(uri: Uri, values: ContentValues?, selection: String?, selectionArgs: Array<out String>?): Int = 0
}
