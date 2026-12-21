package core.data.files

import android.content.Context
import core.data.testing.BlockedInputStream
import core.data.testing.STALLED_TEST_TIMEOUT
import core.data.testing.TEST_SDK
import core.data.testing.createZip
import java.io.File
import kotlinx.coroutines.Deferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

private const val READ_FILE_PREFIX: String = "zip-reader-test-"
private const val MAX_FILE_SIZE_BYTES: Long = 1024L
private const val MAX_ENTRY_COUNT: Int = 4
private const val ENTRY_NAME: String = "manifest.json"

@RunWith(RobolectricTestRunner::class)
@Config(manifest = Config.NONE, sdk = [TEST_SDK])
class ZipArchiveReaderTest {
    private val context: Context = RuntimeEnvironment.getApplication()
    private val inputZip: ByteArray = createZip(entries = listOf(ENTRY_NAME to byteArrayOf(1)))
    private val reader: ZipArchiveReader = ZipArchiveReader(
        context = context,
        readFilePrefix = READ_FILE_PREFIX,
        maxFileSizeBytes = MAX_FILE_SIZE_BYTES,
        maxEntryCount = MAX_ENTRY_COUNT,
        log = ZipReadLog(formatName = "Test", includesCause = false)
    )

    @Test
    fun `a blocked read keeps its file when another read removes stale files`() = runTest(timeout = STALLED_TEST_TIMEOUT) {
        val inputStaleFile: File = File(context.cacheDir, READ_FILE_PREFIX + "stale").apply { writeText("stale") }
        val inputBlockedStream: BlockedInputStream = BlockedInputStream(bytes = inputZip)
        val blockedRead: Deferred<ZipOpenResult> = backgroundScope.async(Dispatchers.IO) { reader.open(input = inputBlockedStream) }
        try {
            inputBlockedStream.awaitBlockedRead()
            inputStaleFile.writeText("stale")

            (reader.open(input = inputZip.inputStream()) as ZipOpenResult.Ready).archive.close()
        } finally {
            inputBlockedStream.release()
        }

        val actualResult: ZipOpenResult = blockedRead.await()
        assertTrue(actualResult is ZipOpenResult.Ready)
        assertFalse(inputStaleFile.exists())
        (actualResult as ZipOpenResult.Ready).archive.use { archive: ZipArchive ->
            assertEquals(listOf(ENTRY_NAME), archive.entries.map { entry -> entry.name })
        }
        assertEquals(
            emptyList<File>(),
            context.cacheDir.listFiles().orEmpty().filter { file: File -> file.name.startsWith(READ_FILE_PREFIX) }
        )
    }
}
