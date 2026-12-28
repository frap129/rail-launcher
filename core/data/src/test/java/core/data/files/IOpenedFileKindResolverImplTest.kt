package core.data.files

import android.content.ContentResolver
import android.content.Context
import android.database.MatrixCursor
import android.net.Uri
import android.os.CancellationSignal
import android.os.OperationCanceledException
import android.provider.OpenableColumns
import core.data.testing.TEST_BACKUP_FILE_NAME
import core.data.testing.TEST_BACKUP_URI
import core.data.testing.TEST_OPAQUE_CONTENT_URI
import core.data.testing.TEST_SDK
import core.data.testing.TEST_THEME_FILE_NAME
import core.data.testing.TEST_THEME_URI
import core.data.testing.TimberLogRecorder
import core.data.testing.awaitUninterruptibly
import core.data.testing.createDeeplyNestedJsonArray
import core.data.testing.createDownloadsContext
import core.data.testing.createZip
import core.data.testing.stubStoredDisplayName
import io.mockk.CapturingSlot
import io.mockk.every
import io.mockk.mockk
import io.mockk.slot
import io.mockk.verify
import java.io.ByteArrayInputStream
import java.io.IOException
import java.io.InputStream
import java.util.concurrent.CountDownLatch
import java.util.concurrent.ExecutorService
import java.util.concurrent.Executors
import kotlin.coroutines.CoroutineContext
import kotlin.time.Duration.Companion.seconds
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Deferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.async
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestResult
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.withContext
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

private const val SHORT_TIMEOUT_MILLIS: Long = 50L
private const val DEFAULT_TEST_TIMEOUT_MILLIS: Long = 2_000L
private const val TEST_READER_THREAD_NAME: String = "opened-file-kind-reader"
private const val THEME_MANIFEST_JSON: String = """{"format_version":1,"name":"Work","theme":{"version":1}}"""
private const val GENERIC_DISPLAY_NAME: String = "document"
private const val LEGACY_THEME_FILE_NAME: String = "rail-theme-2026-12-28-111816.rlt.zip"
private const val LEGACY_BACKUP_FILE_NAME: String = "rail-backup-2026-12-28-113127.rlb.zip"
private const val UNRELATED_MANIFEST_JSON: String = """{"format_version":1}"""
private const val PRIVATE_DISPLAY_NAME: String = "private-theme-name"
private const val PRIVATE_URI_PATH: String = "private-document"
private const val LARGE_MANIFEST_PADDING_BYTES: Int = 300 * 1024

@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [TEST_SDK])
class IOpenedFileKindResolverImplTest {
    private val mockContentResolver: ContentResolver = mockk(relaxed = true)
    private val mockContext: Context = createDownloadsContext(contentResolver = mockContentResolver)

    @Test
    fun `a content URI ending in the Theme extension resolves as a Theme file without reading the provider`() = runTest {
        val resolver: IOpenedFileKindResolver = createResolver()

        val actualKind: OpenedFileKind? = resolver.resolveKind(uri = TEST_THEME_URI)

        assertEquals(OpenedFileKind.THEME, actualKind)
        verify(exactly = 0) { mockContentResolver.query(any(), any(), any(), any(), any(), any()) }
        verify(exactly = 0) { mockContentResolver.openInputStream(any()) }
    }

    @Test
    fun `a content URI ending in the Backup extension resolves as a Backup file without reading the provider`() = runTest {
        val resolver: IOpenedFileKindResolver = createResolver()

        val actualKind: OpenedFileKind? = resolver.resolveKind(uri = TEST_BACKUP_URI)

        assertEquals(OpenedFileKind.BACKUP, actualKind)
        verify(exactly = 0) { mockContentResolver.query(any(), any(), any(), any(), any(), any()) }
        verify(exactly = 0) { mockContentResolver.openInputStream(any()) }
    }

    @Test
    fun `a non-content URI resolves as nothing without reading a provider`() = runTest {
        val resolver: IOpenedFileKindResolver = createResolver()

        val actualKind: OpenedFileKind? = resolver.resolveKind(uri = Uri.parse("file:///Download/rail-theme.rlt"))

        assertNull(actualKind)
        verify(exactly = 0) { mockContentResolver.query(any(), any(), any(), any(), any(), any()) }
        verify(exactly = 0) { mockContentResolver.openInputStream(any()) }
    }

    @Test
    fun `an opaque URI whose provider name ends in the Theme extension resolves as a Theme file`() = runTest {
        mockContentResolver.stubStoredDisplayName(uri = TEST_OPAQUE_CONTENT_URI, name = TEST_THEME_FILE_NAME)
        val resolver: IOpenedFileKindResolver = createResolver()

        val actualKind: OpenedFileKind? = resolver.resolveKind(uri = TEST_OPAQUE_CONTENT_URI)

        assertEquals(OpenedFileKind.THEME, actualKind)
        verify(exactly = 0) { mockContentResolver.openInputStream(any()) }
    }

    @Test
    fun `an opaque URI whose provider name ends in the Backup extension resolves as a Backup file`() = runTest {
        mockContentResolver.stubStoredDisplayName(uri = TEST_OPAQUE_CONTENT_URI, name = TEST_BACKUP_FILE_NAME)
        val resolver: IOpenedFileKindResolver = createResolver()

        val actualKind: OpenedFileKind? = resolver.resolveKind(uri = TEST_OPAQUE_CONTENT_URI)

        assertEquals(OpenedFileKind.BACKUP, actualKind)
        verify(exactly = 0) { mockContentResolver.openInputStream(any()) }
    }

    @Test
    fun `an opaque URI whose provider name ends in the old Theme zip suffix resolves as a Theme file`() = runTest {
        mockContentResolver.stubStoredDisplayName(uri = TEST_OPAQUE_CONTENT_URI, name = LEGACY_THEME_FILE_NAME)
        stubStream(uri = TEST_OPAQUE_CONTENT_URI, bytes = createRailZip(manifestJson = THEME_MANIFEST_JSON))
        val resolver: IOpenedFileKindResolver = createResolver()

        val actualKind: OpenedFileKind? = resolver.resolveKind(uri = TEST_OPAQUE_CONTENT_URI)

        assertEquals(OpenedFileKind.THEME, actualKind)
    }

    @Test
    fun `an opaque URI whose provider name ends in the old Backup zip suffix resolves as a Backup file`() = runTest {
        mockContentResolver.stubStoredDisplayName(uri = TEST_OPAQUE_CONTENT_URI, name = LEGACY_BACKUP_FILE_NAME)
        stubStream(
            uri = TEST_OPAQUE_CONTENT_URI,
            bytes = createRailZip(manifestJson = createBackupManifestJson(formatVersion = 1, databaseSchemaVersion = 1))
        )
        val resolver: IOpenedFileKindResolver = createResolver()

        val actualKind: OpenedFileKind? = resolver.resolveKind(uri = TEST_OPAQUE_CONTENT_URI)

        assertEquals(OpenedFileKind.BACKUP, actualKind)
    }

    @Test
    fun `an opaque URI with a generic display name resolves the Manifest's Theme file`() = runTest {
        mockContentResolver.stubStoredDisplayName(uri = TEST_OPAQUE_CONTENT_URI, name = GENERIC_DISPLAY_NAME)
        stubStream(uri = TEST_OPAQUE_CONTENT_URI, bytes = createRailZip(manifestJson = THEME_MANIFEST_JSON))
        val resolver: IOpenedFileKindResolver = createResolver()

        val actualKind: OpenedFileKind? = resolver.resolveKind(uri = TEST_OPAQUE_CONTENT_URI)

        assertEquals(OpenedFileKind.THEME, actualKind)
    }

    @Test
    fun `an opaque URI with no display name resolves the Manifest's Backup file`() = runTest {
        stubStream(
            uri = TEST_OPAQUE_CONTENT_URI,
            bytes = createRailZip(manifestJson = createBackupManifestJson(formatVersion = 1, databaseSchemaVersion = 1))
        )
        val resolver: IOpenedFileKindResolver = createResolver()

        val actualKind: OpenedFileKind? = resolver.resolveKind(uri = TEST_OPAQUE_CONTENT_URI)

        assertEquals(OpenedFileKind.BACKUP, actualKind)
    }

    @Test
    fun `an opaque URI with no display name resolves a version 2 Backup Manifest`() = runTest {
        stubStream(
            uri = TEST_OPAQUE_CONTENT_URI,
            bytes = createRailZip(manifestJson = createBackupManifestJson(formatVersion = 2, databaseSchemaVersion = 55, themesCount = 2))
        )
        val resolver: IOpenedFileKindResolver = createResolver()

        val actualKind: OpenedFileKind? = resolver.resolveKind(uri = TEST_OPAQUE_CONTENT_URI)

        assertEquals(OpenedFileKind.BACKUP, actualKind)
    }

    @Test
    fun `a Theme Manifest over 256 KB resolves as a Theme file`() = runTest {
        val inputLargeManifest: String =
            """{"format_version":1,"name":"Work","theme":{"version":1},"padding":"${"x".repeat(LARGE_MANIFEST_PADDING_BYTES)}"}"""
        stubStream(uri = TEST_OPAQUE_CONTENT_URI, bytes = createRailZip(manifestJson = inputLargeManifest))
        val resolver: IOpenedFileKindResolver = createResolver()

        val actualKind: OpenedFileKind? = resolver.resolveKind(uri = TEST_OPAQUE_CONTENT_URI)

        assertEquals(OpenedFileKind.THEME, actualKind)
    }

    @Test
    fun `a provider that throws on the display name falls back to the Manifest`() = runTest {
        every { mockContentResolver.query(any(), any(), any(), any(), any(), any()) } throws SecurityException("denied")
        stubStream(uri = TEST_OPAQUE_CONTENT_URI, bytes = createRailZip(manifestJson = THEME_MANIFEST_JSON))
        val resolver: IOpenedFileKindResolver = createResolver()

        val actualKind: OpenedFileKind? = resolver.resolveKind(uri = TEST_OPAQUE_CONTENT_URI)

        assertEquals(OpenedFileKind.THEME, actualKind)
    }

    @Test
    fun `a provider that returns no file resolves as nothing`() = runTest {
        every { mockContentResolver.openInputStream(any()) } returns null
        val resolver: IOpenedFileKindResolver = createResolver()

        val actualKind: OpenedFileKind? = resolver.resolveKind(uri = TEST_OPAQUE_CONTENT_URI)

        assertNull(actualKind)
    }

    @Test
    fun `a provider whose file cannot be opened resolves as nothing`() = runTest {
        every { mockContentResolver.openInputStream(any()) } throws IOException("gone")
        val resolver: IOpenedFileKindResolver = createResolver()

        val actualKind: OpenedFileKind? = resolver.resolveKind(uri = TEST_OPAQUE_CONTENT_URI)

        assertNull(actualKind)
    }

    @Test
    fun `a zip whose Manifest is not the first entry resolves as nothing`() = runTest {
        stubStream(
            uri = TEST_OPAQUE_CONTENT_URI,
            bytes = createZip(
                entries = listOf(
                    "assets/" to ByteArray(0),
                    "manifest.json" to THEME_MANIFEST_JSON.toByteArray(Charsets.UTF_8)
                )
            )
        )
        val resolver: IOpenedFileKindResolver = createResolver()

        val actualKind: OpenedFileKind? = resolver.resolveKind(uri = TEST_OPAQUE_CONTENT_URI)

        assertNull(actualKind)
    }

    @Test
    fun `a Manifest that names neither a Theme nor a Backup file resolves as nothing`() = runTest {
        stubStream(uri = TEST_OPAQUE_CONTENT_URI, bytes = createRailZip(manifestJson = UNRELATED_MANIFEST_JSON))
        val resolver: IOpenedFileKindResolver = createResolver()

        val actualKind: OpenedFileKind? = resolver.resolveKind(uri = TEST_OPAQUE_CONTENT_URI)

        assertNull(actualKind)
    }

    @Test
    fun `reads the provider display name and Manifest on the injected dispatcher`() = runTest {
        val inputDispatcher: NamedThreadDispatcher = NamedThreadDispatcher(threadName = TEST_READER_THREAD_NAME)
        try {
            var actualDisplayNameThread: Thread? = null
            var actualManifestThread: Thread? = null
            every { mockContentResolver.query(any(), any(), any(), any(), any(), any()) } answers {
                actualDisplayNameThread = Thread.currentThread()
                MatrixCursor(arrayOf(OpenableColumns.DISPLAY_NAME)).apply { addRow(arrayOf(GENERIC_DISPLAY_NAME)) }
            }
            val inputZip: ByteArray = createRailZip(manifestJson = THEME_MANIFEST_JSON)
            every { mockContentResolver.openInputStream(any()) } answers {
                actualManifestThread = Thread.currentThread()
                ByteArrayInputStream(inputZip)
            }
            val resolver: IOpenedFileKindResolver = createResolver(inputDispatcher = inputDispatcher)

            val actualKind: OpenedFileKind? = resolveOnDefault(resolver = resolver, uri = TEST_OPAQUE_CONTENT_URI)

            assertEquals(OpenedFileKind.THEME, actualKind)
            val expectedThread: Thread = requireNotNull(inputDispatcher.createdThread)
            assertSame(expectedThread, actualDisplayNameThread)
            assertSame(expectedThread, actualManifestThread)
        } finally {
            inputDispatcher.close()
        }
    }

    @Test
    fun `a provider that ignores interruption returns nothing at the timeout`() = runHangingResolverTest(
        stubProvider = { stubHangingQuery() },
        assertResult = { actualKind: OpenedFileKind?, _: Deferred<OpenedFileKind?> -> assertNull(actualKind) }
    )

    @Test
    fun `a query blocked until its signal is cancelled is released at the timeout`() = runHangingResolverTest(
        stubProvider = { stubHangingQuery(releaseOnSignalCancel = true) },
        assertResult = { actualKind: OpenedFileKind?, _: Deferred<OpenedFileKind?> ->
            assertNull(actualKind)
            assertTrue("The provider query was not cancelled", querySignal?.isCanceled == true)
            assertEquals(0L, releaseProvider.count)
            verify(exactly = 0) { mockContentResolver.openInputStream(any()) }
        }
    )

    @Test
    fun `cancelling the caller cancels the blocked provider read`() = runHangingResolverTest(
        waitEnd = HangingWaitEnd.CALLER_CANCELLATION,
        stubProvider = { stubHangingQuery(releaseOnSignalCancel = true) },
        assertResult = { _: OpenedFileKind?, read: Deferred<OpenedFileKind?> ->
            assertTrue(read.isCancelled)
            assertTrue("The provider query was not cancelled", querySignal?.isCanceled == true)
            assertEquals(0L, releaseProvider.count)
            verify(exactly = 0) { mockContentResolver.openInputStream(any()) }
        }
    )

    @Test
    fun `an openInputStream that hangs returns nothing at the timeout`() = runHangingResolverTest(
        stubProvider = {
            mockContentResolver.stubStoredDisplayName(uri = TEST_OPAQUE_CONTENT_URI, name = GENERIC_DISPLAY_NAME)
            stubHangingOpenInputStream()
        },
        assertResult = { actualKind: OpenedFileKind?, _: Deferred<OpenedFileKind?> ->
            assertNull(actualKind)
            verify(exactly = 1) { mockContentResolver.openInputStream(TEST_OPAQUE_CONTENT_URI) }
        }
    )

    @Test
    fun `a hanging stream read returns nothing at the timeout`() = runHangingResolverTest(
        stubProvider = {
            mockContentResolver.stubStoredDisplayName(uri = TEST_OPAQUE_CONTENT_URI, name = GENERIC_DISPLAY_NAME)
            stubHangingStream()
        },
        assertResult = { actualKind: OpenedFileKind?, _: Deferred<OpenedFileKind?> ->
            assertNull(actualKind)
            verify(exactly = 1) { mockContentResolver.openInputStream(TEST_OPAQUE_CONTENT_URI) }
        }
    )

    @Test
    fun `an OperationCanceledException from the query resolves as nothing without opening the stream`() = runTest {
        every { mockContentResolver.query(any(), any(), any(), any(), any(), any()) } throws OperationCanceledException()
        val resolver: IOpenedFileKindResolver = createResolver()

        val actualKind: OpenedFileKind? = resolver.resolveKind(uri = TEST_OPAQUE_CONTENT_URI)

        assertNull(actualKind)
        verify(exactly = 0) { mockContentResolver.openInputStream(any()) }
    }

    @Test
    fun `a malformed Manifest resolves as nothing and logs a generic message`() = runTest {
        val inputManifest: String = """{"broken":"private-manifest-content""""
        stubStream(uri = TEST_OPAQUE_CONTENT_URI, bytes = createRailZip(manifestJson = inputManifest))
        val resolver: IOpenedFileKindResolver = createResolver()
        val recorder: TimberLogRecorder = TimberLogRecorder()
        var actualKind: OpenedFileKind? = null

        recorder.recordSuspending { actualKind = resolver.resolveKind(uri = TEST_OPAQUE_CONTENT_URI) }

        assertNull(actualKind)
        recorder.assertLogged("Could not read the opened file's Manifest")
        recorder.assertNotLogged("private-manifest-content")
    }

    @Test
    fun `a Manifest nested too deeply to parse resolves as nothing`() = runTest {
        val inputManifest: String = """{"format_version":1,"theme":${createDeeplyNestedJsonArray()}}"""
        stubStream(uri = TEST_OPAQUE_CONTENT_URI, bytes = createRailZip(manifestJson = inputManifest))
        val resolver: IOpenedFileKindResolver = createResolver()
        val recorder: TimberLogRecorder = TimberLogRecorder()
        var actualKind: OpenedFileKind? = OpenedFileKind.THEME

        recorder.recordSuspending { actualKind = resolver.resolveKind(uri = TEST_OPAQUE_CONTENT_URI) }

        assertNull(actualKind)
        recorder.assertLogged("Could not read the opened file's Manifest")
    }

    @Test
    fun `logs neither the URI nor the display name when the provider fails`() = runTest {
        val inputUri: Uri = Uri.parse("content://rail.test/document/$PRIVATE_URI_PATH")
        mockContentResolver.stubStoredDisplayName(uri = inputUri, name = PRIVATE_DISPLAY_NAME)
        every { mockContentResolver.openInputStream(inputUri) } throws IOException("gone")
        val resolver: IOpenedFileKindResolver = createResolver()
        val recorder: TimberLogRecorder = TimberLogRecorder()

        recorder.recordSuspending { resolveOnDefault(resolver = resolver, uri = inputUri) }

        recorder.assertLoggedWithout(inputUri.toString(), PRIVATE_URI_PATH, PRIVATE_DISPLAY_NAME)
    }

    private fun runHangingResolverTest(
        waitEnd: HangingWaitEnd = HangingWaitEnd.TIMEOUT,
        stubProvider: HangingProviderHarness.() -> Unit,
        assertResult: HangingProviderHarness.(OpenedFileKind?, Deferred<OpenedFileKind?>) -> Unit
    ): TestResult = runTest(timeout = 5.seconds) {
        val provider: HangingProviderHarness = HangingProviderHarness(mockContentResolver)
        try {
            provider.stubProvider()
            val resolver: IOpenedFileKindResolver = createResolver(
                inputDispatcher = provider.dispatcher,
                inputTimeoutMillis = SHORT_TIMEOUT_MILLIS
            )
            val read: Deferred<OpenedFileKind?> = async(start = CoroutineStart.UNDISPATCHED) {
                resolver.resolveKind(uri = TEST_OPAQUE_CONTENT_URI)
            }
            runCurrent()
            provider.providerStarted.await()
            val actualKind: OpenedFileKind? = when (waitEnd) {
                HangingWaitEnd.TIMEOUT -> {
                    advanceTimeBy(SHORT_TIMEOUT_MILLIS)
                    read.await()
                }

                HangingWaitEnd.CALLER_CANCELLATION -> {
                    read.cancel()
                    read.join()
                    null
                }
            }
            provider.assertResult(actualKind, read)
        } finally {
            provider.close()
        }
    }

    private fun TestScope.createResolver(
        inputDispatcher: CoroutineDispatcher = StandardTestDispatcher(testScheduler),
        inputTimeoutMillis: Long = DEFAULT_TEST_TIMEOUT_MILLIS
    ): IOpenedFileKindResolverImpl = IOpenedFileKindResolverImpl(
        context = mockContext,
        scope = backgroundScope,
        dispatcher = inputDispatcher,
        timeoutMillis = inputTimeoutMillis
    )

    private suspend fun resolveOnDefault(resolver: IOpenedFileKindResolver, uri: Uri): OpenedFileKind? =
        withContext(Dispatchers.Default) { resolver.resolveKind(uri = uri) }

    private fun stubStream(uri: Uri, bytes: ByteArray) {
        every { mockContentResolver.openInputStream(uri) } returns ByteArrayInputStream(bytes)
    }

    private fun createBackupManifestJson(formatVersion: Int, databaseSchemaVersion: Int, themesCount: Int? = null): String {
        val themesKey: String = if (themesCount == null) "" else ""","themes_count":$themesCount"""
        return """{"format_version":$formatVersion,"rail_version_code":42,"database_schema_version":$databaseSchemaVersion$themesKey}"""
    }

    private fun createRailZip(manifestJson: String): ByteArray = createZip(
        entries = listOf(
            "manifest.json" to manifestJson.toByteArray(Charsets.UTF_8),
            "assets/" to ByteArray(0)
        )
    )
}

private enum class HangingWaitEnd {
    TIMEOUT,
    CALLER_CANCELLATION
}

private class HangingProviderHarness(private val mockProviderResolver: ContentResolver) : AutoCloseable {
    val dispatcher: NamedThreadDispatcher = NamedThreadDispatcher(threadName = TEST_READER_THREAD_NAME)
    val providerStarted: CountDownLatch = CountDownLatch(1)
    val releaseProvider: CountDownLatch = CountDownLatch(1)
    private val signalSlot: CapturingSlot<CancellationSignal> = slot()
    var querySignal: CancellationSignal? = null
        private set

    fun stubHangingQuery(releaseOnSignalCancel: Boolean = false) {
        every {
            mockProviderResolver.query(any(), any(), any(), any(), any(), capture(signalSlot))
        } answers {
            val signal: CancellationSignal = signalSlot.captured
            querySignal = signal
            if (releaseOnSignalCancel) {
                signal.setOnCancelListener { releaseProvider.countDown() }
            }
            providerStarted.countDown()
            releaseProvider.awaitUninterruptibly()
            null
        }
    }

    fun stubHangingOpenInputStream() {
        every { mockProviderResolver.openInputStream(any()) } answers {
            providerStarted.countDown()
            releaseProvider.awaitUninterruptibly()
            null
        }
    }

    fun stubHangingStream() {
        every { mockProviderResolver.openInputStream(any()) } answers {
            object : InputStream() {
                override fun read(): Int {
                    providerStarted.countDown()
                    releaseProvider.awaitUninterruptibly()
                    return -1
                }
            }
        }
    }

    override fun close() {
        releaseProvider.countDown()
        dispatcher.close()
    }
}

private class NamedThreadDispatcher(threadName: String) :
    CoroutineDispatcher(),
    AutoCloseable {
    @Volatile
    var createdThread: Thread? = null
        private set
    private val executor: ExecutorService = Executors.newSingleThreadExecutor { runnable: Runnable ->
        Thread(runnable, threadName).apply { isDaemon = true }.also { thread: Thread -> createdThread = thread }
    }

    override fun dispatch(context: CoroutineContext, block: Runnable) {
        executor.execute(block)
    }

    override fun close() {
        executor.shutdownNow()
    }
}
