package core.data.wallpapers

import android.content.ContentResolver
import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Color
import android.media.ExifInterface
import android.net.Uri
import core.data.testing.BlockedInputStream
import core.data.testing.ControlledDispatcher
import core.data.testing.STALLED_TEST_TIMEOUT
import core.data.testing.TEST_SDK
import core.data.testing.TEST_WALLPAPER_STORED_NAME
import core.data.testing.createDownloadsContext
import core.data.testing.createThemeWallpaperStore
import core.data.testing.createTruncatedJpeg
import core.data.testing.createWallpaperDraftFile
import core.data.testing.createWallpaperImageFile
import core.data.testing.privateWallpaperDirectory
import core.data.testing.privateWallpaperDraftDirectory
import core.data.testing.privateWallpaperFiles
import core.data.testing.useWithReadScope
import core.data.testing.wallpaperCenterColor
import core.data.themes.ThemeWallpaper
import io.mockk.every
import io.mockk.mockk
import java.io.File
import java.io.RandomAccessFile
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Deferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.Job
import kotlinx.coroutines.async
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestResult
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

private const val LARGE_WIDTH: Int = 2700
private const val SMALL_HEIGHT: Int = 100
private const val EXPECTED_SCALED_WIDTH: Int = 2560
private const val EXPECTED_SCALED_HEIGHT: Int = 95
private const val TOO_WIDE: Int = 17_000
private const val INPUT_WIDTH: Int = 20
private const val INPUT_HEIGHT: Int = 20
private const val MEDIUM_WIDTH: Int = 40
private const val MEDIUM_HEIGHT: Int = 30
private const val TINY_WIDTH: Int = 120
private const val TINY_HEIGHT: Int = 80
private val STALLED_URI: Uri = Uri.parse("content://rail.test/stalled-image")
private val SECOND_URI: Uri = Uri.parse("content://rail.test/second-image")
private const val FIXED_NOW_MILLIS: Long = 1_000_000_000_000L

@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
@Config(manifest = Config.NONE, sdk = [TEST_SDK])
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class IThemeWallpaperStoreImplTest {
    private val context: Context = RuntimeEnvironment.getApplication()
    private val store: IThemeWallpaperStore = createThemeWallpaperStore(
        context = context,
        dispatcher = UnconfinedTestDispatcher()
    )

    @Before
    fun clearWallpaperDirectories() {
        privateWallpaperDirectory(context = context).deleteRecursively()
        privateWallpaperDraftDirectory(context = context).deleteRecursively()
    }

    @Test
    fun `imports a picked image under a generated name and scales it to the stored size`() = runTest {
        val inputFile: File = createWallpaperImageFile(
            directory = context.cacheDir,
            fileName = "private photo name.png",
            width = LARGE_WIDTH,
            height = SMALL_HEIGHT
        )
        val actualResult: WallpaperImportResult = store.importPickedImage(uri = Uri.fromFile(inputFile))
        val imported: WallpaperImportResult.Imported = actualResult as WallpaperImportResult.Imported
        assertTrue(imported.fileName.endsWith(".jpg"))
        assertFalse(imported.fileName.contains("private photo"))
        val actualFile: File = File(privateWallpaperDraftDirectory(context = context), imported.fileName)
        assertTrue(actualFile.isFile)
        val actualBitmap: Bitmap = requireNotNull(BitmapFactory.decodeFile(actualFile.absolutePath))
        assertEquals(EXPECTED_SCALED_WIDTH, actualBitmap.width)
        assertEquals(EXPECTED_SCALED_HEIGHT, actualBitmap.height)
        val actualColor: Int = actualBitmap.getPixel(EXPECTED_SCALED_WIDTH / 2, EXPECTED_SCALED_HEIGHT / 2)
        assertTrue(Color.red(actualColor) > 200 && Color.green(actualColor) < 20 && Color.blue(actualColor) < 20)
    }

    @Test
    fun `re-encodes the image without its location metadata`() = runTest {
        val inputFile: File = createWallpaperImageFile(directory = context.cacheDir, width = TINY_WIDTH, height = TINY_HEIGHT)
        val inputExif: ExifInterface = ExifInterface(inputFile.absolutePath)
        inputExif.setAttribute(ExifInterface.TAG_GPS_LATITUDE, "48/1,51/1,30/1")
        inputExif.setAttribute(ExifInterface.TAG_GPS_LATITUDE_REF, "N")
        inputExif.setAttribute(ExifInterface.TAG_GPS_LONGITUDE, "2/1,17/1,40/1")
        inputExif.setAttribute(ExifInterface.TAG_GPS_LONGITUDE_REF, "E")
        inputExif.saveAttributes()
        val actualResult: WallpaperImportResult = store.importPickedImage(uri = Uri.fromFile(inputFile))
        val actualFile: File = File(
            privateWallpaperDraftDirectory(context = context),
            (actualResult as WallpaperImportResult.Imported).fileName
        )
        val actualExif: ExifInterface = ExifInterface(actualFile.absolutePath)
        assertFalse(actualExif.getLatLong(FloatArray(size = 2)))
    }

    @Test
    fun `rejects a file that is not an image and stores nothing`() = runTest {
        val inputFile: File = File(context.cacheDir, "not-an-image.png").apply { writeText("not an image") }
        val actualResult: WallpaperImportResult = store.importPickedImage(uri = Uri.fromFile(inputFile))
        assertEquals(WallpaperImportResult.Rejected(failure = WallpaperImportFailure.NOT_AN_IMAGE), actualResult)
        assertEquals(emptyList<File>(), privateWallpaperDraftDirectory(context = context).listFiles().orEmpty().toList())
    }

    @Test
    fun `rejects an image that cannot be opened`() = runTest {
        val actualResult: WallpaperImportResult = store.importPickedImage(
            uri = Uri.fromFile(File(context.cacheDir, "missing.png"))
        )
        assertEquals(WallpaperImportResult.Rejected(failure = WallpaperImportFailure.READ_FAILED), actualResult)
    }

    @Test
    fun `rejects an image over the source byte limit`() = runTest {
        val inputFile: File = File(context.cacheDir, "huge.png")
        RandomAccessFile(inputFile, "rw").use { file: RandomAccessFile -> file.setLength(WALLPAPER_SOURCE_MAX_BYTES + 1L) }
        val actualResult: WallpaperImportResult = store.importPickedImage(uri = Uri.fromFile(inputFile))
        assertEquals(WallpaperImportResult.Rejected(failure = WallpaperImportFailure.TOO_LARGE), actualResult)
        assertEquals(emptyList<File>(), privateWallpaperDraftDirectory(context = context).listFiles().orEmpty().toList())
    }

    @Test
    fun `rejects an image over the pixel dimension limit`() = runTest {
        val inputFile: File = createWallpaperImageFile(
            directory = context.cacheDir,
            width = TOO_WIDE,
            height = 1
        )
        val actualResult: WallpaperImportResult = store.importPickedImage(uri = Uri.fromFile(inputFile))
        assertEquals(WallpaperImportResult.Rejected(failure = WallpaperImportFailure.TOO_LARGE), actualResult)
    }

    @Test
    fun `a second editor's pick keeps the first editor's draft`() = runTest {
        val inputFirst: File =
            createWallpaperImageFile(directory = context.cacheDir, fileName = "first.png", width = INPUT_WIDTH, height = INPUT_HEIGHT)
        val inputSecond: File =
            createWallpaperImageFile(directory = context.cacheDir, fileName = "second.png", width = INPUT_WIDTH, height = INPUT_HEIGHT)
        val actualFirst: WallpaperImportResult.Imported =
            store.importPickedImage(uri = Uri.fromFile(inputFirst)) as WallpaperImportResult.Imported
        val actualSecond: WallpaperImportResult = store.importPickedImage(uri = Uri.fromFile(inputSecond))
        assertTrue(actualSecond is WallpaperImportResult.Imported)
        val actualFirstFile: File = File(privateWallpaperDraftDirectory(context = context), actualFirst.fileName)
        assertTrue(actualFirstFile.isFile)
    }

    @Test
    fun `an old abandoned draft is removed on the next pick`() = runTest {
        val inputOldDraft: File = createWallpaperDraftFile(
            directory = privateWallpaperDraftDirectory(context = context)
        ).apply {
            setLastModified(FIXED_NOW_MILLIS - THEME_WALLPAPER_DRAFT_MAX_AGE_MILLIS - 1L)
        }
        val inputStore: IThemeWallpaperStore = createThemeWallpaperStore(
            context = context,
            dispatcher = UnconfinedTestDispatcher(),
            currentTimeMillis = { FIXED_NOW_MILLIS }
        )
        val inputFile: File = createWallpaperImageFile(directory = context.cacheDir, width = INPUT_WIDTH, height = INPUT_HEIGHT)
        inputStore.importPickedImage(uri = Uri.fromFile(inputFile))
        assertFalse(inputOldDraft.exists())
    }

    @Test
    fun `a draft picked in this process outlives the draft lifetime until it is deleted`() = runTest {
        var inputNowMillis: Long = System.currentTimeMillis()
        val inputStore: IThemeWallpaperStore = createThemeWallpaperStore(
            context = context,
            dispatcher = UnconfinedTestDispatcher(),
            currentTimeMillis = { inputNowMillis }
        )
        val inputUri: Uri = Uri.fromFile(createWallpaperSource(fileName = "long-kept.jpg"))
        val inputDraft: WallpaperImportResult.Imported = inputStore.importPickedImage(uri = inputUri) as WallpaperImportResult.Imported

        inputNowMillis += 2 * THEME_WALLPAPER_DRAFT_MAX_AGE_MILLIS
        inputStore.importPickedImage(uri = inputUri)

        assertTrue(inputDraft.fileName in draftFileNames())
        inputStore.deleteDraft(fileName = inputDraft.fileName)
        assertFalse(inputDraft.fileName in draftFileNames())
    }

    @Test
    fun `an old draft from an earlier process outlives a pick once an editor restored it`() = runTest {
        val inputOldDraft: File = createWallpaperDraftFile(directory = privateWallpaperDraftDirectory(context = context))
        inputOldDraft.setLastModified(System.currentTimeMillis() - 2 * THEME_WALLPAPER_DRAFT_MAX_AGE_MILLIS)
        store.retainDraft(fileName = inputOldDraft.name)

        store.importPickedImage(uri = Uri.fromFile(createWallpaperSource(fileName = "after-restore.jpg")))

        assertTrue(inputOldDraft.isFile)
    }

    @Test
    fun `cleans up a draft file when cancelled as the import returns`() = runTest {
        val inputFile: File = createWallpaperImageFile(directory = context.cacheDir, width = INPUT_WIDTH, height = INPUT_HEIGHT)
        val mockDispatcher: ControlledDispatcher = ControlledDispatcher(delegate = StandardTestDispatcher(testScheduler))
        val inputStore: IThemeWallpaperStore = createThemeWallpaperStore(context = context, dispatcher = mockDispatcher)
        val actualJob: Job = launch { inputStore.importPickedImage(uri = Uri.fromFile(inputFile)) }
        mockDispatcher.isReadyToCancel = { draftFileNames().any { name: String -> name.endsWith(".jpg") } }
        mockDispatcher.cancelJobAfterDispatch = actualJob

        advanceUntilIdle()
        actualJob.join()

        assertTrue(actualJob.isCancelled)
        assertEquals(emptyList<File>(), privateWallpaperDraftDirectory(context = context).listFiles().orEmpty().toList())
    }

    @Test
    fun `persists a normalized image into the stored directory and prunes only unreferenced files`() = runTest {
        val inputSource: File = createWallpaperImageFile(directory = context.cacheDir, width = MEDIUM_WIDTH, height = MEDIUM_HEIGHT)
        val actualStored: ThemeWallpaper.Stored? = store.persistFile(source = inputSource)
        assertNotNull(actualStored)
        assertTrue(actualStored!!.fileName.endsWith(".jpg"))
        val actualStoredFile: File = requireNotNull(store.file(wallpaper = actualStored))
        assertEquals(privateWallpaperDirectory(context = context), actualStoredFile.parentFile)
        val actualColor: Int = wallpaperCenterColor(file = actualStoredFile)
        assertTrue(Color.red(actualColor) > 200 && Color.green(actualColor) < 20 && Color.blue(actualColor) < 20)
        val staleFile: File = File(privateWallpaperDirectory(context = context), "unused.jpg").apply { writeBytes(byteArrayOf(1)) }
        store.pruneStored(keepFileNames = setOf(actualStored.fileName))
        assertTrue(actualStoredFile.isFile)
        assertFalse(staleFile.exists())
    }

    @Test
    fun `refuses to persist a corrupt image`() = runTest {
        val inputCorrupt: File = File(context.cacheDir, "corrupt.jpg").apply { writeText("not an image") }
        val actualStored: ThemeWallpaper.Stored? = store.persistFile(source = inputCorrupt)
        assertNull(actualStored)
        assertEquals(emptyList<File>(), privateWallpaperFiles(context = context))
    }

    @Test
    fun `imports a picked PNG image as a JPEG draft`() = runTest {
        val inputFile: File = createWallpaperImageFile(
            directory = context.cacheDir,
            fileName = "picked.png",
            width = INPUT_WIDTH,
            height = INPUT_HEIGHT,
            format = Bitmap.CompressFormat.PNG
        )

        val actualResult: WallpaperImportResult = store.importPickedImage(uri = Uri.fromFile(inputFile))

        val actualImported: WallpaperImportResult.Imported = actualResult as WallpaperImportResult.Imported
        assertTrue(actualImported.fileName.endsWith(".jpg"))
        val actualFile: File = File(privateWallpaperDraftDirectory(context = context), actualImported.fileName)
        val actualBounds: BitmapFactory.Options = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeFile(actualFile.absolutePath, actualBounds)
        assertEquals("image/jpeg", actualBounds.outMimeType)
    }

    @Test
    fun `refuses a truncated JPEG when importing and storing`() = runTest {
        val inputTruncated: File = createTruncatedJpeg(directory = context.cacheDir)

        val actualImport: WallpaperImportResult = store.importPickedImage(uri = Uri.fromFile(inputTruncated))
        val actualPersist: ThemeWallpaper.Stored? = store.persistFile(source = inputTruncated)

        assertEquals(WallpaperImportResult.Rejected(failure = WallpaperImportFailure.NOT_AN_IMAGE), actualImport)
        assertNull(actualPersist)
        assertEquals(emptyList<File>(), privateWallpaperDraftDirectory(context = context).listFiles().orEmpty().toList())
        assertEquals(emptyList<File>(), privateWallpaperFiles(context = context))
    }

    @Test
    fun `usableFile returns only a complete stored JPEG`() = runTest {
        val inputStoredFile: File = File(privateWallpaperDirectory(context = context).apply { mkdirs() }, TEST_WALLPAPER_STORED_NAME)
        val inputValid: File = createWallpaperImageFile(directory = context.cacheDir, width = INPUT_WIDTH, height = INPUT_HEIGHT)
        inputValid.copyTo(target = inputStoredFile, overwrite = true)
        val inputTruncated: File = createTruncatedJpeg(directory = context.cacheDir)
        val inputWallpaper: ThemeWallpaper.Stored = ThemeWallpaper.Stored(fileName = TEST_WALLPAPER_STORED_NAME)

        val actualValid: File? = store.usableFile(wallpaper = inputWallpaper)
        inputTruncated.copyTo(target = inputStoredFile, overwrite = true)
        val actualTruncated: File? = store.usableFile(wallpaper = inputWallpaper)

        assertEquals(inputStoredFile, actualValid)
        assertNull(actualTruncated)
    }

    @Test
    fun `a committed restore lock retires the store and removes drafts without deleting stored files`() = runTest {
        val inputFixture: StoredWallpaperFixture = arrangeStoredWallpaperAndDraft()
        val inputSource: File = createWallpaperSource(fileName = "retired-source.jpg")

        retireStore()

        assertNull(store.file(wallpaper = inputFixture.stored))
        assertNull(store.usableFile(wallpaper = inputFixture.stored))
        assertNull(store.persistFile(source = inputSource))
        store.deleteStored(wallpaper = inputFixture.stored)
        store.pruneStored(keepFileNames = emptySet())
        assertTrue(File(privateWallpaperDirectory(context = context), TEST_WALLPAPER_STORED_NAME).isFile)
        assertFalse(inputFixture.draftFile.exists())
    }

    @Test
    fun `a rolled back restore lock keeps the store usable and keeps drafts`() = runTest {
        val inputFixture: StoredWallpaperFixture = arrangeStoredWallpaperAndDraft()
        val inputStoredFile: File = File(privateWallpaperDirectory(context = context), TEST_WALLPAPER_STORED_NAME)

        store.acquireRestoreLock()
        store.releaseRestoreLock(committed = false)

        assertEquals(inputStoredFile, store.usableFile(wallpaper = inputFixture.stored))
        store.deleteStored(wallpaper = inputFixture.stored)
        assertFalse(inputStoredFile.exists())
        assertTrue(inputFixture.draftFile.exists())
    }

    @Test
    fun `a retired store rejects a picked wallpaper without writing a draft`() = runTest {
        val inputSource: File = createWallpaperSource(fileName = "retired-pick.jpg")

        retireStore()

        val actualResult: WallpaperImportResult = store.importPickedImage(uri = Uri.fromFile(inputSource))

        assertEquals(WallpaperImportResult.Rejected(failure = WallpaperImportFailure.READ_FAILED), actualResult)
        assertEquals(emptyList<File>(), privateWallpaperDraftDirectory(context = context).listFiles().orEmpty().toList())
    }

    @Test
    fun `persistFile waits while the restore lock is held and finishes after release`() = runTest {
        val inputStore: IThemeWallpaperStore = createThemeWallpaperStore(
            context = context,
            dispatcher = StandardTestDispatcher(testScheduler)
        )
        val inputSource: File = createWallpaperSource(fileName = "locked-source.jpg")
        val inputLockJob: Job = launch { inputStore.acquireRestoreLock() }
        advanceUntilIdle()
        assertTrue(inputLockJob.isCompleted)
        var actualStored: ThemeWallpaper.Stored? = null
        val inputPersistJob: Job = launch { actualStored = inputStore.persistFile(source = inputSource) }

        advanceUntilIdle()

        assertTrue(inputPersistJob.isActive)
        assertNull(actualStored)
        assertEquals(emptyList<File>(), privateWallpaperFiles(context = context))
        inputStore.releaseRestoreLock(committed = false)
        advanceUntilIdle()
        inputPersistJob.join()
        assertNotNull(actualStored)
        assertTrue(inputPersistJob.isCompleted)
    }

    @Test
    fun `a cancelled pick from a stalled provider blocks no later pick or Restore and leaves no file`() = stalledPickTest {
        pick.cancelAndJoin()

        val actualSecond: WallpaperImportResult = store.importPickedImage(uri = inputSecondUri)
        store.acquireRestoreLock()
        store.releaseRestoreLock(committed = false)
        releaseStalledRead()

        assertEquals(listOf((actualSecond as WallpaperImportResult.Imported).fileName), draftFileNames())
    }

    @Test
    fun `a stalled pick keeps its file when a later pick cleans up and still imports`() = stalledPickTest {
        val actualSecond: WallpaperImportResult = store.importPickedImage(uri = inputSecondUri)
        releaseStalledRead()
        val actualFirst: WallpaperImportResult = pick.await()

        val expectedDraftNames: Set<String> = setOf(actualFirst, actualSecond)
            .map { result: WallpaperImportResult -> (result as WallpaperImportResult.Imported).fileName }
            .toSet()
        assertEquals(2, expectedDraftNames.size)
        assertEquals(expectedDraftNames, draftFileNames().toSet())
    }

    @Test
    fun `a Restore that commits during the copy makes the pick reject and leaves no draft`() = stalledPickTest {
        store.acquireRestoreLock()
        store.releaseRestoreLock(committed = true)
        releaseStalledRead()

        assertEquals(WallpaperImportResult.Rejected(failure = WallpaperImportFailure.READ_FAILED), pick.await())
        assertEquals(emptyList<String>(), draftFileNames())
    }

    @Test
    fun `a temporary file a killed process left is removed on the next pick`() = runTest {
        val inputStaleFile: File = File(privateWallpaperDraftDirectory(context = context).apply { mkdirs() }, "source-stale.tmp")
        inputStaleFile.writeText("stale")

        store.importPickedImage(uri = Uri.fromFile(createWallpaperSource(fileName = "after-kill.jpg")))

        assertFalse(inputStaleFile.exists())
    }

    @Test
    fun `reports a source that cannot be stored as a save failure`() = runTest {
        privateWallpaperDraftDirectory(context = context).writeText("blocks the draft directory")

        val actualResult: WallpaperImportResult =
            store.importPickedImage(uri = Uri.fromFile(createWallpaperSource(fileName = "unsaved.jpg")))

        assertEquals(WallpaperImportResult.Rejected(failure = WallpaperImportFailure.SAVE_FAILED), actualResult)
    }

    @Test
    fun `rejects wallpaper names with path separators or control characters`() {
        assertTrue(isSafeThemeWallpaperFileName(name = "wallpaper.jpg"))
        assertFalse(isSafeThemeWallpaperFileName(name = "wall\u0000paper.jpg"))
        assertFalse(isSafeThemeWallpaperFileName(name = "../escape.jpg"))
    }

    @Test
    fun `deletes stored and draft files by their reference and rejects unsafe names`() = runTest {
        assertNull(store.file(wallpaper = ThemeWallpaper.Draft(fileName = "../escape.jpg")))
        val inputSource: File = createWallpaperImageFile(directory = context.cacheDir, width = INPUT_WIDTH, height = INPUT_HEIGHT)
        val actualStored: ThemeWallpaper.Stored = requireNotNull(store.persistFile(source = inputSource))
        val actualDraftFile: File = createWallpaperDraftFile(directory = privateWallpaperDraftDirectory(context = context))
        store.deleteStored(wallpaper = actualStored)
        store.deleteDraft(fileName = actualDraftFile.name)
        assertNull(store.file(wallpaper = actualStored))
        assertFalse(actualDraftFile.exists())
    }

    /** Runs [testBody] while a pick is blocked in a provider that ignores interruption. */
    private fun stalledPickTest(testBody: suspend StalledPick.() -> Unit): TestResult = runTest(timeout = STALLED_TEST_TIMEOUT) {
        val inputBytes: ByteArray = createWallpaperSource(fileName = "stalled.jpg").readBytes()
        val inputStream: BlockedInputStream = BlockedInputStream(bytes = inputBytes)
        val mockContentResolver: ContentResolver = mockk()
        every { mockContentResolver.openInputStream(STALLED_URI) } returns inputStream
        every { mockContentResolver.openInputStream(SECOND_URI) } answers { inputBytes.inputStream() }
        inputStream.useWithReadScope { readScope: CoroutineScope ->
            val inputStore: IThemeWallpaperStore = createThemeWallpaperStore(
                context = createDownloadsContext(contentResolver = mockContentResolver),
                dispatcher = Dispatchers.IO,
                scope = readScope
            )
            val pick: Deferred<WallpaperImportResult> = backgroundScope.async(Dispatchers.IO) {
                inputStore.importPickedImage(uri = STALLED_URI)
            }
            inputStream.awaitBlockedRead()
            StalledPick(
                store = inputStore,
                pick = pick,
                inputSecondUri = SECOND_URI,
                readScope = readScope,
                stream = inputStream
            ).testBody()
        }
    }

    private fun draftFileNames(): List<String> =
        privateWallpaperDraftDirectory(context = context).listFiles().orEmpty().map { file: File -> file.name }

    private fun arrangeStoredWallpaperAndDraft(): StoredWallpaperFixture {
        createWallpaperImageFile(
            directory = privateWallpaperDirectory(context = context).apply { mkdirs() },
            fileName = TEST_WALLPAPER_STORED_NAME,
            width = INPUT_WIDTH,
            height = INPUT_HEIGHT
        )
        val inputDraftFile: File = createWallpaperDraftFile(directory = privateWallpaperDraftDirectory(context = context))
        return StoredWallpaperFixture(
            stored = ThemeWallpaper.Stored(fileName = TEST_WALLPAPER_STORED_NAME),
            draftFile = inputDraftFile
        )
    }

    private fun createWallpaperSource(fileName: String): File = createWallpaperImageFile(
        directory = context.cacheDir,
        fileName = fileName,
        width = INPUT_WIDTH,
        height = INPUT_HEIGHT
    )

    private suspend fun retireStore() {
        store.acquireRestoreLock()
        store.releaseRestoreLock(committed = true)
    }
}

private class StalledPick(
    val store: IThemeWallpaperStore,
    val pick: Deferred<WallpaperImportResult>,
    val inputSecondUri: Uri,
    private val readScope: CoroutineScope,
    private val stream: BlockedInputStream
) {
    suspend fun releaseStalledRead() = stream.releaseAndJoinReads(readScope = readScope)
}

private data class StoredWallpaperFixture(val stored: ThemeWallpaper.Stored, val draftFile: File)
