package core.data.fonts

import core.data.appearance.FontId
import core.data.files.PRIVATE_FILE_TEMP_SUFFIX
import core.data.testing.TEST_CORRUPT_FONT_BYTES
import core.data.testing.TEST_FONT_BYTES
import core.data.testing.TEST_FONT_MAX_BYTES
import core.data.testing.TEST_IMPORTED_FONT
import core.data.testing.TEST_IMPORTED_FONT_ID
import core.data.testing.TEST_SDK
import core.data.testing.TimberLogRecorder
import core.data.testing.privateFontDirectory
import core.data.testing.privateFontFiles
import java.io.File
import java.io.IOException
import java.io.InputStream
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

private const val INTERRUPTED_FONT_BYTES: Int = 16
private const val COPY_RELEASE_TIMEOUT_SECONDS: Long = 5L
private val SECOND_IMPORTED_FONT_ID: FontId = FontId("a1b2c3d4-e5f6-4a7b-8c9d-0e1f2a3b4c5d_Alpha.ttf")
private val SECOND_IMPORTED_FONT: ImportedFont = ImportedFont(fontId = SECOND_IMPORTED_FONT_ID, name = "Alpha")
private val CORRUPT_FONT_ID: FontId = FontId("c1d2e3f4-a5b6-4c7d-8e9f-0a1b2c3d4e5f_Corrupt.ttf")

@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
@Config(manifest = Config.NONE, sdk = [TEST_SDK])
class IImportedFontStoreImplTest {
    private val inputContext = RuntimeEnvironment.getApplication()
    private val inputDirectory: File = privateFontDirectory(context = inputContext)
    private val store: IImportedFontStore = IImportedFontStoreImpl(
        context = inputContext,
        dispatcher = UnconfinedTestDispatcher()
    )

    @Test
    fun `lists the stored fonts it can draw, sorted by name`() = runTest {
        inputDirectory.mkdirs()
        inputDirectory.resolve(TEST_IMPORTED_FONT_ID.value).writeBytes(TEST_FONT_BYTES)
        inputDirectory.resolve(SECOND_IMPORTED_FONT_ID.value).writeBytes(TEST_FONT_BYTES)
        inputDirectory.resolve(CORRUPT_FONT_ID.value).writeBytes(TEST_CORRUPT_FONT_BYTES)
        val logRecorder: TimberLogRecorder = TimberLogRecorder()

        logRecorder.recordSuspending { store.refresh() }

        assertEquals(listOf(SECOND_IMPORTED_FONT, TEST_IMPORTED_FONT), store.importedFonts.value)
        logRecorder.assertLogged(CORRUPT_FONT_ID.value)
    }

    @Test
    fun `writes a font file and adds it to the list`() = runTest {
        val actualResult: FontWriteResult = store.write(
            fileName = TEST_IMPORTED_FONT_ID.value,
            source = TEST_FONT_BYTES.inputStream(),
            maxBytes = TEST_FONT_MAX_BYTES
        )

        assertEquals(FontWriteResult.Written(file = File(inputDirectory, TEST_IMPORTED_FONT_ID.value)), actualResult)
        assertEquals(listOf(TEST_IMPORTED_FONT), store.importedFonts.value)
    }

    @Test
    fun `deletes the file and removes it from the list`() = runTest {
        store.write(
            fileName = TEST_IMPORTED_FONT_ID.value,
            source = TEST_FONT_BYTES.inputStream(),
            maxBytes = TEST_FONT_MAX_BYTES
        )

        store.deleteFont(fontId = TEST_IMPORTED_FONT_ID)

        assertNull(store.fontFile(fontId = TEST_IMPORTED_FONT_ID))
        assertEquals(emptyList<ImportedFont>(), store.importedFonts.value)
    }

    @Test
    fun `resolves the stored file and refuses a Font id that escapes the directory`() = runTest {
        inputDirectory.mkdirs()
        inputDirectory.resolve(TEST_IMPORTED_FONT_ID.value).writeBytes(TEST_FONT_BYTES)

        assertEquals(File(inputDirectory, TEST_IMPORTED_FONT_ID.value), store.fontFile(fontId = TEST_IMPORTED_FONT_ID))
        assertNull(store.fontFile(fontId = FontId(value = "../app_database")))
    }

    @Test
    fun `rejects a file over the per-file limit and deletes it`() = runTest {
        store.refresh()

        val actualResult: FontWriteResult = store.write(
            fileName = TEST_IMPORTED_FONT_ID.value,
            source = TEST_FONT_BYTES.inputStream(),
            maxBytes = 1024L
        )

        assertEquals(FontWriteResult.TooLarge, actualResult)
        assertFalse(File(inputDirectory, TEST_IMPORTED_FONT_ID.value).exists())
        assertEquals(emptyList<ImportedFont>(), store.importedFonts.value)
    }

    @Test
    fun `rejects an unsafe file name`() = runTest {
        val actualResult: FontWriteResult = store.write(
            fileName = "../evil.ttf",
            source = TEST_FONT_BYTES.inputStream(),
            maxBytes = TEST_FONT_MAX_BYTES
        )

        assertEquals(FontWriteResult.Failed, actualResult)
        assertFalse(File(inputContext.filesDir, "evil.ttf").exists())
    }

    @Test
    fun `keeps the font out of its stored name until it is fully written`() = runTest {
        val inputSource: InputStream = object : InputStream() {
            private val source: InputStream = TEST_FONT_BYTES.inputStream()

            override fun read(): Int = source.read()

            override fun read(buffer: ByteArray, offset: Int, length: Int): Int {
                assertFalse(File(inputDirectory, TEST_IMPORTED_FONT_ID.value).exists())
                return source.read(buffer, offset, length)
            }
        }

        val actualResult: FontWriteResult = store.write(
            fileName = TEST_IMPORTED_FONT_ID.value,
            source = inputSource,
            maxBytes = TEST_FONT_MAX_BYTES
        )

        assertEquals(FontWriteResult.Written(file = File(inputDirectory, TEST_IMPORTED_FONT_ID.value)), actualResult)
        assertTrue(File(inputDirectory, TEST_IMPORTED_FONT_ID.value).isFile)
    }

    @Test
    fun `leaves no font file when the source fails mid-write`() = runTest {
        val inputSource: InputStream = object : InputStream() {
            private val source: InputStream = TEST_FONT_BYTES.inputStream()
            private var bytesRead: Int = 0

            override fun read(): Int = source.read()

            override fun read(buffer: ByteArray, offset: Int, length: Int): Int {
                if (bytesRead >= INTERRUPTED_FONT_BYTES) {
                    assertFalse(File(inputDirectory, TEST_IMPORTED_FONT_ID.value).exists())
                    throw IOException("The font source was interrupted")
                }
                val read: Int = source.read(buffer, offset, length.coerceAtMost(INTERRUPTED_FONT_BYTES - bytesRead))
                if (read > 0) bytesRead += read
                return read
            }
        }
        val logRecorder: TimberLogRecorder = TimberLogRecorder()
        var actualResult: FontWriteResult? = null

        logRecorder.recordSuspending {
            actualResult = store.write(
                fileName = TEST_IMPORTED_FONT_ID.value,
                source = inputSource,
                maxBytes = TEST_FONT_MAX_BYTES
            )
        }

        assertEquals(FontWriteResult.Failed, actualResult)
        assertEquals(emptyList<File>(), privateFontFiles(context = inputContext))
        logRecorder.assertLogged("Could not store an Imported font file")
    }

    @Test
    fun `rethrows cancellation without leaving a font file or logging a write failure`() = runTest {
        val inputSource: InputStream = object : InputStream() {
            private var isFirstRead: Boolean = true

            override fun read(): Int = if (isFirstRead) {
                isFirstRead = false
                TEST_FONT_BYTES.first().toInt() and 0xFF
            } else {
                throw CancellationException("The font import was cancelled")
            }
        }
        val logRecorder: TimberLogRecorder = TimberLogRecorder()
        var actualException: Throwable? = null

        try {
            logRecorder.recordSuspending {
                store.write(
                    fileName = TEST_IMPORTED_FONT_ID.value,
                    source = inputSource,
                    maxBytes = TEST_FONT_MAX_BYTES
                )
            }
        } catch (exception: Throwable) {
            actualException = exception
        }

        assertTrue(actualException is CancellationException)
        assertEquals(emptyList<File>(), privateFontFiles(context = inputContext))
        logRecorder.assertNotLogged("Could not store an Imported font file")
    }

    @Test
    fun `stops a cancelled import before it stores the font`() = runTest {
        val ioStore: IImportedFontStore = IImportedFontStoreImpl(
            context = inputContext,
            dispatcher = Dispatchers.IO
        )
        val inputSource: BlockingFontSource = BlockingFontSource()
        val importJob: Job = launch(start = CoroutineStart.UNDISPATCHED) {
            ioStore.write(
                fileName = TEST_IMPORTED_FONT_ID.value,
                source = inputSource,
                maxBytes = TEST_FONT_MAX_BYTES
            )
        }

        assertTrue(inputSource.awaitCopyStarted())
        importJob.cancel()
        inputSource.releaseCopy()
        importJob.join()

        assertEquals(emptyList<File>(), privateFontFiles(context = inputContext))
        assertEquals(emptyList<ImportedFont>(), ioStore.importedFonts.value.orEmpty())
    }

    @Test
    fun `removes a leftover temporary font file on refresh`() = runTest {
        inputDirectory.mkdirs()
        val inputTempFile: File = inputDirectory
            .resolve(TEST_IMPORTED_FONT_ID.value + PRIVATE_FILE_TEMP_SUFFIX)
            .apply { writeBytes(TEST_FONT_BYTES) }

        store.refresh()

        assertFalse(inputTempFile.exists())
        assertEquals(emptyList<ImportedFont>(), store.importedFonts.value)
    }

    @Test
    fun `keeps the temporary file of an import in progress when it refreshes again`() = runTest {
        inputDirectory.mkdirs()
        store.refresh()
        val inputTempFile: File = inputDirectory
            .resolve(TEST_IMPORTED_FONT_ID.value + PRIVATE_FILE_TEMP_SUFFIX)
            .apply { writeBytes(TEST_FONT_BYTES) }

        store.refresh()

        assertTrue(inputTempFile.isFile)
    }

    @Test
    fun `removes a leftover temporary font file before its first import`() = runTest {
        inputDirectory.mkdirs()
        val inputTempFile: File = inputDirectory
            .resolve(SECOND_IMPORTED_FONT_ID.value + PRIVATE_FILE_TEMP_SUFFIX)
            .apply { writeBytes(TEST_FONT_BYTES) }

        store.write(fileName = TEST_IMPORTED_FONT_ID.value, source = TEST_FONT_BYTES.inputStream(), maxBytes = TEST_FONT_MAX_BYTES)

        assertFalse(inputTempFile.exists())
    }

    @Test
    fun `cleans up the temporary file when the font cannot be renamed into place`() = runTest {
        inputDirectory.mkdirs()
        val inputBlockedFile: File = inputDirectory.resolve(TEST_IMPORTED_FONT_ID.value).apply { mkdirs() }

        val actualResult: FontWriteResult = store.write(
            fileName = TEST_IMPORTED_FONT_ID.value,
            source = TEST_FONT_BYTES.inputStream(),
            maxBytes = TEST_FONT_MAX_BYTES
        )

        assertEquals(FontWriteResult.Failed, actualResult)
        assertFalse(inputDirectory.resolve(TEST_IMPORTED_FONT_ID.value + PRIVATE_FILE_TEMP_SUFFIX).exists())
        assertTrue(inputBlockedFile.isDirectory)
        assertEquals(emptyList<ImportedFont>(), store.importedFonts.value.orEmpty())
    }
}

/** A font source that blocks after its first byte until the test releases it, so the import can be cancelled mid-copy. */
private class BlockingFontSource : InputStream() {
    private val copyStarted: CountDownLatch = CountDownLatch(1)
    private val copyReleased: CountDownLatch = CountDownLatch(1)
    private var isFirstRead: Boolean = true

    override fun read(): Int = throw UnsupportedOperationException("The store reads a buffer")

    override fun read(buffer: ByteArray, offset: Int, length: Int): Int {
        if (isFirstRead) {
            isFirstRead = false
            buffer[offset] = TEST_FONT_BYTES.first()
            return 1
        }
        copyStarted.countDown()
        check(copyReleased.await(COPY_RELEASE_TIMEOUT_SECONDS, TimeUnit.SECONDS)) {
            "The test did not release the font source"
        }
        return -1
    }

    fun awaitCopyStarted(): Boolean = copyStarted.await(COPY_RELEASE_TIMEOUT_SECONDS, TimeUnit.SECONDS)

    fun releaseCopy() {
        copyReleased.countDown()
    }
}
