package core.data.themes

import android.content.ContentResolver
import android.content.Context
import android.graphics.Bitmap
import android.graphics.Color
import android.net.Uri
import core.data.appearance.FontId
import core.data.appearance.ThemeMode
import core.data.files.IDownloadsFileWriterImpl
import core.data.files.ZipFormat
import core.data.fonts.FontWriteResult
import core.data.fonts.IImportedFontStore
import core.data.fonts.IImportedFontStoreImpl
import core.data.fonts.ImportedFont
import core.data.icons.IIconRepository
import core.data.icons.model.Icon
import core.data.icons.model.IconPack
import core.data.testing.BlockedInputStream
import core.data.testing.ControlledDispatcher
import core.data.testing.InMemoryDatabaseTest
import core.data.testing.STALLED_TEST_TIMEOUT
import core.data.testing.TEST_DOWNLOADS_URI
import core.data.testing.TEST_FONT_BYTES
import core.data.testing.TEST_FONT_MAX_BYTES
import core.data.testing.TEST_ICON_PACK_PACKAGE
import core.data.testing.TEST_IMPORTED_FONT_ID
import core.data.testing.TEST_IMPORTED_FONT_NAME
import core.data.testing.TEST_SDK
import core.data.testing.TEST_SECOND_IMPORTED_FONT_ID
import core.data.testing.TEST_SECOND_IMPORTED_FONT_NAME
import core.data.testing.TEST_THEME_FILE_ASSETS_ENTRY
import core.data.testing.TEST_THEME_FILE_CREATED_AT
import core.data.testing.TEST_THEME_FILE_FONTS_ENTRY
import core.data.testing.TEST_THEME_FILE_MANIFEST_ENTRY
import core.data.testing.TEST_THEME_FILE_NAME
import core.data.testing.TEST_THEME_NAME
import core.data.testing.TEST_THEME_URI
import core.data.testing.TimberLogRecorder
import core.data.testing.createClockReading
import core.data.testing.createClockSourceMock
import core.data.testing.createDeeplyNestedJsonArray
import core.data.testing.createDownloadsContext
import core.data.testing.createIconRepositoryMock
import core.data.testing.createImportedFontStoreMock
import core.data.testing.createThemeRepository
import core.data.testing.createThemeWallpaperStore
import core.data.testing.createThemeWallpaperStoreMock
import core.data.testing.createTruncatedJpeg
import core.data.testing.createWallpaperImageFile
import core.data.testing.createZip
import core.data.testing.prepareThemeFile
import core.data.testing.privateFontDirectory
import core.data.testing.privateFontFiles
import core.data.testing.privateWallpaperDirectory
import core.data.testing.privateWallpaperFiles
import core.data.testing.stubDownloadsEntry
import core.data.testing.stubStoredDisplayName
import core.data.testing.themeFileFontEntryName
import core.data.testing.useWithReadScope
import core.data.testing.wallpaperCenterColor
import core.data.testing.withDeclaredEntrySize
import core.data.testing.withRenamedEntry
import core.data.testing.writeThemeFile
import core.data.wallpapers.IThemeWallpaperStore
import io.mockk.coEvery
import io.mockk.every
import io.mockk.mockk
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.IOException
import java.io.InputStream
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Deferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async
import kotlinx.coroutines.cancel
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout
import org.json.JSONArray
import org.json.JSONObject
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

private const val SECOND_THEME_NAME: String = "Second"
private val STALLED_URI: Uri = Uri.parse("content://rail.test/stalled.rlt")
private const val DECLARED_SMALL_SIZE: Int = 4
private const val SMALL_FILE_SIZE_LIMIT: Long = 100L
private const val SMALL_TOTAL_SIZE_LIMIT: Long = 100L
private const val SMALL_MANIFEST_SIZE_LIMIT: Long = 10L
private const val SMALL_ENTRY_COUNT_LIMIT: Int = 2
private const val HIGHLY_COMPRESSED_SIZE: Int = 64 * 1024
private const val MAX_THEME_NAME_LENGTH: Int = 40
private const val LONG_NAME_REPEAT: Int = 60
private const val MAX_IDENTIFIER_LENGTH: Int = 255
private const val MAX_LISTED_FONT_COUNT: Int = 64
private const val PACKAGE_NAME_PREFIX: String = "com."

@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
@Config(manifest = Config.NONE, sdk = [TEST_SDK])
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class IThemeImportRepositoryImplTest : InMemoryDatabaseTest() {
    private val mockContentResolver: ContentResolver = mockk(relaxed = true)
    private val TEST_WALLPAPER_BYTES: ByteArray get() = createWallpaperImageFile(
        directory = context.cacheDir,
        width = 32,
        height = 16
    ).readBytes()
    private val context: Context = createDownloadsContext(contentResolver = mockContentResolver)
    private lateinit var fontStore: IImportedFontStore
    private lateinit var themeRepository: IThemeRepository
    private lateinit var mockIconRepository: IIconRepository
    private val wallpaperStore: IThemeWallpaperStore = createThemeWallpaperStore(context = context, dispatcher = databaseDispatcher)

    @Before
    fun clearThemeImportFiles() {
        privateFontDirectory(context = context).deleteRecursively()
        privateWallpaperDirectory(context = context).deleteRecursively()
        context.cacheDir.listFiles().orEmpty()
            .filter { file -> file.name.startsWith(THEME_READ_FILE_PREFIX) || file.name.startsWith(THEME_IMPORT_STAGING_PREFIX) }
            .forEach { file -> file.deleteRecursively() }
    }

    @Test
    fun `exports a theme then imports an equal theme and equal font bytes`() = databaseTest {
        val repository: IThemeImportRepositoryImpl = createSetup()
        val inputFontFile: File = writeStoredFont(fileName = TEST_IMPORTED_FONT_ID.value, bytes = TEST_FONT_BYTES)
        val inputSnapshot: ThemeSnapshot = ThemeSnapshot(fontId = TEST_IMPORTED_FONT_ID)
        val inputBytes: ByteArray = writeThemeFile(
            plan = prepareThemeFile(snapshot = inputSnapshot, fontFiles = mapOf(TEST_IMPORTED_FONT_ID to inputFontFile))
        )
        stubThemeFile(bytes = inputBytes)

        val actualPreview: ThemeImportPreviewResult = repository.previewTheme(uri = TEST_THEME_URI)
        assertTrue(actualPreview is ThemeImportPreviewResult.Ready)
        val preview: ThemeImportPreview = (actualPreview as ThemeImportPreviewResult.Ready).preview
        assertEquals(TEST_THEME_NAME, preview.name)
        assertEquals(inputSnapshot, preview.snapshot)
        assertEquals(emptyList<String>(), preview.missingFontNames)
        assertNull(preview.missingIconPackPackage)
        assertEquals(mapOf(TEST_IMPORTED_FONT_ID to inputFontFile), preview.previewFontFiles)

        val actualCommit: ThemeImportCommitResult = repository.importPreviewedTheme(apply = false)
        assertEquals(
            ThemeImportCommitResult.Imported(themeName = TEST_THEME_NAME, previousLook = null, wallpaper = null),
            actualCommit
        )
        val actualRows: List<ThemeRecord> = database.getThemeDao().getAll()
        assertEquals(1, actualRows.size)
        assertEquals(TEST_THEME_NAME, actualRows.single().name)
        assertEquals(inputSnapshot, parseThemeSnapshot(json = actualRows.single().snapshot))
        assertArrayEquals(TEST_FONT_BYTES, inputFontFile.readBytes())
        assertEquals(listOf(inputFontFile), privateFontFiles(context = context))
        fontStore.refresh()
        assertEquals(listOf(ImportedFont(fontId = TEST_IMPORTED_FONT_ID, name = TEST_IMPORTED_FONT_NAME)), fontStore.importedFonts.value)
    }

    @Test
    fun `imports a font under a generated Font id and remaps the snapshot to it`() = databaseTest {
        val repository: IThemeImportRepositoryImpl = createSetup()
        val inputFontId: FontId = TEST_IMPORTED_FONT_ID
        stubThemeFile(
            bytes = createThemeFile(
                name = TEST_THEME_NAME,
                snapshot = ThemeSnapshot(fontId = inputFontId),
                fonts = listOf(inputFontId to TEST_FONT_BYTES)
            )
        )

        val actualPreview: ThemeImportPreview = repository.previewReady()
        val localFontId: FontId = actualPreview.snapshot.fontId
        assertNotEquals(inputFontId, localFontId)
        assertTrue(localFontId.value.matches(Regex("[0-9a-f]{8}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{12}_Test Font\\.ttf")))
        assertEquals(emptyList<File>(), privateFontFiles(context = context))
        val previewFile: File = requireNotNull(actualPreview.previewFontFiles[localFontId])
        assertArrayEquals(TEST_FONT_BYTES, previewFile.readBytes())
        assertTrue(previewFile.canonicalPath.startsWith(context.cacheDir.canonicalPath))

        val actualCommit: ThemeImportCommitResult = repository.importPreviewedTheme(apply = false)
        assertEquals(ThemeImportCommitResult.Imported(themeName = TEST_THEME_NAME, previousLook = null, wallpaper = null), actualCommit)
        val storedFile: File = requireNotNull(privateFontFiles(context = context).singleOrNull())
        assertEquals(localFontId.value, storedFile.name)
        assertArrayEquals(TEST_FONT_BYTES, storedFile.readBytes())
        val actualTheme: ThemeRecord = database.getThemeDao().getAll().single()
        assertEquals(ThemeSnapshot(fontId = localFontId), parseThemeSnapshot(json = actualTheme.snapshot))
        assertNoThemeImportTemporaryFiles()
    }

    @Test
    fun `imports a Theme file with a wallpaper then reads its stored wallpaper`() = databaseTest {
        val repository: IThemeImportRepositoryImpl = createSetup()
        val inputWallpaper: File = createWallpaperImageFile(
            directory = context.cacheDir,
            fileName = "private location photo.png",
            width = 64,
            height = 48
        )
        val inputPlan: ThemeFilePlan = prepareThemeFile(
            snapshot = ThemeSnapshot(themeMode = ThemeMode.DARK),
            wallpaper = ThemeFileWallpaperInput(file = inputWallpaper)
        )
        stubThemeFile(bytes = writeThemeFile(plan = inputPlan))
        val actualPreview: ThemeImportPreview = repository.previewReady()
        val actualPreviewWallpaper: File = requireNotNull(actualPreview.previewWallpaperFile)
        assertTrue(actualPreviewWallpaper.canonicalPath.startsWith(context.cacheDir.canonicalPath))
        assertFalse(actualPreview.hasOmittedWallpaper)
        val actualCommit: ThemeImportCommitResult = repository.importPreviewedTheme(apply = false)
        assertEquals(ThemeImportCommitResult.Imported(themeName = TEST_THEME_NAME, previousLook = null, wallpaper = null), actualCommit)
        val actualRow: ThemeRecord = database.getThemeDao().getAll().single()
        val actualStoredName: String = requireNotNull(actualRow.wallpaperFileName)
        val actualStoredFile: File = File(privateWallpaperDirectory(context = context), actualStoredName)
        assertTrue(actualStoredFile.isFile)
        assertFalse(actualStoredFile.name.contains("private"))
        val actualColor: Int = wallpaperCenterColor(file = actualStoredFile)
        assertTrue(Color.red(actualColor) > 200 && Color.green(actualColor) < 20 && Color.blue(actualColor) < 20)
        assertEquals(listOf(actualStoredFile), privateWallpaperFiles(context = context))
        assertNoThemeImportTemporaryFiles()
    }

    @Test
    fun `imports an older Theme file without a wallpaper`() = databaseTest {
        val repository: IThemeImportRepositoryImpl = createSetup()
        stubThemeFile(bytes = createThemeFile())
        val actualPreview: ThemeImportPreview = repository.previewReady()
        assertNull(actualPreview.previewWallpaperFile)
        assertFalse(actualPreview.hasOmittedWallpaper)
        assertEquals(
            ThemeImportCommitResult.Imported(themeName = TEST_THEME_NAME, previousLook = null, wallpaper = null),
            repository.importPreviewedTheme(apply = false)
        )
        assertNull(database.getThemeDao().getAll().single().wallpaperFileName)
        assertEquals(emptyList<File>(), privateWallpaperFiles(context = context))
    }

    @Test
    fun `imports a Theme file whose wallpaper was omitted and reports it`() = databaseTest {
        val repository: IThemeImportRepositoryImpl = createSetup()
        stubThemeFile(
            bytes = createThemeFile(
                manifestMutator = { manifest: JSONObject -> manifest.put(ThemeFileFormat.KEY_OMITTED_WALLPAPER, true) }
            )
        )
        val actualPreview: ThemeImportPreview = repository.previewReady()
        assertNull(actualPreview.previewWallpaperFile)
        assertTrue(actualPreview.hasOmittedWallpaper)
        repository.importPreviewedTheme(apply = false)
        assertNull(database.getThemeDao().getAll().single().wallpaperFileName)
    }

    @Test
    fun `rejects a Theme file whose wallpaper is missing, not a JPEG, damaged or too large`() = databaseTest {
        val repository: IThemeImportRepositoryImpl = createSetup()
        assertRejected(
            repository = repository,
            bytes = createWallpaperThemeFile(wallpaperBytes = "not an image".toByteArray()),
            expected = ThemeImportRejection.UNLOADABLE_WALLPAPER
        )
        assertRejected(
            repository = repository,
            bytes = createWallpaperThemeFile(includeWallpaperEntry = false),
            expected = ThemeImportRejection.UNLOADABLE_WALLPAPER
        )
        val inputPng: File = createWallpaperImageFile(
            directory = context.cacheDir,
            fileName = "wallpaper.png",
            width = 64,
            height = 48,
            format = Bitmap.CompressFormat.PNG
        )
        assertRejected(
            repository = repository,
            bytes = createWallpaperThemeFile(wallpaperBytes = inputPng.readBytes()),
            expected = ThemeImportRejection.UNLOADABLE_WALLPAPER
        )
        val inputTruncated: File = createTruncatedJpeg(directory = context.cacheDir)
        assertRejected(
            repository = repository,
            bytes = createWallpaperThemeFile(wallpaperBytes = inputTruncated.readBytes()),
            expected = ThemeImportRejection.UNLOADABLE_WALLPAPER
        )
        val inputTooWide: File = createWallpaperImageFile(
            directory = context.cacheDir,
            fileName = "wide.png",
            width = 17_000,
            height = 1
        )
        assertRejected(
            repository = repository,
            bytes = createWallpaperThemeFile(wallpaperBytes = inputTooWide.readBytes()),
            expected = ThemeImportRejection.UNLOADABLE_WALLPAPER
        )
        assertEquals(emptyList<File>(), privateWallpaperFiles(context = context))
    }

    @Test
    fun `rejects a malformed wallpaper Manifest reference`() = databaseTest {
        val repository: IThemeImportRepositoryImpl = createSetup()
        val inputMutations: List<(JSONObject) -> Unit> = listOf(
            { manifest: JSONObject -> manifest.put(ThemeFileFormat.KEY_WALLPAPER, "assets/wallpaper.jpg") },
            { manifest: JSONObject -> manifest.put(ThemeFileFormat.KEY_WALLPAPER, JSONObject()) },
            { manifest: JSONObject -> manifest.put(ThemeFileFormat.KEY_WALLPAPER, JSONObject().put("entry", "assets/other.jpg")) },
            { manifest: JSONObject -> manifest.put(ThemeFileFormat.KEY_OMITTED_WALLPAPER, "yes") },
            { manifest: JSONObject ->
                manifest.put(ThemeFileFormat.KEY_WALLPAPER, JSONObject().put("entry", ThemeFileFormat.WALLPAPER_ENTRY))
                manifest.put(ThemeFileFormat.KEY_OMITTED_WALLPAPER, true)
            }
        )
        inputMutations.forEach { mutate: (JSONObject) -> Unit ->
            assertRejected(
                repository = repository,
                bytes = createThemeFile(manifestMutator = mutate),
                expected = ThemeImportRejection.MALFORMED_MANIFEST
            )
        }
    }

    @Test
    fun `exports a Theme through IThemeExportRepositoryImpl then imports its output`() = databaseTest {
        val importRepository: IThemeImportRepositoryImpl = createSetup()
        val inputFontFile: File = writeStoredFont(fileName = TEST_IMPORTED_FONT_ID.value, bytes = TEST_FONT_BYTES)
        val inputWallpaper: File = createWallpaperImageFile(directory = context.cacheDir, width = 64, height = 48)
        val inputSnapshot: ThemeSnapshot = ThemeSnapshot(themeMode = ThemeMode.DARK, fontId = TEST_IMPORTED_FONT_ID)
        themeRepository.saveTheme(name = TEST_THEME_NAME, snapshot = inputSnapshot, wallpaperSource = inputWallpaper)
        val inputTheme: Theme = themeRepository.themes.first().single()
        val exportOutput: ByteArrayOutputStream = ByteArrayOutputStream()
        mockContentResolver.stubDownloadsEntry(uri = TEST_DOWNLOADS_URI, output = exportOutput)
        mockContentResolver.stubStoredDisplayName(uri = TEST_DOWNLOADS_URI, name = TEST_THEME_FILE_NAME)
        val exportRepository: IThemeExportRepositoryImpl = IThemeExportRepositoryImpl(
            clockSource = createClockSourceMock(reading = createClockReading(instant = TEST_THEME_FILE_CREATED_AT)),
            importedFontStore = fontStore,
            themeFileWriter = IThemeFileWriterImpl(),
            wallpaperStore = wallpaperStore,
            downloadsFileWriter = IDownloadsFileWriterImpl(context = context),
            scope = this,
            dispatcher = databaseDispatcher
        )

        exportRepository.saveThemeToFile(theme = inputTheme)
        finishPendingWork()

        assertEquals(
            ThemeExportState.Written(displayName = TEST_THEME_FILE_NAME, leftOutFontNames = emptyList(), isWallpaperLeftOut = false),
            exportRepository.state.value
        )
        themeRepository.deleteTheme(theme = inputTheme)
        stubThemeFile(bytes = exportOutput.toByteArray())
        val actualPreviewResult: ThemeImportPreviewResult = importRepository.previewTheme(uri = TEST_THEME_URI)
        assertTrue(actualPreviewResult is ThemeImportPreviewResult.Ready)
        val actualPreview: ThemeImportPreview = (actualPreviewResult as ThemeImportPreviewResult.Ready).preview
        assertEquals(TEST_THEME_NAME, actualPreview.name)
        assertEquals(inputSnapshot, actualPreview.snapshot)
        assertArrayEquals(TEST_FONT_BYTES, requireNotNull(actualPreview.previewFontFiles[TEST_IMPORTED_FONT_ID]).readBytes())
        val actualPreviewWallpaper: File = requireNotNull(actualPreview.previewWallpaperFile)
        val actualPreviewColor: Int = wallpaperCenterColor(file = actualPreviewWallpaper)

        val actualCommit: ThemeImportCommitResult = importRepository.importPreviewedTheme(apply = false)

        assertTrue(Color.red(actualPreviewColor) > 200 && Color.green(actualPreviewColor) < 20 && Color.blue(actualPreviewColor) < 20)
        assertEquals(
            ThemeImportCommitResult.Imported(themeName = TEST_THEME_NAME, previousLook = null, wallpaper = null),
            actualCommit
        )
        val actualRow: ThemeRecord = database.getThemeDao().getAll().single()
        assertEquals(TEST_THEME_NAME, actualRow.name)
        assertEquals(inputSnapshot, parseThemeSnapshot(json = actualRow.snapshot))
        val actualStoredFile: File = File(privateWallpaperDirectory(context = context), requireNotNull(actualRow.wallpaperFileName))
        assertTrue(actualStoredFile.isFile)
        val actualStoredColor: Int = wallpaperCenterColor(file = actualStoredFile)
        assertTrue(Color.red(actualStoredColor) > 200 && Color.green(actualStoredColor) < 20 && Color.blue(actualStoredColor) < 20)
        assertEquals(listOf(inputFontFile), privateFontFiles(context = context))
        assertNoThemeImportTemporaryFiles()
    }

    @Test
    fun `rolls back no stored wallpaper when the Theme save fails`() = databaseTest {
        val mockWallpaperStore: IThemeWallpaperStore = createThemeWallpaperStoreMock(persistFile = { null })
        val mockIconRepository: IIconRepository = createIconRepositoryMock(inputIcon = TEST_ICON)
        val mockFontStore: IImportedFontStore = createImportedFontStoreMock()
        val realThemeRepository: IThemeRepository = createThemeRepository(database, mockIconRepository, mockFontStore, mockWallpaperStore)
        val repository: IThemeImportRepositoryImpl = createSetup(
            fontStore = mockFontStore,
            themeRepository = realThemeRepository
        )
        stubThemeFile(bytes = createWallpaperThemeFile())
        repository.previewReady()
        val actualCommit: ThemeImportCommitResult = repository.importPreviewedTheme(apply = false)
        assertEquals(ThemeImportCommitResult.Failed, actualCommit)
        assertEquals(emptyList<ThemeRecord>(), database.getThemeDao().getAll())
        assertEquals(emptyList<File>(), privateWallpaperFiles(context = context))
        assertNoThemeImportTemporaryFiles()
    }

    @Test
    fun `keeps a stored wallpaper when cancelled just after the Theme commits`() = databaseTest {
        val realFontStore: IImportedFontStoreImpl = IImportedFontStoreImpl(context = context, dispatcher = databaseDispatcher)
        val importJob: CompletableDeferred<Job> = CompletableDeferred()
        val realThemeRepository: IThemeRepository = createThemeRepository(
            database = database,
            iconRepository = createIconRepositoryMock(inputIcon = TEST_ICON),
            importedFontStore = realFontStore,
            wallpaperStore = wallpaperStore
        )
        val mockThemeRepository: IThemeRepository = CancellingAfterCommitThemeRepository(
            delegate = realThemeRepository,
            importJob = importJob
        )
        val repository: IThemeImportRepositoryImpl = createSetup(
            fontStore = realFontStore,
            themeRepository = mockThemeRepository,
            scope = this,
            dispatcher = databaseDispatcher
        )
        stubThemeFile(bytes = createWallpaperThemeFile())
        assertTrue(repository.previewTheme(uri = TEST_THEME_URI) is ThemeImportPreviewResult.Ready)
        val job: Job = launch(start = CoroutineStart.UNDISPATCHED) {
            importJob.complete(currentCoroutineContext()[Job]!!)
            repository.importPreviewedTheme(apply = false)
        }
        advanceUntilIdle()
        job.join()
        val actualRow: ThemeRecord = database.getThemeDao().getAll().single()
        assertNotNull(actualRow.wallpaperFileName)
        assertEquals(1, privateWallpaperFiles(context = context).size)
        assertNoThemeImportTemporaryFiles()
    }

    @Test
    fun `rejects a theme whose manifest holds more than it declares`() = databaseTest {
        val repository: IThemeImportRepositoryImpl = createSetup()
        assertRejected(
            repository = repository,
            bytes = createThemeFile().withDeclaredEntrySize(entryName = TEST_THEME_FILE_MANIFEST_ENTRY, declaredSize = DECLARED_SMALL_SIZE),
            expected = ThemeImportRejection.ENTRY_TOO_LARGE
        )
    }

    @Test
    fun `rejects a theme whose entry holds less than it declares`() = databaseTest {
        val repository: IThemeImportRepositoryImpl = createSetup()
        assertRejected(
            repository = repository,
            bytes = createThemeFile().withDeclaredEntrySize(
                entryName = TEST_THEME_FILE_MANIFEST_ENTRY,
                declaredSize = 4096
            ),
            expected = ThemeImportRejection.TRUNCATED
        )
    }

    @Test
    fun `rejects a theme whose font holds more than it declares`() = databaseTest {
        val repository: IThemeImportRepositoryImpl = createSetup()
        assertRejected(
            repository = repository,
            bytes = primaryFontThemeFile().withDeclaredEntrySize(
                entryName = themeFileFontEntryName(fontId = TEST_IMPORTED_FONT_ID),
                declaredSize = DECLARED_SMALL_SIZE
            ),
            expected = ThemeImportRejection.ENTRY_TOO_LARGE
        )
    }

    @Test
    fun `rejects a theme whose font holds less than it declares`() = databaseTest {
        val repository: IThemeImportRepositoryImpl = createSetup()
        assertRejected(
            repository = repository,
            bytes = primaryFontThemeFile().withDeclaredEntrySize(
                entryName = themeFileFontEntryName(fontId = TEST_IMPORTED_FONT_ID),
                declaredSize = TEST_FONT_BYTES.size + 100
            ),
            expected = ThemeImportRejection.TRUNCATED
        )
    }

    @Test
    fun `rejects a file that is not a zip, a truncated zip and a foreign entry`() = databaseTest {
        val repository: IThemeImportRepositoryImpl = createSetup()
        assertRejected(
            repository = repository,
            bytes = "This is not a theme".toByteArray(),
            expected = ThemeImportRejection.NOT_A_THEME_FILE
        )
        val valid: ByteArray = createThemeFile()
        assertRejected(repository = repository, bytes = valid.copyOf(valid.size / 2), expected = ThemeImportRejection.TRUNCATED)
        val corrupted: ByteArray = valid.copyOf().also { bytes -> bytes[bytes.size - ZipFormat.END_OF_CENTRAL_DIRECTORY_SIZE] = 0 }
        assertRejected(repository = repository, bytes = corrupted, expected = ThemeImportRejection.TRUNCATED)
        assertRejected(
            repository = repository,
            bytes = createThemeFile(extraEntries = listOf("other.txt" to "x".toByteArray())),
            expected = ThemeImportRejection.NOT_A_THEME_FILE
        )
        assertRejected(
            repository = repository,
            bytes = createZip(entries = listOf(TEST_THEME_FILE_ASSETS_ENTRY to ByteArray(0))),
            expected = ThemeImportRejection.NOT_A_THEME_FILE
        )
    }

    @Test
    fun `rejects unsafe and duplicate entry names`() = databaseTest {
        val repository: IThemeImportRepositoryImpl = createSetup()
        listOf("../escape.txt", "/escape.txt", "assets\\escape.txt", "C:/escape.txt", "assets/foo\u0001.txt").forEach { unsafe ->
            assertRejected(
                repository = repository,
                bytes = createThemeFile(extraEntries = listOf(unsafe to "x".toByteArray())),
                expected = ThemeImportRejection.UNSAFE_PATH
            )
        }
        val duplicate: ByteArray = createZip(
            entries = listOf(
                TEST_THEME_FILE_MANIFEST_ENTRY to createThemeFile(),
                "assets/aaaa" to "x".toByteArray(),
                "assets/bbbb" to "x".toByteArray()
            )
        ).withRenamedEntry(entryName = "assets/bbbb", newName = "assets/aaaa")
        assertRejected(repository = repository, bytes = duplicate, expected = ThemeImportRejection.NOT_A_THEME_FILE)
    }

    @Test
    fun `rejects an oversized compressed file, entry, total size, manifest and entry count`() = databaseTest {
        val inputValid: ByteArray = createThemeFile()
        assertRejected(
            repository = createSetup(maxFileSizeBytes = SMALL_FILE_SIZE_LIMIT),
            bytes = inputValid,
            expected = ThemeImportRejection.TOO_LARGE
        )
        assertRejected(
            repository = createSetup(maxEntrySizeBytes = TEST_FONT_BYTES.size - 1L),
            bytes = primaryFontThemeFile(),
            expected = ThemeImportRejection.ENTRY_TOO_LARGE
        )
        assertRejected(
            repository = createSetup(maxEntrySizeBytes = 1_000_000L, maxTotalSizeBytes = SMALL_TOTAL_SIZE_LIMIT),
            bytes = createThemeFile(),
            expected = ThemeImportRejection.TOO_LARGE
        )
        assertRejected(
            repository = createSetup(maxManifestSizeBytes = SMALL_MANIFEST_SIZE_LIMIT),
            bytes = inputValid,
            expected = ThemeImportRejection.ENTRY_TOO_LARGE
        )
        assertRejected(
            repository = createSetup(maxEntryCount = SMALL_ENTRY_COUNT_LIMIT),
            bytes = inputValid,
            expected = ThemeImportRejection.TOO_LARGE
        )
    }

    @Test
    fun `rejects a highly compressed entry before staging any font`() = databaseTest {
        val repository: IThemeImportRepositoryImpl = createSetup()
        val inputBomb: ByteArray = primaryFontThemeFile(
            extraEntries = listOf("assets/bomb.bin" to ByteArray(HIGHLY_COMPRESSED_SIZE))
        )

        stubThemeFile(bytes = inputBomb)

        val actualPreview: ThemeImportPreviewResult = repository.previewTheme(uri = TEST_THEME_URI)

        assertEquals(ThemeImportPreviewResult.Rejected(rejection = ThemeImportRejection.TOO_LARGE), actualPreview)
        assertNoThemeImportTemporaryFiles()
        assertEquals(emptyList<File>(), privateFontFiles(context = context))
    }

    @Test
    fun `rejects unsupported, missing and invalid versions`() = databaseTest {
        val repository: IThemeImportRepositoryImpl = createSetup()
        assertRejected(
            repository = repository,
            bytes = createThemeFile(formatVersion = 2),
            expected = ThemeImportRejection.MADE_BY_NEWER_RAIL
        )
        assertRejected(
            repository = repository,
            bytes = createThemeFile(formatVersion = 0),
            expected = ThemeImportRejection.UNSUPPORTED_VERSION
        )
        assertRejected(
            repository = repository,
            bytes = createThemeFile(formatVersion = null),
            expected = ThemeImportRejection.MALFORMED_MANIFEST
        )
        assertRejected(
            repository = repository,
            bytes = createThemeFile(formatVersion = "1"),
            expected = ThemeImportRejection.MALFORMED_MANIFEST
        )
        assertRejected(
            repository = repository,
            bytes = createThemeFile(formatVersion = 1.5),
            expected = ThemeImportRejection.MALFORMED_MANIFEST
        )
    }

    @Test
    fun `rejects a corrupt manifest`() = databaseTest {
        val repository: IThemeImportRepositoryImpl = createSetup()
        assertRejected(
            repository = repository,
            bytes = createZip(entries = listOf(TEST_THEME_FILE_MANIFEST_ENTRY to "{not json".toByteArray())),
            expected = ThemeImportRejection.MALFORMED_MANIFEST
        )
        assertRejected(
            repository = repository,
            bytes = createThemeFile(manifestMutator = { manifest -> manifest.remove("theme") }),
            expected = ThemeImportRejection.MALFORMED_MANIFEST
        )
        assertRejected(
            repository = repository,
            bytes = createThemeFile(manifestMutator = { manifest -> manifest.remove("name") }),
            expected = ThemeImportRejection.MALFORMED_MANIFEST
        )
        assertRejected(
            repository = repository,
            bytes = createThemeFile(manifestMutator = { manifest -> manifest.put("fonts", "not an array") }),
            expected = ThemeImportRejection.MALFORMED_MANIFEST
        )
        assertRejected(
            repository = repository,
            bytes = createThemeFile(
                fonts = listOf(TEST_IMPORTED_FONT_ID to TEST_FONT_BYTES),
                manifestMutator = { manifest ->
                    manifest.getJSONArray("fonts").getJSONObject(0).put("entry", "assets/fonts/other.ttf")
                }
            ),
            expected = ThemeImportRejection.MALFORMED_MANIFEST
        )
        assertRejected(
            repository = repository,
            bytes = createThemeFile(
                fonts = listOf(TEST_IMPORTED_FONT_ID to TEST_FONT_BYTES),
                manifestMutator = { manifest ->
                    val fontRef: JSONObject = manifest.getJSONArray("fonts").getJSONObject(0)
                    manifest.getJSONArray("fonts").put(JSONObject(fontRef.toString()))
                }
            ),
            expected = ThemeImportRejection.MALFORMED_MANIFEST
        )
    }

    @Test
    fun `rejects a Manifest font that is not a font Rail can read`() = databaseTest {
        val repository: IThemeImportRepositoryImpl = createSetup()
        assertRejected(
            repository = repository,
            bytes = createThemeFile(
                snapshot = ThemeSnapshot(fontId = TEST_IMPORTED_FONT_ID),
                fonts = listOf(TEST_IMPORTED_FONT_ID to "not a font".toByteArray())
            ),
            expected = ThemeImportRejection.UNLOADABLE_FONT
        )
        assertNoThemeImportTemporaryFiles()
    }

    @Test
    fun `rejects a file that cannot be opened or read and logs no exception message`() = databaseTest {
        val repository: IThemeImportRepositoryImpl = createSetup()
        val logRecorder: TimberLogRecorder = TimberLogRecorder()
        val inputFailure: IOException = IOException("Read failed /secret/path")

        logRecorder.recordSuspending {
            every { mockContentResolver.openInputStream(TEST_THEME_URI) } returns null
            assertEquals(
                ThemeImportPreviewResult.Rejected(rejection = ThemeImportRejection.READ_FAILED),
                repository.previewTheme(uri = TEST_THEME_URI)
            )
            every { mockContentResolver.openInputStream(TEST_THEME_URI) } throws IOException("Cannot open")
            assertEquals(
                ThemeImportPreviewResult.Rejected(rejection = ThemeImportRejection.READ_FAILED),
                repository.previewTheme(uri = TEST_THEME_URI)
            )
            every { mockContentResolver.openInputStream(TEST_THEME_URI) } answers {
                object : InputStream() {
                    private var headerDelivered: Boolean = false

                    override fun read(): Int = throw inputFailure

                    override fun read(buffer: ByteArray, offset: Int, length: Int): Int {
                        if (headerDelivered) throw inputFailure
                        headerDelivered = true
                        byteArrayOf(0x50, 0x4B, 0x03, 0x04).copyInto(buffer, destinationOffset = offset)
                        return 4
                    }
                }
            }
            assertEquals(
                ThemeImportPreviewResult.Rejected(rejection = ThemeImportRejection.TRUNCATED),
                repository.previewTheme(uri = TEST_THEME_URI)
            )
        }

        logRecorder.assertLogged("Could not open the Theme file")
        logRecorder.assertLogged("Could not spool the Theme file")
        logRecorder.assertLoggedWithout("Cannot open", "Read failed", "/secret/path")
        assertNoThemeImportTemporaryFiles()
    }

    @Test
    fun `ignores unknown fields, defaults missing ones and accepts unknown assets entries`() = databaseTest {
        val repository: IThemeImportRepositoryImpl = createSetup()
        val manifest: JSONObject = JSONObject()
            .put("format_version", 1)
            .put("unknown_manifest_field", "ignored")
            .put("name", TEST_THEME_NAME)
            .put("theme", JSONObject("""{"version":2,"unknown_theme_field":"ignored"}"""))
        val entries: List<Pair<String, ByteArray>> = listOf(
            TEST_THEME_FILE_MANIFEST_ENTRY to manifest.toString().toByteArray(),
            "assets/wallpaper/wallpaper.png" to "future wallpaper".toByteArray()
        )

        val actualPreview: ThemeImportPreview = repository.previewReady(bytes = createZip(entries))

        assertEquals(TEST_THEME_NAME, actualPreview.name)
        assertEquals(ThemeSnapshot(), actualPreview.snapshot)
        assertEquals(emptyList<String>(), actualPreview.missingFontNames)
        assertEquals(emptyMap<FontId, File>(), actualPreview.previewFontFiles)
    }

    @Test
    fun `names a missing Icon pack and falls back to the System pack when applied`() = databaseTest {
        val repository: IThemeImportRepositoryImpl = createSetup(installedIconPacks = setOf(IconPack.SystemIconPack))
        val inputSnapshot: ThemeSnapshot = ThemeSnapshot(iconPack = TEST_ICON_PACK_PACKAGE)
        stubThemeFile(bytes = createThemeFile(snapshot = inputSnapshot))

        val actualPreview: ThemeImportPreview = repository.previewReady()

        assertEquals(TEST_ICON_PACK_PACKAGE, actualPreview.missingIconPackPackage)
        assertEquals(inputSnapshot, actualPreview.snapshot)
        val actualCommit: ThemeImportCommitResult = repository.importPreviewedTheme(apply = true)
        assertTrue(actualCommit is ThemeImportCommitResult.Imported)
        assertNotNull((actualCommit as ThemeImportCommitResult.Imported).previousLook)
        assertEquals(null, database.getSettingsDao().getRow()?.iconPack)
        assertEquals(inputSnapshot, parseThemeSnapshot(database.getThemeDao().getAll().single().snapshot))
    }

    @Test
    fun `names fonts the Manifest omits or leaves out of the zip and does not reuse an existing font by id`() = databaseTest {
        val repository: IThemeImportRepositoryImpl = createSetup()
        val storedFile: File = writeStoredFont(fileName = TEST_SECOND_IMPORTED_FONT_ID.value, bytes = TEST_FONT_BYTES)
        val inputSnapshot: ThemeSnapshot = ThemeSnapshot(
            fontId = FontId(value = "missing-font.ttf"),
            twoFontMode = true,
            decorativeFontId = TEST_SECOND_IMPORTED_FONT_ID
        )
        stubThemeFile(
            bytes = createThemeFile(
                snapshot = inputSnapshot,
                omittedFonts = listOf("missing-font.ttf" to "Missing Font")
            )
        )

        val actualPreview: ThemeImportPreview = repository.previewReady()

        assertEquals(listOf("Missing Font", TEST_SECOND_IMPORTED_FONT_NAME), actualPreview.missingFontNames)
        assertEquals(FontId.SYSTEM, actualPreview.snapshot.fontId)
        assertEquals(FontId.SYSTEM, actualPreview.snapshot.decorativeFontId)
        assertEquals(emptyMap<FontId, File>(), actualPreview.previewFontFiles)
        repository.discardPreviewedTheme()
        advanceUntilIdle()
        assertArrayEquals(TEST_FONT_BYTES, storedFile.readBytes())
        assertEquals(listOf(storedFile), privateFontFiles(context = context))
    }

    @Test
    fun `names a font the Manifest lists whose entry the zip lacks`() = databaseTest {
        val repository: IThemeImportRepositoryImpl = createSetup()
        val missingFontId: String = "aaaaaaaa-bbbb-4ccc-8ddd-eeeeeeeeeeee_Phantom.ttf"
        val manifest: JSONObject = JSONObject()
            .put("format_version", 1)
            .put("name", TEST_THEME_NAME)
            .put(
                "theme",
                JSONObject(ThemeSnapshot(fontId = FontId(value = missingFontId), twoFontMode = true).toJson())
            )
            .put(
                "fonts",
                JSONArray().put(
                    JSONObject()
                        .put("id", missingFontId)
                        .put("entry", themeFileFontEntryName(fontId = FontId(value = missingFontId)))
                )
            )
        stubThemeFile(bytes = createZip(listOf(TEST_THEME_FILE_MANIFEST_ENTRY to manifest.toString().toByteArray())))

        val actualPreview: ThemeImportPreview = repository.previewReady()

        assertEquals(listOf("Phantom"), actualPreview.missingFontNames)
        assertEquals(FontId.SYSTEM, actualPreview.snapshot.fontId)
        assertEquals(emptyMap<FontId, File>(), actualPreview.previewFontFiles)
    }

    @Test
    fun `reuses an imported font whose content matches and does not duplicate it`() = databaseTest {
        val repository: IThemeImportRepositoryImpl = createSetup()
        val storedFile: File = writeStoredFont(fileName = TEST_SECOND_IMPORTED_FONT_ID.value, bytes = TEST_FONT_BYTES)
        val inputSnapshot: ThemeSnapshot = ThemeSnapshot(fontId = TEST_IMPORTED_FONT_ID)
        stubThemeFile(
            bytes = createThemeFile(
                snapshot = inputSnapshot,
                fonts = listOf(TEST_IMPORTED_FONT_ID to TEST_FONT_BYTES)
            )
        )

        val actualPreview: ThemeImportPreview = repository.previewReady()

        assertEquals(TEST_SECOND_IMPORTED_FONT_ID, actualPreview.snapshot.fontId)
        assertEquals(mapOf(TEST_SECOND_IMPORTED_FONT_ID to storedFile), actualPreview.previewFontFiles)
        assertEquals(
            ThemeImportCommitResult.Imported(themeName = TEST_THEME_NAME, previousLook = null, wallpaper = null),
            repository.importPreviewedTheme(apply = false)
        )
        assertEquals(listOf(storedFile), privateFontFiles(context = context))
        assertArrayEquals(TEST_FONT_BYTES, storedFile.readBytes())
        assertEquals(
            ThemeSnapshot(fontId = TEST_SECOND_IMPORTED_FONT_ID),
            parseThemeSnapshot(database.getThemeDao().getAll().single().snapshot)
        )
    }

    @Test
    fun `does not overwrite or reuse an existing font with the same id but different bytes`() = databaseTest {
        val repository: IThemeImportRepositoryImpl = createSetup()
        val storedFile: File = writeStoredFont(fileName = TEST_IMPORTED_FONT_ID.value, bytes = TEST_FONT_BYTES)
        val inputDifferentBytes: ByteArray = differentValidFontBytes()
        stubThemeFile(
            bytes = createThemeFile(
                snapshot = ThemeSnapshot(fontId = TEST_IMPORTED_FONT_ID),
                fonts = listOf(TEST_IMPORTED_FONT_ID to inputDifferentBytes)
            )
        )

        val actualPreview: ThemeImportPreview = repository.previewReady()
        val localFontId: FontId = actualPreview.snapshot.fontId
        assertNotEquals(TEST_IMPORTED_FONT_ID, localFontId)
        assertEquals(emptyList<File>(), privateFontFiles(context = context).filter { file -> file != storedFile })
        assertEquals(
            ThemeImportCommitResult.Imported(themeName = TEST_THEME_NAME, previousLook = null, wallpaper = null),
            repository.importPreviewedTheme(apply = false)
        )

        val actualFiles: List<File> = privateFontFiles(context = context)
        assertEquals(setOf(storedFile, File(privateFontDirectory(context = context), localFontId.value)), actualFiles.toSet())
        assertArrayEquals(TEST_FONT_BYTES, storedFile.readBytes())
        assertArrayEquals(inputDifferentBytes, File(privateFontDirectory(context = context), localFontId.value).readBytes())
        assertEquals(
            ThemeSnapshot(fontId = localFontId),
            parseThemeSnapshot(database.getThemeDao().getAll().single().snapshot)
        )
    }

    @Test
    fun `stores a second font from the same file and rolls back the first when the second fails`() = databaseTest {
        val realFontStore: IImportedFontStoreImpl = IImportedFontStoreImpl(context = context, dispatcher = databaseDispatcher)
        val mockFontStore: FailingWriteFontStore = FailingWriteFontStore(delegate = realFontStore, failOnWrite = 2)
        val repository: IThemeImportRepositoryImpl = createSetup(fontStore = mockFontStore)
        val inputSnapshot: ThemeSnapshot = ThemeSnapshot(
            fontId = TEST_IMPORTED_FONT_ID,
            twoFontMode = true,
            decorativeFontId = TEST_SECOND_IMPORTED_FONT_ID
        )
        stubThemeFile(
            bytes = createThemeFile(
                snapshot = inputSnapshot,
                fonts = listOf(
                    TEST_IMPORTED_FONT_ID to TEST_FONT_BYTES,
                    TEST_SECOND_IMPORTED_FONT_ID to differentValidFontBytes()
                )
            )
        )
        val actualPreview: ThemeImportPreview = repository.previewReady()
        assertNotEquals(TEST_IMPORTED_FONT_ID, actualPreview.snapshot.fontId)
        assertNotEquals(TEST_SECOND_IMPORTED_FONT_ID, actualPreview.snapshot.decorativeFontId)

        val actualCommit: ThemeImportCommitResult = repository.importPreviewedTheme(apply = false)

        assertEquals(ThemeImportCommitResult.Failed, actualCommit)
        assertEquals(2, mockFontStore.writeCalls)
        assertEquals(emptyList<File>(), privateFontFiles(context = context))
        assertEquals(emptyList<ThemeRecord>(), database.getThemeDao().getAll())
        assertNoThemeImportTemporaryFiles()
    }

    @Test
    fun `rolls back written fonts when storing the Theme row fails`() = databaseTest {
        val realFontStore: IImportedFontStoreImpl = IImportedFontStoreImpl(context = context, dispatcher = databaseDispatcher)
        val realThemeRepository: IThemeRepository =
            createThemeRepository(database, createIconRepositoryMock(inputIcon = TEST_ICON), realFontStore, wallpaperStore)
        val mockThemeRepository: FailingImportThemeRepository = FailingImportThemeRepository(delegate = realThemeRepository)
        val repository: IThemeImportRepositoryImpl = createSetup(fontStore = realFontStore, themeRepository = mockThemeRepository)
        stubThemeFile(
            bytes = primaryFontThemeFile()
        )
        repository.previewReady()

        val actualCommit: ThemeImportCommitResult = repository.importPreviewedTheme(apply = false)

        assertEquals(ThemeImportCommitResult.Failed, actualCommit)
        assertEquals(emptyList<File>(), privateFontFiles(context = context))
        assertEquals(emptyList<ThemeRecord>(), database.getThemeDao().getAll())
        assertNoThemeImportTemporaryFiles()
    }

    @Test
    fun `rolls back written fonts on cancellation and rethrows it`() = databaseTest {
        val realFontStore: IImportedFontStoreImpl = IImportedFontStoreImpl(context = context, dispatcher = databaseDispatcher)
        val mockThemeRepository: FailingImportThemeRepository = FailingImportThemeRepository(
            delegate = createThemeRepository(database, createIconRepositoryMock(inputIcon = TEST_ICON), realFontStore, wallpaperStore),
            failure = CancellationException("The Theme import was cancelled")
        )
        val repository: IThemeImportRepositoryImpl = createSetup(fontStore = realFontStore, themeRepository = mockThemeRepository)
        stubThemeFile(
            bytes = primaryFontThemeFile()
        )
        repository.previewReady()

        val actualException: Throwable? = runCatching {
            repository.importPreviewedTheme(apply = false)
        }.exceptionOrNull()

        assertTrue(actualException is CancellationException)
        assertEquals(emptyList<File>(), privateFontFiles(context = context))
        assertEquals(emptyList<ThemeRecord>(), database.getThemeDao().getAll())
        assertNoThemeImportTemporaryFiles()
    }

    @Test
    fun `cancelling a preview and discarding it stores nothing and leaves no temporary files`() = databaseTest {
        val repository: IThemeImportRepositoryImpl = createSetup()
        stubThemeFile(
            bytes = primaryFontThemeFile()
        )
        repository.previewReady()
        assertTrue(importStagingDirectories().isNotEmpty())

        repository.discardPreviewedTheme()
        advanceUntilIdle()

        assertEquals(emptyList<ThemeRecord>(), database.getThemeDao().getAll())
        assertEquals(emptyList<File>(), privateFontFiles(context = context))
        assertNoThemeImportTemporaryFiles()
    }

    @Test
    fun `logs no Theme name, URI, path or font file name when an import fails`() = databaseTest {
        val realFontStore: IImportedFontStoreImpl = IImportedFontStoreImpl(context = context, dispatcher = databaseDispatcher)
        val mockThemeRepository: IThemeRepository = FailingImportThemeRepository(
            delegate = createThemeRepository(
                database = database,
                iconRepository = createIconRepositoryMock(inputIcon = TEST_ICON),
                importedFontStore = realFontStore,
                wallpaperStore = wallpaperStore
            )
        )
        val repository: IThemeImportRepositoryImpl = createSetup(
            fontStore = realFontStore,
            themeRepository = mockThemeRepository
        )
        val logRecorder: TimberLogRecorder = TimberLogRecorder()

        logRecorder.recordSuspending {
            repository.previewReady(bytes = primaryFontThemeFile(name = "Secret Theme"))
            assertEquals(ThemeImportCommitResult.Failed, repository.importPreviewedTheme(apply = false))
        }

        logRecorder.assertLogged("Could not import the Theme file")
        logRecorder.assertLoggedWithout(
            "Secret Theme",
            TEST_THEME_URI.toString(),
            TEST_IMPORTED_FONT_ID.value,
            "font-0"
        )
        assertEquals(emptyList<File>(), privateFontFiles(context = context))
    }

    @Test
    fun `keeps fonts and the Theme when cancelled just after the Theme transaction commits`() = databaseTest {
        val realFontStore: IImportedFontStoreImpl = IImportedFontStoreImpl(context = context, dispatcher = databaseDispatcher)
        val importJob: CompletableDeferred<Job> = CompletableDeferred()
        val mockThemeRepository: IThemeRepository = CancellingAfterCommitThemeRepository(
            delegate = createThemeRepository(
                database = database,
                iconRepository = createIconRepositoryMock(inputIcon = TEST_ICON),
                importedFontStore = realFontStore,
                wallpaperStore = wallpaperStore
            ),
            importJob = importJob
        )
        val repository: IThemeImportRepositoryImpl = createSetup(
            fontStore = realFontStore,
            themeRepository = mockThemeRepository,
            scope = this,
            dispatcher = databaseDispatcher
        )
        stubThemeFile(bytes = primaryFontThemeFile())
        assertTrue(repository.previewTheme(uri = TEST_THEME_URI) is ThemeImportPreviewResult.Ready)

        val job: Job = launch(start = CoroutineStart.UNDISPATCHED) {
            importJob.complete(currentCoroutineContext()[Job]!!)
            repository.importPreviewedTheme(apply = false)
        }
        advanceUntilIdle()
        job.join()

        assertEquals(1, database.getThemeDao().getAll().size)
        assertEquals(1, privateFontFiles(context = context).size)
    }

    @Test
    fun `discarding during a preview read leaves no session or staged files`() = databaseTest {
        val mockFontStore: GatedRefreshFontStore = GatedRefreshFontStore(
            delegate = IImportedFontStoreImpl(context = context, dispatcher = databaseDispatcher)
        )
        val repository: IThemeImportRepositoryImpl = createSetup(fontStore = mockFontStore)
        stubThemeFile(bytes = primaryFontThemeFile())
        val previewJob: Job = launch {
            repository.previewTheme(uri = TEST_THEME_URI)
        }
        runCurrent()
        assertTrue(mockFontStore.firstRefreshStarted.isCompleted)

        repository.discardPreviewedTheme()
        mockFontStore.releaseFirstRefresh.complete(Unit)
        advanceUntilIdle()
        previewJob.join()

        assertNoThemeImportTemporaryFiles()
        assertEquals(ThemeImportCommitResult.Failed, repository.importPreviewedTheme(apply = false))
    }

    @Test
    fun `a second pick during a preview read keeps only the second preview`() = databaseTest {
        val mockFontStore: GatedRefreshFontStore = GatedRefreshFontStore(
            delegate = IImportedFontStoreImpl(context = context, dispatcher = databaseDispatcher)
        )
        val repository: IThemeImportRepositoryImpl = createSetup(fontStore = mockFontStore)
        val firstUri: Uri = Uri.parse("content://rail.test/first.rlt")
        val secondUri: Uri = Uri.parse("content://rail.test/second.rlt")
        val firstBytes: ByteArray = createThemeFile(name = "First")
        val secondBytes: ByteArray = primaryFontThemeFile(name = "Second")
        every { mockContentResolver.openInputStream(firstUri) } answers { ByteArrayInputStream(firstBytes) }
        every { mockContentResolver.openInputStream(secondUri) } answers { ByteArrayInputStream(secondBytes) }
        val firstPreview: Deferred<ThemeImportPreviewResult> = async {
            repository.previewTheme(uri = firstUri)
        }
        runCurrent()
        assertTrue(mockFontStore.firstRefreshStarted.isCompleted)

        val secondPreview: Deferred<ThemeImportPreviewResult> = async {
            repository.previewTheme(uri = secondUri)
        }
        runCurrent()
        mockFontStore.releaseFirstRefresh.complete(Unit)
        advanceUntilIdle()

        assertTrue(firstPreview.await() is ThemeImportPreviewResult.Rejected)
        val actualSecond: ThemeImportPreview = (secondPreview.await() as ThemeImportPreviewResult.Ready).preview
        assertEquals("Second", actualSecond.name)
        val stagedFile: File = actualSecond.previewFontFiles.getValue(FontId(value = actualSecond.snapshot.fontId.value))
        assertTrue(stagedFile.isFile)
        val stagedDirectories: List<File> = importStagingDirectories()
        assertEquals(1, stagedDirectories.size)
        assertEquals(
            ThemeImportCommitResult.Imported(themeName = "Second", previousLook = null, wallpaper = null),
            repository.importPreviewedTheme(apply = false)
        )
    }

    @Test
    fun `a cancelled preview from a stalled provider blocks no later preview and leaves no file`() = stalledPreviewTest {
        preview.cancelAndJoin()

        val actualSecond: ThemeImportPreview = repository.previewReady()
        releaseStalledRead()

        assertEquals(SECOND_THEME_NAME, actualSecond.name)
        assertEquals(emptyList<File>(), themeReadFiles())
        assertEquals(1, importStagingDirectories().size)
    }

    @Test
    fun `a newer preview wins while an older provider read is stalled`() = stalledPreviewTest {
        val actualSecond: ThemeImportPreview = repository.previewReady()
        releaseStalledRead()
        val actualFirst: ThemeImportPreviewResult = preview.await()

        assertEquals(ThemeImportPreviewResult.Rejected(rejection = ThemeImportRejection.READ_FAILED), actualFirst)
        assertEquals(SECOND_THEME_NAME, actualSecond.name)
        assertEquals(emptyList<File>(), themeReadFiles())
        assertEquals(
            ThemeImportCommitResult.Imported(themeName = SECOND_THEME_NAME, previousLook = null, wallpaper = null),
            repository.importPreviewedTheme(apply = false)
        )
    }

    @Test
    fun `does not name a missing Icon pack when installed packs cannot be read`() = databaseTest {
        val repository: IThemeImportRepositoryImpl = createSetup()
        coEvery { mockIconRepository.getInstalledIconPacks() } throws IllegalStateException("Cannot read packs")
        stubThemeFile(bytes = createThemeFile(snapshot = ThemeSnapshot(iconPack = TEST_ICON_PACK_PACKAGE)))

        val actualPreview: ThemeImportPreview = repository.previewReady()

        assertNull(actualPreview.missingIconPackPackage)
    }

    @Test
    fun `rejects a snapshot whose Icon pack is not a package name of at most 255 characters`() = databaseTest {
        val repository: IThemeImportRepositoryImpl = createSetup()
        val inputIconPacks: List<String> = listOf(
            createPackageName(length = MAX_IDENTIFIER_LENGTH + 1),
            "com.example\u0001.iconpack",
            "com.example/iconpack",
            "com..iconpack",
            "com.1iconpack",
            "iconpack"
        )
        inputIconPacks.forEach { inputIconPack: String ->
            assertRejectedSnapshot(repository = repository, snapshot = ThemeSnapshot(iconPack = inputIconPack))
        }
    }

    @Test
    fun `rejects a snapshot whose used or dormant Font id is unsafe or too long`() = databaseTest {
        val repository: IThemeImportRepositoryImpl = createSetup()
        val inputFontIds: List<FontId> = listOf(
            FontId(value = "f".repeat(MAX_IDENTIFIER_LENGTH + 1)),
            FontId(value = "font\u0001.ttf"),
            FontId(value = "fonts/font.ttf")
        )
        inputFontIds.forEach { inputFontId: FontId ->
            assertRejectedSnapshot(repository = repository, snapshot = ThemeSnapshot(fontId = inputFontId))
            assertRejectedSnapshot(
                repository = repository,
                snapshot = ThemeSnapshot(twoFontMode = false, decorativeFontId = inputFontId)
            )
        }
    }

    @Test
    fun `accepts a snapshot with the longest Icon pack and Font ids and the most omitted fonts`() = databaseTest {
        val repository: IThemeImportRepositoryImpl = createSetup()
        val inputSnapshot: ThemeSnapshot = ThemeSnapshot(
            fontId = FontId.FRAUNCES,
            twoFontMode = false,
            decorativeFontId = FontId(value = "f".repeat(MAX_IDENTIFIER_LENGTH)),
            iconPack = createPackageName(length = MAX_IDENTIFIER_LENGTH)
        )

        val actualPreview: ThemeImportPreview = repository.previewReady(
            bytes = createThemeFile(snapshot = inputSnapshot, omittedFonts = createOmittedFonts(count = MAX_LISTED_FONT_COUNT))
        )

        assertEquals(inputSnapshot, actualPreview.snapshot)
        assertEquals(MAX_LISTED_FONT_COUNT, actualPreview.missingFontNames.size)
    }

    @Test
    fun `rejects a Manifest listing more fonts or omitted fonts than a Theme file can hold`() = databaseTest {
        val repository: IThemeImportRepositoryImpl = createSetup()
        val inputFontRefs: JSONArray = JSONArray(
            List(MAX_LISTED_FONT_COUNT + 1) { index: Int ->
                JSONObject()
                    .put(ThemeFileFormat.KEY_ID, "font-$index.ttf")
                    .put(ThemeFileFormat.KEY_ENTRY, "assets/fonts/font-$index.ttf")
            }
        )

        assertRejected(
            repository = repository,
            bytes = createThemeFile(omittedFonts = createOmittedFonts(count = MAX_LISTED_FONT_COUNT + 1)),
            expected = ThemeImportRejection.MALFORMED_MANIFEST
        )
        assertRejected(
            repository = repository,
            bytes = createThemeFile(manifestMutator = { manifest: JSONObject -> manifest.put(ThemeFileFormat.KEY_FONTS, inputFontRefs) }),
            expected = ThemeImportRejection.MALFORMED_MANIFEST
        )
    }

    @Test
    fun `rejects a deeply nested manifest as malformed`() = databaseTest {
        val repository: IThemeImportRepositoryImpl = createSetup()
        val manifest: String = """{"format_version":1,"name":"$TEST_THEME_NAME","theme":{"font_id":${createDeeplyNestedJsonArray()}}}"""
        stubThemeFile(bytes = createZip(entries = listOf(TEST_THEME_FILE_MANIFEST_ENTRY to manifest.toByteArray())))

        val actualResult: ThemeImportPreviewResult = repository.previewTheme(uri = TEST_THEME_URI)

        assertEquals(ThemeImportPreviewResult.Rejected(rejection = ThemeImportRejection.MALFORMED_MANIFEST), actualResult)
        assertNoThemeImportTemporaryFiles()
    }

    @Test
    fun `discarding detaches the preview at once and deletes its files on the injected scope`() = databaseTest {
        val deletionDispatcher: TestDispatcher = StandardTestDispatcher(testScheduler)
        val deletionScope: CoroutineScope = CoroutineScope(SupervisorJob() + deletionDispatcher)
        val repository: IThemeImportRepositoryImpl = createSetup(scope = deletionScope)
        stubThemeFile(
            bytes = primaryFontThemeFile()
        )
        repository.previewReady()
        val stagedDirectory: File = importStagingDirectories().single()

        repository.discardPreviewedTheme()

        assertTrue(stagedDirectory.exists())
        assertEquals(ThemeImportCommitResult.Failed, repository.importPreviewedTheme(apply = false))
        advanceUntilIdle()
        assertFalse(stagedDirectory.exists())
    }

    @Test
    fun `removes stale temporary files before a preview`() = databaseTest {
        val repository: IThemeImportRepositoryImpl = createSetup()
        val staleStaging: File = File(context.cacheDir, THEME_IMPORT_STAGING_PREFIX + "stale").apply { mkdirs() }
        val staleRead: File = File(context.cacheDir, THEME_READ_FILE_PREFIX + "stale").apply { writeText("stale") }
        stubThemeFile(bytes = createThemeFile())

        repository.previewReady()

        assertFalse(staleStaging.exists())
        assertFalse(staleRead.exists())
        repository.discardPreviewedTheme()
        advanceUntilIdle()
        assertNoThemeImportTemporaryFiles()
    }

    @Test
    fun `sanitizes and caps the Theme name to UTF-16 length without splitting a surrogate pair`() = databaseTest {
        val repository: IThemeImportRepositoryImpl = createSetup()
        assertEquals("Work Name", repository.previewReady(bytes = createThemeFile(name = "  Work\u0007Name\n")).name)
        val splitEmojiName: String = "W".repeat(MAX_THEME_NAME_LENGTH - 1) + "\uD83C\uDF1F" + "Extra"
        val actualSplitName: String = repository.previewReady(bytes = createThemeFile(name = splitEmojiName)).name
        assertEquals("W".repeat(MAX_THEME_NAME_LENGTH - 1), actualSplitName)
        assertEquals(MAX_THEME_NAME_LENGTH - 1, actualSplitName.length)
        val completeEmojiName: String = "W".repeat(MAX_THEME_NAME_LENGTH - 2) + "\uD83C\uDF1F" + "Extra"
        val actualCompleteName: String = repository.previewReady(bytes = createThemeFile(name = completeEmojiName)).name
        assertEquals("W".repeat(MAX_THEME_NAME_LENGTH - 2) + "\uD83C\uDF1F", actualCompleteName)
        assertEquals(MAX_THEME_NAME_LENGTH, actualCompleteName.length)
        assertEquals(
            "W".repeat(MAX_THEME_NAME_LENGTH),
            repository.previewReady(bytes = createThemeFile(name = "W".repeat(LONG_NAME_REPEAT))).name
        )
    }

    @Test
    fun `allows an imported Theme to share a name with a saved Theme`() = databaseTest {
        val repository: IThemeImportRepositoryImpl = createSetup()
        themeRepository.saveTheme(name = TEST_THEME_NAME, snapshot = ThemeSnapshot(themeMode = ThemeMode.DARK), wallpaperSource = null)

        repository.previewReady(bytes = createThemeFile(name = TEST_THEME_NAME))
        repository.importPreviewedTheme(apply = false)

        val actualNames: List<String> = database.getThemeDao().getAll().map { record -> record.name }
        assertEquals(listOf(TEST_THEME_NAME, TEST_THEME_NAME), actualNames)
    }

    @Test
    fun `imports the previewed Theme once when two commits overlap`() = databaseTest {
        val mockIconRepository: IIconRepository = createIconRepositoryMock(inputIcon = TEST_ICON)
        val realFontStore: IImportedFontStore = IImportedFontStoreImpl(context = context, dispatcher = databaseDispatcher)
        val realThemeRepository: IThemeRepository = createThemeRepository(database, mockIconRepository, realFontStore, wallpaperStore)
        val importStarted: CompletableDeferred<Unit> = CompletableDeferred()
        val releaseImport: CompletableDeferred<Unit> = CompletableDeferred()
        val mockThemeRepository: IThemeRepository = GatedImportThemeRepository(
            delegate = realThemeRepository,
            importStarted = importStarted,
            releaseImport = releaseImport
        )
        val repository: IThemeImportRepositoryImpl = createSetup(fontStore = realFontStore, themeRepository = mockThemeRepository)
        repository.previewReady(
            bytes = primaryFontThemeFile()
        )

        val firstCommit: Deferred<ThemeImportCommitResult> = async {
            repository.importPreviewedTheme(apply = false)
        }
        advanceUntilIdle()
        assertTrue(importStarted.isCompleted)
        val secondCommit: Deferred<ThemeImportCommitResult> = async {
            repository.importPreviewedTheme(apply = false)
        }
        runCurrent()
        releaseImport.complete(Unit)
        advanceUntilIdle()

        assertEquals(
            ThemeImportCommitResult.Imported(themeName = TEST_THEME_NAME, previousLook = null, wallpaper = null),
            firstCommit.await()
        )
        assertEquals(ThemeImportCommitResult.Failed, secondCommit.await())
        assertEquals(1, database.getThemeDao().getAll().size)
        assertEquals(1, privateFontFiles(context = context).size)
    }

    @Test
    fun `rejects Manifest font ids holding a path separator`() = databaseTest {
        val repository: IThemeImportRepositoryImpl = createSetup()
        assertRejected(
            repository = repository,
            bytes = createThemeFile(fonts = listOf(FontId(value = "assets/font.ttf") to TEST_FONT_BYTES)),
            expected = ThemeImportRejection.MALFORMED_MANIFEST
        )
        assertRejected(
            repository = repository,
            bytes = createThemeFile(omittedFonts = listOf("bad/font.ttf" to "Bad Font")),
            expected = ThemeImportRejection.MALFORMED_MANIFEST
        )
    }

    @Test
    fun `names a missing used font whose id has no display name`() = databaseTest {
        val repository: IThemeImportRepositoryImpl = createSetup()
        stubThemeFile(bytes = createThemeFile(snapshot = ThemeSnapshot(fontId = FontId(value = "..."))))

        val actualPreview: ThemeImportPreview = repository.previewReady()

        assertEquals(listOf("..."), actualPreview.missingFontNames)
        assertEquals(FontId.SYSTEM, actualPreview.snapshot.fontId)
    }

    @Test
    fun `stores a nameless Imported font under a nameless generated Font id`() = databaseTest {
        val repository: IThemeImportRepositoryImpl = createSetup()
        val inputFontId: FontId = FontId(value = "6f2b1a4c-8d3e-4f5a-9b7c-0d1e2f3a4b5c.ttf")
        stubThemeFile(
            bytes = createThemeFile(
                snapshot = ThemeSnapshot(fontId = inputFontId),
                fonts = listOf(inputFontId to TEST_FONT_BYTES)
            )
        )

        val actualPreview: ThemeImportPreview = repository.previewReady()
        val localFontId: FontId = actualPreview.snapshot.fontId
        assertTrue(localFontId.value.matches(Regex("[0-9a-f]{8}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{12}\\.ttf")))
        assertEquals(
            ThemeImportCommitResult.Imported(themeName = TEST_THEME_NAME, previousLook = null, wallpaper = null),
            repository.importPreviewedTheme(apply = false)
        )
        val storedFile: File = requireNotNull(privateFontFiles(context = context).singleOrNull())
        assertEquals(localFontId.value, storedFile.name)
        assertArrayEquals(TEST_FONT_BYTES, storedFile.readBytes())
    }

    @Test
    fun `rolls back a font whose write is cancelled as it returns`() = databaseTest {
        val realFontStore: IImportedFontStoreImpl = IImportedFontStoreImpl(context = context, dispatcher = databaseDispatcher)
        val mockFontStore: CancellingAfterWriteFontStore = CancellingAfterWriteFontStore(delegate = realFontStore)
        val repository: IThemeImportRepositoryImpl = createSetup(fontStore = mockFontStore)
        stubThemeFile(
            bytes = primaryFontThemeFile()
        )
        repository.previewReady()

        val actualException: Throwable? = runCatching {
            repository.importPreviewedTheme(apply = false)
        }.exceptionOrNull()

        assertTrue(actualException is CancellationException)
        assertEquals(emptyList<File>(), privateFontFiles(context = context))
        assertEquals(emptyList<ThemeRecord>(), database.getThemeDao().getAll())
        assertNoThemeImportTemporaryFiles()
    }

    @Test
    fun `leaves no preview when cancelled as the read returns`() = databaseTest {
        val mockFontStore: IImportedFontStore = createImportedFontStoreMock()
        val mockDispatcher: ControlledDispatcher = ControlledDispatcher(delegate = databaseDispatcher)
        val repository: IThemeImportRepositoryImpl = createSetup(fontStore = mockFontStore, dispatcher = mockDispatcher)
        stubThemeFile(bytes = createThemeFile())
        val previewJob: Job = launch { repository.previewTheme(uri = TEST_THEME_URI) }
        mockDispatcher.isReadyToCancel = { importStagingDirectories().isNotEmpty() }
        mockDispatcher.cancelJobAfterDispatch = previewJob

        advanceUntilIdle()
        previewJob.join()

        assertTrue(previewJob.isCancelled)
        assertNoThemeImportTemporaryFiles()
        assertEquals(ThemeImportCommitResult.Failed, repository.importPreviewedTheme(apply = false))
    }

    @Test
    fun `deletes an imported Theme's staging on the repository dispatcher`() = databaseTest {
        val mockDispatcher: ControlledDispatcher = ControlledDispatcher(delegate = databaseDispatcher)
        val mockIconRepository: IIconRepository = createIconRepositoryMock(inputIcon = TEST_ICON)
        val realFontStore: IImportedFontStoreImpl = IImportedFontStoreImpl(context = context, dispatcher = databaseDispatcher)
        val mockThemeRepository: IThemeRepository = PausingThemeRepository(
            delegate = createThemeRepository(database, mockIconRepository, realFontStore, wallpaperStore),
            onImportSaved = mockDispatcher::pause
        )
        val repository: IThemeImportRepositoryImpl = createSetup(
            fontStore = realFontStore,
            themeRepository = mockThemeRepository,
            dispatcher = mockDispatcher
        )
        stubThemeFile(bytes = createThemeFile())
        repository.previewReady()
        val stagedDirectory: File = importStagingDirectories().single()

        val importJob: Deferred<ThemeImportCommitResult> = async {
            repository.importPreviewedTheme(apply = false)
        }
        runCurrent()

        assertTrue(stagedDirectory.exists())
        mockDispatcher.resume()
        advanceUntilIdle()
        assertEquals(
            ThemeImportCommitResult.Imported(themeName = TEST_THEME_NAME, previousLook = null, wallpaper = null),
            importJob.await()
        )
        assertFalse(stagedDirectory.exists())
    }

    private suspend fun IThemeImportRepository.previewReady(): ThemeImportPreview {
        val actualResult: ThemeImportPreviewResult = previewTheme(uri = TEST_THEME_URI)
        assertTrue(actualResult is ThemeImportPreviewResult.Ready)
        return (actualResult as ThemeImportPreviewResult.Ready).preview
    }

    private suspend fun IThemeImportRepository.previewReady(bytes: ByteArray): ThemeImportPreview {
        stubThemeFile(bytes = bytes)
        return previewReady()
    }

    private suspend fun assertRejected(repository: IThemeImportRepository, bytes: ByteArray, expected: ThemeImportRejection) {
        stubThemeFile(bytes = bytes)
        assertEquals(
            ThemeImportPreviewResult.Rejected(rejection = expected),
            repository.previewTheme(uri = TEST_THEME_URI)
        )
        assertNoThemeImportTemporaryFiles()
    }

    private suspend fun assertRejectedSnapshot(repository: IThemeImportRepository, snapshot: ThemeSnapshot) {
        assertRejected(
            repository = repository,
            bytes = createThemeFile(snapshot = snapshot),
            expected = ThemeImportRejection.MALFORMED_MANIFEST
        )
        assertEquals(ThemeImportCommitResult.Failed, repository.importPreviewedTheme(apply = false))
        assertEquals(emptyList<ThemeRecord>(), database.getThemeDao().getAll())
    }

    private fun createPackageName(length: Int): String = PACKAGE_NAME_PREFIX.padEnd(length = length, padChar = 'a')

    private fun createOmittedFonts(count: Int): List<Pair<String, String>> =
        List(count) { index: Int -> "font-$index.ttf" to "Font $index" }

    private fun stubThemeFile(bytes: ByteArray) {
        every { mockContentResolver.openInputStream(TEST_THEME_URI) } answers { ByteArrayInputStream(bytes) }
    }

    private fun TestScope.createSetup(
        installedIconPacks: Set<IconPack> = setOf(IconPack.SystemIconPack),
        fontStore: IImportedFontStore? = null,
        themeRepository: IThemeRepository? = null,
        scope: CoroutineScope = this,
        dispatcher: CoroutineDispatcher = databaseDispatcher,
        maxFileSizeBytes: Long = ThemeFileFormat.MAX_FILE_SIZE_BYTES,
        maxEntryCount: Int = ThemeFileFormat.MAX_ENTRY_COUNT,
        maxEntrySizeBytes: Long = ThemeFileFormat.MAX_ENTRY_SIZE_BYTES,
        maxTotalSizeBytes: Long = ThemeFileFormat.MAX_TOTAL_SIZE_BYTES,
        maxManifestSizeBytes: Long = ZipFormat.MAX_MANIFEST_SIZE_BYTES,
        configuredWallpaperStore: IThemeWallpaperStore = wallpaperStore
    ): IThemeImportRepositoryImpl {
        val configuredFontStore: IImportedFontStore =
            fontStore ?: IImportedFontStoreImpl(context = context, dispatcher = databaseDispatcher)
        val mockConfiguredIconRepository: IIconRepository =
            createIconRepositoryMock(inputIcon = TEST_ICON, installedIconPacks = installedIconPacks)
        val configuredThemeRepository: IThemeRepository =
            themeRepository ?: createThemeRepository(database, mockConfiguredIconRepository, configuredFontStore, configuredWallpaperStore)
        this@IThemeImportRepositoryImplTest.fontStore = configuredFontStore
        this@IThemeImportRepositoryImplTest.mockIconRepository = mockConfiguredIconRepository
        this@IThemeImportRepositoryImplTest.themeRepository = configuredThemeRepository
        return IThemeImportRepositoryImpl(
            context = context,
            themeRepository = configuredThemeRepository,
            importedFontStore = configuredFontStore,
            iconRepository = mockConfiguredIconRepository,
            scope = scope,
            dispatcher = dispatcher,
            maxFileSizeBytes = maxFileSizeBytes,
            maxEntryCount = maxEntryCount,
            maxEntrySizeBytes = maxEntrySizeBytes,
            maxTotalSizeBytes = maxTotalSizeBytes,
            maxManifestSizeBytes = maxManifestSizeBytes
        )
    }

    private suspend fun writeStoredFont(fileName: String, bytes: ByteArray): File {
        val result: FontWriteResult = fontStore.write(
            fileName = fileName,
            source = bytes.inputStream(),
            maxBytes = TEST_FONT_MAX_BYTES
        )
        assertTrue(result is FontWriteResult.Written)
        return (result as FontWriteResult.Written).file
    }

    private fun primaryFontThemeFile(name: String = TEST_THEME_NAME, extraEntries: List<Pair<String, ByteArray>> = emptyList()): ByteArray =
        createThemeFile(
            name = name,
            snapshot = ThemeSnapshot(fontId = TEST_IMPORTED_FONT_ID),
            fonts = listOf(TEST_IMPORTED_FONT_ID to TEST_FONT_BYTES),
            extraEntries = extraEntries
        )

    /** Runs [testBody] while a preview is blocked in a provider that ignores interruption. */
    private fun stalledPreviewTest(testBody: suspend StalledPreview.() -> Unit) = databaseTest {
        val inputStream: BlockedInputStream = BlockedInputStream(bytes = createThemeFile(name = "First"))
        every { mockContentResolver.openInputStream(STALLED_URI) } returns inputStream
        stubThemeFile(bytes = createThemeFile(name = SECOND_THEME_NAME))
        inputStream.useWithReadScope { readScope: CoroutineScope ->
            val repository: IThemeImportRepositoryImpl = createSetup(scope = readScope, dispatcher = Dispatchers.IO)
            val preview: Deferred<ThemeImportPreviewResult> = backgroundScope.async(Dispatchers.IO) {
                repository.previewTheme(uri = STALLED_URI)
            }
            inputStream.awaitBlockedRead()
            withContext(Dispatchers.Default) {
                withTimeout(STALLED_TEST_TIMEOUT) {
                    StalledPreview(repository = repository, preview = preview, readScope = readScope, stream = inputStream).testBody()
                }
            }
        }
    }

    private fun themeReadFiles(): List<File> = context.cacheDir.listFiles().orEmpty().filter { file: File ->
        file.name.startsWith(THEME_READ_FILE_PREFIX)
    }

    private fun importStagingDirectories(): List<File> = context.cacheDir.listFiles().orEmpty().filter { file ->
        file.name.startsWith(THEME_IMPORT_STAGING_PREFIX)
    }

    private fun createWallpaperThemeFile(
        wallpaperBytes: ByteArray = TEST_WALLPAPER_BYTES,
        includeWallpaperEntry: Boolean = true
    ): ByteArray = createThemeFile(
        extraEntries = if (includeWallpaperEntry) listOf(ThemeFileFormat.WALLPAPER_ENTRY to wallpaperBytes) else emptyList(),
        manifestMutator = { manifest: JSONObject ->
            manifest.put(
                ThemeFileFormat.KEY_WALLPAPER,
                JSONObject().put(ThemeFileFormat.KEY_ENTRY, ThemeFileFormat.WALLPAPER_ENTRY)
            )
        }
    )

    private fun createThemeFile(
        name: String = TEST_THEME_NAME,
        snapshot: ThemeSnapshot = ThemeSnapshot(),
        fonts: List<Pair<FontId, ByteArray>> = emptyList(),
        omittedFonts: List<Pair<String, String>> = emptyList(),
        extraEntries: List<Pair<String, ByteArray>> = emptyList(),
        formatVersion: Any? = ThemeFileFormat.CURRENT_FORMAT_VERSION,
        manifestMutator: ((JSONObject) -> Unit)? = null
    ): ByteArray {
        val manifest: JSONObject = JSONObject()
        if (formatVersion != null) manifest.put(ThemeFileFormat.KEY_FORMAT_VERSION, formatVersion)
        manifest.put(ThemeFileFormat.KEY_CREATED_AT, TEST_THEME_FILE_CREATED_AT.toString())
        manifest.put(ThemeFileFormat.KEY_NAME, name)
        manifest.put(ThemeFileFormat.KEY_THEME, JSONObject(snapshot.toJson()))
        manifest.put(
            ThemeFileFormat.KEY_FONTS,
            JSONArray(
                fonts.map { (fontId, _) ->
                    JSONObject()
                        .put(ThemeFileFormat.KEY_ID, fontId.value)
                        .put(ThemeFileFormat.KEY_ENTRY, ThemeFileFormat.fontEntryName(fontId = fontId))
                }
            )
        )
        manifest.put(
            ThemeFileFormat.KEY_OMITTED_FONTS,
            JSONArray(
                omittedFonts.map { (id, fontName) ->
                    JSONObject()
                        .put(ThemeFileFormat.KEY_ID, id)
                        .put(ThemeFileFormat.KEY_NAME, fontName)
                }
            )
        )
        manifestMutator?.invoke(manifest)
        val entries: List<Pair<String, ByteArray>> = buildList {
            add(TEST_THEME_FILE_MANIFEST_ENTRY to manifest.toString().toByteArray())
            add(TEST_THEME_FILE_ASSETS_ENTRY to ByteArray(0))
            add(TEST_THEME_FILE_FONTS_ENTRY to ByteArray(0))
            fonts.forEach { (fontId, bytes) -> add(themeFileFontEntryName(fontId = fontId) to bytes) }
            addAll(extraEntries)
        }
        return createZip(entries = entries)
    }

    private fun differentValidFontBytes(): ByteArray = TEST_FONT_BYTES.copyOf().also { bytes ->
        bytes[bytes.size - 1] = (bytes[bytes.size - 1].toInt() xor 0xFF).toByte()
    }

    private fun assertNoThemeImportTemporaryFiles() {
        assertEquals(emptyList<File>(), themeReadFiles() + importStagingDirectories())
    }

    private class GatedImportThemeRepository(
        private val delegate: IThemeRepository,
        private val importStarted: CompletableDeferred<Unit>,
        private val releaseImport: CompletableDeferred<Unit>
    ) : IThemeRepository by delegate {
        override suspend fun importTheme(
            name: String,
            snapshot: ThemeSnapshot,
            apply: Boolean,
            wallpaperSource: File?
        ): ThemeImportSaveResult {
            importStarted.complete(Unit)
            releaseImport.await()
            return delegate.importTheme(name = name, snapshot = snapshot, apply = apply, wallpaperSource = wallpaperSource)
        }
    }

    private class CancellingAfterCommitThemeRepository(
        private val delegate: IThemeRepository,
        private val importJob: CompletableDeferred<Job>
    ) : IThemeRepository by delegate {
        override suspend fun importTheme(
            name: String,
            snapshot: ThemeSnapshot,
            apply: Boolean,
            wallpaperSource: File?
        ): ThemeImportSaveResult {
            val result: ThemeImportSaveResult = delegate.importTheme(
                name = name,
                snapshot = snapshot,
                apply = apply,
                wallpaperSource = wallpaperSource
            )
            importJob.await().cancel()
            return result
        }
    }

    private class GatedRefreshFontStore(private val delegate: IImportedFontStore) : IImportedFontStore {
        private var refreshCalls: Int = 0
        val firstRefreshStarted: CompletableDeferred<Unit> = CompletableDeferred()
        val releaseFirstRefresh: CompletableDeferred<Unit> = CompletableDeferred()

        override val importedFonts: StateFlow<List<ImportedFont>?> get() = delegate.importedFonts

        override suspend fun refresh() {
            refreshCalls++
            if (refreshCalls == 1) {
                firstRefreshStarted.complete(Unit)
                releaseFirstRefresh.await()
            }
            delegate.refresh()
        }

        override suspend fun fontFile(fontId: FontId): File? = delegate.fontFile(fontId = fontId)

        override suspend fun write(fileName: String, source: InputStream, maxBytes: Long): FontWriteResult =
            delegate.write(fileName = fileName, source = source, maxBytes = maxBytes)

        override suspend fun deleteFont(fontId: FontId) = delegate.deleteFont(fontId = fontId)
    }

    private class FailingWriteFontStore(private val delegate: IImportedFontStore, private val failOnWrite: Int) : IImportedFontStore {
        var writeCalls: Int = 0
            private set

        override val importedFonts: StateFlow<List<ImportedFont>?> get() = delegate.importedFonts

        override suspend fun refresh() = delegate.refresh()

        override suspend fun fontFile(fontId: FontId): File? = delegate.fontFile(fontId = fontId)

        override suspend fun write(fileName: String, source: InputStream, maxBytes: Long): FontWriteResult {
            writeCalls++
            if (writeCalls == failOnWrite) return FontWriteResult.Failed
            return delegate.write(fileName = fileName, source = source, maxBytes = maxBytes)
        }

        override suspend fun deleteFont(fontId: FontId) = delegate.deleteFont(fontId = fontId)
    }

    private class CancellingAfterWriteFontStore(private val delegate: IImportedFontStore) : IImportedFontStore {
        override val importedFonts: StateFlow<List<ImportedFont>?> get() = delegate.importedFonts

        override suspend fun refresh() = delegate.refresh()

        override suspend fun fontFile(fontId: FontId): File? = delegate.fontFile(fontId = fontId)

        override suspend fun write(fileName: String, source: InputStream, maxBytes: Long): FontWriteResult {
            delegate.write(fileName = fileName, source = source, maxBytes = maxBytes)
            throw CancellationException("The font write was cancelled")
        }

        override suspend fun deleteFont(fontId: FontId) = delegate.deleteFont(fontId = fontId)
    }

    private class PausingThemeRepository(private val delegate: IThemeRepository, private val onImportSaved: () -> Unit) :
        IThemeRepository by delegate {
        override suspend fun importTheme(
            name: String,
            snapshot: ThemeSnapshot,
            apply: Boolean,
            wallpaperSource: File?
        ): ThemeImportSaveResult {
            val result: ThemeImportSaveResult = delegate.importTheme(
                name = name,
                snapshot = snapshot,
                apply = apply,
                wallpaperSource = wallpaperSource
            )
            onImportSaved()
            return result
        }
    }

    private class FailingImportThemeRepository(
        private val delegate: IThemeRepository,
        private val failure: Throwable = IOException("Could not save the Theme")
    ) : IThemeRepository by delegate {
        override suspend fun importTheme(
            name: String,
            snapshot: ThemeSnapshot,
            apply: Boolean,
            wallpaperSource: File?
        ): ThemeImportSaveResult = throw failure
    }

    companion object {
        private val TEST_ICON: Icon = Icon.RailIcon(resId = 1)
    }
}

private class StalledPreview(
    val repository: IThemeImportRepository,
    val preview: Deferred<ThemeImportPreviewResult>,
    private val readScope: CoroutineScope,
    private val stream: BlockedInputStream
) {
    suspend fun releaseStalledRead() = stream.releaseAndJoinReads(readScope = readScope)
}
