package core.data.backup

import android.content.ContentResolver
import android.content.Context
import android.content.ContextWrapper
import android.database.MatrixCursor
import android.database.sqlite.SQLiteDatabase
import android.net.Uri
import android.os.Environment
import android.provider.MediaStore
import core.data.favorites.FavoriteRecord
import core.data.folders.FolderRecord
import core.data.fonts.FONT_TEMP_FILE_SUFFIX
import core.data.fonts.ImportedFontFileName
import core.data.icons.ICON_IMAGES_DIRECTORY
import core.data.prefs.Settings
import core.data.room.APP_DATABASE_MIGRATIONS
import core.data.room.LastKnownAppDatabase
import core.data.testing.InMemoryDatabaseTest
import core.data.testing.TEST_BACKUP_PREVIEW
import core.data.testing.createClockReading
import core.data.testing.createClockSourceMock
import core.data.testing.privateFontDirectory
import core.data.time.IClockSource
import core.data.widgets.WidgetKind
import core.data.widgets.WidgetPlaceRecord
import core.data.widgets.WidgetRecord
import io.mockk.every
import io.mockk.mockk
import io.mockk.verify
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.IOException
import java.time.Instant
import java.time.ZoneId
import java.util.Random
import java.util.zip.ZipEntry
import java.util.zip.ZipInputStream
import java.util.zip.ZipOutputStream
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.TestScope
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.robolectric.RuntimeEnvironment

private const val INPUT_FAVORITE_KEY: String = "com.example.app/.MainActivity_UserHandle{0}"
private const val INPUT_FOLDER_ID: Long = 1L
private const val INPUT_FAVORITE_POSITION: Int = 0
private const val INPUT_WIDGET_PLACE_POSITION: Int = 0
private const val INPUT_WIDGET_PAGE_POSITION: Int = 0
private const val INPUT_ICON_FILE_NAME: String = "custom-icon.png"
private const val INPUT_FONT_FILE_NAME: String = "imported-font.ttf"
private const val INPUT_FONT_TEMP_FILE_NAME: String = INPUT_FONT_FILE_NAME + FONT_TEMP_FILE_SUFFIX
private const val INPUT_ICON_CONTENT: String = "icon"
private const val INPUT_FONT_CONTENT: String = "font"
private const val INPUT_DATABASE_CONTENT: String = "database"
private const val INPUT_REQUESTED_FILE_NAME: String = "rail-backup-2026-12-04-164712.rlb"
private const val INPUT_STORED_FILE_NAME: String = "rail-backup-2026-12-04-164712 (1).rlb"
private const val TEST_SNAPSHOT_FILE_NAME: String = "test-backup-snapshot.db"
private const val INPUT_OVERSIZED_ENTRY_SIZE: Int = 2048
private const val INPUT_TRUNCATED_ENTRY_SIZE: Int = 16 * 1024
private const val INPUT_TRUNCATED_SEED: Long = 1L
private const val INPUT_TOTAL_SIZE_LIMIT_SLACK: Long = 16L
private const val INPUT_MAX_ENTRY_COUNT: Int = 4
private const val LOCAL_FILE_HEADER_SIZE: Int = 30
private val INPUT_RAIL_VERSION_CODE: Long = TEST_BACKUP_PREVIEW.railVersionCode
private val INPUT_CREATED_AT: Instant = TEST_BACKUP_PREVIEW.createdAt
private val INPUT_SETTINGS: Settings = Settings(showRail = false)
private val INPUT_OLDEST_RESTORABLE_SCHEMA_VERSION: Int = APP_DATABASE_MIGRATIONS.minOf { migration -> migration.startVersion }
private val INPUT_TOO_OLD_SCHEMA_VERSION: Int = INPUT_OLDEST_RESTORABLE_SCHEMA_VERSION - 1

@OptIn(ExperimentalCoroutinesApi::class)
class IBackupRepositoryImplTest : InMemoryDatabaseTest() {
    private val mockContentResolver: ContentResolver = mockk(relaxed = true)
    private val context: Context = object : ContextWrapper(RuntimeEnvironment.getApplication()) {
        override fun getContentResolver(): ContentResolver = mockContentResolver
    }
    private val output: ByteArrayOutputStream = ByteArrayOutputStream()
    private val inputDownloadUri: Uri = Uri.parse("content://media/external/downloads/1")
    private val inputBackupUri: Uri = Uri.parse("content://rail.test/backup")

    @Test
    fun `exports the seeded setup and its assets into a Downloads backup`() = databaseTest {
        val expectedSchemaVersion: Int = database.openHelper.readableDatabase.version
        val inputPlaceId: Long = database.getWidgetAreaDao().insertPlace(WidgetPlaceRecord(position = INPUT_WIDGET_PLACE_POSITION))
        database.getWidgetAreaDao().insertWidget(
            WidgetRecord(placeId = inputPlaceId, pagePosition = INPUT_WIDGET_PAGE_POSITION, kind = WidgetKind.HEADER)
        )
        seedFavorite(key = INPUT_FAVORITE_KEY, position = INPUT_FAVORITE_POSITION)
        database.getFolderDao().insert(FolderRecord(id = INPUT_FOLDER_ID))
        writeAsset(
            directory = File(context.filesDir, ICON_IMAGES_DIRECTORY),
            fileName = INPUT_ICON_FILE_NAME,
            content = INPUT_ICON_CONTENT
        )
        writeAsset(directory = privateFontDirectory(context = context), fileName = INPUT_FONT_FILE_NAME, content = INPUT_FONT_CONTENT)
        writeAsset(directory = privateFontDirectory(context = context), fileName = INPUT_FONT_TEMP_FILE_NAME, content = INPUT_FONT_CONTENT)

        val repository: IBackupRepositoryImpl = exportBackup(storedDisplayName = INPUT_STORED_FILE_NAME)

        assertEquals(BackupState.Written(displayName = INPUT_STORED_FILE_NAME), repository.state.value)
        val actualEntries: Map<String, ByteArray> = unzip(bytes = output.toByteArray())
        assertEquals(
            setOf(
                BackupArchive.MANIFEST_ENTRY,
                BackupArchive.DATABASE_ENTRY,
                BackupArchive.ICONS_ENTRY_PREFIX,
                BackupArchive.ICONS_ENTRY_PREFIX + INPUT_ICON_FILE_NAME,
                BackupArchive.FONTS_ENTRY_PREFIX,
                BackupArchive.FONTS_ENTRY_PREFIX + INPUT_FONT_FILE_NAME
            ),
            actualEntries.keys
        )
        assertFalse(actualEntries.keys.any { entry -> entry.contains(LastKnownAppDatabase.DATABASE_NAME) })
        val actualManifest: JSONObject = JSONObject(String(actualEntries.getValue(BackupArchive.MANIFEST_ENTRY), Charsets.UTF_8))
        assertEquals(BackupManifest.CURRENT_FORMAT_VERSION, actualManifest.getInt(BackupManifest.KEY_FORMAT_VERSION))
        assertEquals(INPUT_RAIL_VERSION_CODE, actualManifest.getLong(BackupManifest.KEY_RAIL_VERSION_CODE))
        assertEquals(expectedSchemaVersion, actualManifest.getInt(BackupManifest.KEY_DATABASE_SCHEMA_VERSION))
        assertEquals(INPUT_CREATED_AT.toString(), actualManifest.getString(BackupManifest.KEY_CREATED_AT))
        assertEquals(1, actualManifest.getInt(BackupManifest.KEY_FAVORITES_COUNT))
        assertEquals(1, actualManifest.getInt(BackupManifest.KEY_FOLDERS_COUNT))
        assertEquals(1, actualManifest.getInt(BackupManifest.KEY_WIDGETS_COUNT))
        assertArchivedDatabase(
            bytes = actualEntries.getValue(BackupArchive.DATABASE_ENTRY),
            expectedSchemaVersion = expectedSchemaVersion
        )
        assertEquals(INPUT_ICON_CONTENT, String(actualEntries.getValue(BackupArchive.ICONS_ENTRY_PREFIX + INPUT_ICON_FILE_NAME)))
        assertEquals(INPUT_FONT_CONTENT, String(actualEntries.getValue(BackupArchive.FONTS_ENTRY_PREFIX + INPUT_FONT_FILE_NAME)))
        verify {
            mockContentResolver.insert(
                MediaStore.Downloads.EXTERNAL_CONTENT_URI,
                match { values ->
                    values.getAsString(MediaStore.Downloads.DISPLAY_NAME) == INPUT_REQUESTED_FILE_NAME &&
                        values.getAsString(MediaStore.Downloads.RELATIVE_PATH) == Environment.DIRECTORY_DOWNLOADS &&
                        values.getAsInteger(MediaStore.Downloads.IS_PENDING) == 1
                }
            )
        }
        verify {
            mockContentResolver.update(
                inputDownloadUri,
                match { values ->
                    values.getAsInteger(MediaStore.Downloads.IS_PENDING) == 0
                },
                null,
                null
            )
        }
    }

    @Test
    fun `ignores a second backup request while one is running`() = databaseTest {
        stubDownloadsEntry()
        stubStoredDisplayName(name = INPUT_REQUESTED_FILE_NAME)
        val repository: IBackupRepositoryImpl = createRepository()

        repository.createBackup()
        repository.createBackup()
        finishPendingWork()

        verify(exactly = 1) {
            mockContentResolver.insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, any())
        }
    }

    @Test
    fun `reports a failure and removes the Downloads entry when the archive cannot be written`() = databaseTest {
        stubDownloadsEntry()
        every { mockContentResolver.openOutputStream(inputDownloadUri) } throws IOException("No space left")
        every { mockContentResolver.delete(inputDownloadUri, null, null) } throws IOException("Delete failed")
        val repository: IBackupRepositoryImpl = createRepository()

        repository.createBackup()
        finishPendingWork()

        assertEquals(BackupState.Failed, repository.state.value)
        verify { mockContentResolver.delete(inputDownloadUri, null, null) }
    }

    @Test
    fun `reports a failure when Downloads offers no entry`() = databaseTest {
        every { mockContentResolver.insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, any()) } returns null
        val repository: IBackupRepositoryImpl = createRepository()

        repository.createBackup()
        finishPendingWork()

        assertEquals(BackupState.Failed, repository.state.value)
    }

    @Test
    fun `reports a failure when reading the clock throws`() = databaseTest {
        val mockClockSource: IClockSource = mockk()
        every { mockClockSource.now() } throws IllegalStateException("Clock failed")
        val repository: IBackupRepositoryImpl = createRepository(clockSource = mockClockSource)

        repository.createBackup()
        finishPendingWork()

        assertEquals(BackupState.Failed, repository.state.value)
    }

    @Test
    fun `previews a Backup file without changing the stored setup`() = databaseTest {
        seedSetup()
        stubBackupFile(bytes = createBackupArchive())
        val repository: IBackupRepositoryImpl = createRepository()

        val actualResult: BackupPreviewResult = repository.previewBackup(uri = inputBackupUri)

        assertEquals(BackupPreviewResult.Ready(preview = TEST_BACKUP_PREVIEW), actualResult)
        assertSetupUntouched()
    }

    @Test
    fun `previews a Backup file from an older schema`() = databaseTest {
        val olderSchemaVersion: Int = database.openHelper.readableDatabase.version - 1
        stubBackupFile(bytes = createBackupArchive(manifest = createManifest(schemaVersion = olderSchemaVersion).toJson()))
        val repository: IBackupRepositoryImpl = createRepository()

        val actualResult: BackupPreviewResult = repository.previewBackup(uri = inputBackupUri)

        assertEquals(BackupPreviewResult.Ready(preview = TEST_BACKUP_PREVIEW), actualResult)
    }

    @Test
    fun `rejects a Backup file whose schema has no migration to the app's`() = databaseTest {
        assertPreviewRejected(
            bytes = createBackupArchive(manifest = createManifest(schemaVersion = INPUT_TOO_OLD_SCHEMA_VERSION).toJson()),
            expectedRejection = BackupRejection.TOO_OLD_TO_RESTORE
        )
    }

    @Test
    fun `rejects a Backup file whose schema is newer than the app`() = databaseTest {
        val newerSchemaVersion: Int = database.openHelper.readableDatabase.version + 1
        assertPreviewRejected(
            bytes = createBackupArchive(manifest = createManifest(schemaVersion = newerSchemaVersion).toJson()),
            expectedRejection = BackupRejection.MADE_BY_NEWER_RAIL
        )
    }

    @Test
    fun `rejects a Backup file without a Manifest`() = databaseTest {
        assertPreviewRejected(
            bytes = createBackupArchive(manifest = null),
            expectedRejection = BackupRejection.NOT_A_BACKUP
        )
    }

    @Test
    fun `rejects a Backup file with a malformed Manifest`() = databaseTest {
        assertPreviewRejected(
            bytes = createBackupArchive(manifest = """{"format_version":1}"""),
            expectedRejection = BackupRejection.MALFORMED_MANIFEST
        )
    }

    @Test
    fun `rejects a Backup file missing the asset entries a Backup file always holds`() = databaseTest {
        assertPreviewRejected(
            bytes = createBackupArchive(includeAssetDirectories = false),
            expectedRejection = BackupRejection.TRUNCATED
        )
    }

    @Test
    fun `rejects a Backup file cut on an entry boundary`() = databaseTest {
        val complete: ByteArray = createBackupArchive()
        assertPreviewRejected(
            bytes = complete.copyOf(complete.indexOfEntryName(BackupArchive.FONTS_ENTRY_PREFIX) - LOCAL_FILE_HEADER_SIZE),
            expectedRejection = BackupRejection.TRUNCATED
        )
    }

    @Test
    fun `rejects a Backup file whose entry escapes the archive`() = databaseTest {
        assertPreviewRejected(
            bytes = createBackupArchive(extraEntries = listOf("../escape.txt" to INPUT_ICON_CONTENT.toByteArray())),
            expectedRejection = BackupRejection.UNSAFE_PATH
        )
    }

    @Test
    fun `rejects a Backup file with an entry whose actual size exceeds the cap`() = databaseTest {
        // ZipOutputStream streams every entry with no declared size, so only the actual bytes can trip the cap.
        assertPreviewRejected(
            bytes = createBackupArchive(extraEntries = listOf("icons/big.png" to ByteArray(INPUT_OVERSIZED_ENTRY_SIZE))),
            expectedRejection = BackupRejection.ENTRY_TOO_LARGE,
            maxEntrySizeBytes = INPUT_OVERSIZED_ENTRY_SIZE / 2L
        )
    }

    @Test
    fun `rejects a Backup file whose entries exceed the total size Rail reads`() = databaseTest {
        val manifest: String = createManifest().toJson()
        val databaseContent: ByteArray = ByteArray(INPUT_OVERSIZED_ENTRY_SIZE)
        val totalSizeLimit: Long = manifest.toByteArray(Charsets.UTF_8).size + databaseContent.size + INPUT_TOTAL_SIZE_LIMIT_SLACK
        assertPreviewRejected(
            bytes = createBackupArchive(
                manifest = manifest,
                databaseContent = databaseContent,
                extraEntries = listOf("icons/big.png" to ByteArray(INPUT_OVERSIZED_ENTRY_SIZE))
            ),
            expectedRejection = BackupRejection.TOO_LARGE,
            maxTotalSizeBytes = totalSizeLimit
        )
    }

    @Test
    fun `rejects a Backup file with more entries than Rail reads`() = databaseTest {
        assertPreviewRejected(
            bytes = createBackupArchive(extraEntries = listOf("icons/extra.png" to ByteArray(0))),
            expectedRejection = BackupRejection.TOO_LARGE,
            maxEntryCount = INPUT_MAX_ENTRY_COUNT
        )
    }

    @Test
    fun `rejects a truncated Backup file`() = databaseTest {
        val truncatedContent: ByteArray = ByteArray(INPUT_TRUNCATED_ENTRY_SIZE).also { bytes ->
            Random(INPUT_TRUNCATED_SEED).nextBytes(bytes)
        }
        val complete: ByteArray = createBackupArchive(databaseContent = truncatedContent)
        assertPreviewRejected(
            bytes = complete.copyOf(complete.size / 2),
            expectedRejection = BackupRejection.TRUNCATED
        )
    }

    @Test
    fun `rejects a foreign file`() = databaseTest {
        assertPreviewRejected(
            bytes = "This is not a Backup file".toByteArray(),
            expectedRejection = BackupRejection.NOT_A_BACKUP
        )
    }

    @Test
    fun `previews an exported Backup file holding a font whose name has a colon`() = databaseTest {
        val inputFontFileName: String = ImportedFontFileName.generate(
            baseName = ImportedFontFileName.sanitize(baseName = "Roboto:Regular"),
            extension = "ttf"
        )
        assertTrue(inputFontFileName.contains(':'))
        writeAsset(directory = privateFontDirectory(context = context), fileName = inputFontFileName, content = INPUT_FONT_CONTENT)
        val repository: IBackupRepositoryImpl = exportBackup(storedDisplayName = INPUT_REQUESTED_FILE_NAME)
        stubBackupFile(bytes = output.toByteArray())

        val actualResult: BackupPreviewResult = repository.previewBackup(uri = inputBackupUri)

        assertEquals(
            BackupPreviewResult.Ready(
                preview = BackupPreview(
                    createdAt = INPUT_CREATED_AT,
                    railVersionCode = INPUT_RAIL_VERSION_CODE,
                    counts = BackupCounts(favorites = 0, folders = 0, widgets = 0)
                )
            ),
            actualResult
        )
    }

    private fun stubDownloadsEntry() {
        every { mockContentResolver.insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, any()) } returns inputDownloadUri
        every { mockContentResolver.openOutputStream(inputDownloadUri) } returns output
        every { mockContentResolver.update(inputDownloadUri, any(), any(), any()) } returns 1
    }

    private fun stubStoredDisplayName(name: String) {
        every { mockContentResolver.query(inputDownloadUri, any(), any(), any(), any()) } returns MatrixCursor(
            arrayOf(MediaStore.Downloads.DISPLAY_NAME)
        ).apply { addRow(arrayOf(name)) }
    }

    private fun stubBackupFile(bytes: ByteArray) {
        every { mockContentResolver.openInputStream(inputBackupUri) } returns ByteArrayInputStream(bytes)
    }

    /** Writes a Backup file through [stubDownloadsEntry] under [storedDisplayName] and returns the repository that wrote it. */
    private fun TestScope.exportBackup(storedDisplayName: String): IBackupRepositoryImpl {
        stubDownloadsEntry()
        stubStoredDisplayName(name = storedDisplayName)
        val repository: IBackupRepositoryImpl = createRepository()
        repository.createBackup()
        finishPendingWork()
        return repository
    }

    private suspend fun TestScope.assertPreviewRejected(
        bytes: ByteArray,
        expectedRejection: BackupRejection,
        maxEntrySizeBytes: Long = BackupArchive.MAX_ENTRY_SIZE_BYTES,
        maxEntryCount: Int = BackupArchive.MAX_ENTRY_COUNT,
        maxTotalSizeBytes: Long = BackupArchive.MAX_TOTAL_SIZE_BYTES
    ) {
        seedSetup()
        stubBackupFile(bytes = bytes)
        val repository: IBackupRepositoryImpl = createRepository(
            maxEntrySizeBytes = maxEntrySizeBytes,
            maxEntryCount = maxEntryCount,
            maxTotalSizeBytes = maxTotalSizeBytes
        )
        val actualResult: BackupPreviewResult = repository.previewBackup(uri = inputBackupUri)
        assertEquals(BackupPreviewResult.Rejected(rejection = expectedRejection), actualResult)
        assertSetupUntouched()
    }

    private suspend fun seedSetup() {
        seedFavorite(key = INPUT_FAVORITE_KEY, position = INPUT_FAVORITE_POSITION)
        database.getFolderDao().insert(FolderRecord(id = INPUT_FOLDER_ID))
        val placeId: Long = database.getWidgetAreaDao().insertPlace(WidgetPlaceRecord(position = INPUT_WIDGET_PLACE_POSITION))
        database.getWidgetAreaDao().insertWidget(
            WidgetRecord(placeId = placeId, pagePosition = INPUT_WIDGET_PAGE_POSITION, kind = WidgetKind.HEADER)
        )
        database.getSettingsDao().upsert(INPUT_SETTINGS)
        writeAsset(directory = File(context.filesDir, ICON_IMAGES_DIRECTORY), fileName = INPUT_ICON_FILE_NAME, content = INPUT_ICON_CONTENT)
        writeAsset(directory = privateFontDirectory(context = context), fileName = INPUT_FONT_FILE_NAME, content = INPUT_FONT_CONTENT)
    }

    private suspend fun assertSetupUntouched() {
        assertEquals(listOf(INPUT_FAVORITE_KEY), favoriteRecords().map { record -> record.key })
        assertEquals(listOf(FolderRecord(id = INPUT_FOLDER_ID)), database.getFolderDao().observeAll().first())
        assertEquals(
            listOf(INPUT_WIDGET_PLACE_POSITION),
            database.getWidgetAreaDao().observePlaces().first().map { place -> place.position }
        )
        assertEquals(
            listOf(WidgetKind.HEADER),
            database.getWidgetAreaDao().observeWidgets().first().map { widget -> widget.kind }
        )
        assertEquals(INPUT_SETTINGS, database.getSettingsDao().getRow())
        assertEquals(
            INPUT_ICON_CONTENT,
            File(File(context.filesDir, ICON_IMAGES_DIRECTORY), INPUT_ICON_FILE_NAME).readText()
        )
        assertEquals(
            INPUT_FONT_CONTENT,
            File(privateFontDirectory(context = context), INPUT_FONT_FILE_NAME).readText()
        )
    }

    private fun createManifest(
        formatVersion: Int = BackupManifest.CURRENT_FORMAT_VERSION,
        schemaVersion: Int = database.openHelper.readableDatabase.version,
        createdAt: Instant = INPUT_CREATED_AT,
        counts: BackupCounts = TEST_BACKUP_PREVIEW.counts
    ): BackupManifest = BackupManifest(
        formatVersion = formatVersion,
        railVersionCode = INPUT_RAIL_VERSION_CODE,
        databaseSchemaVersion = schemaVersion,
        createdAt = createdAt,
        counts = counts
    )

    private fun createBackupArchive(
        manifest: String? = createManifest().toJson(),
        databaseContent: ByteArray = INPUT_DATABASE_CONTENT.toByteArray(Charsets.UTF_8),
        includeAssetDirectories: Boolean = true,
        extraEntries: List<Pair<String, ByteArray>> = emptyList()
    ): ByteArray = createArchive(
        entries = buildList {
            manifest?.let { content -> add(BackupArchive.MANIFEST_ENTRY to content.toByteArray(Charsets.UTF_8)) }
            add(BackupArchive.DATABASE_ENTRY to databaseContent)
            if (includeAssetDirectories) {
                add(BackupArchive.ICONS_ENTRY_PREFIX to ByteArray(0))
                add(BackupArchive.FONTS_ENTRY_PREFIX to ByteArray(0))
            }
            addAll(extraEntries)
        }
    )

    private fun createArchive(entries: List<Pair<String, ByteArray>>): ByteArray {
        val archive: ByteArrayOutputStream = ByteArrayOutputStream()
        ZipOutputStream(archive).use { zip ->
            entries.forEach { (name, content) ->
                zip.putNextEntry(ZipEntry(name))
                zip.write(content)
                zip.closeEntry()
            }
        }
        return archive.toByteArray()
    }

    /** The offset of [entryName]'s local header in this archive, before its entry data. */
    private fun ByteArray.indexOfEntryName(entryName: String): Int =
        toString(Charsets.ISO_8859_1).indexOf(entryName) - LOCAL_FILE_HEADER_SIZE

    private fun TestScope.createRepository(
        clockSource: IClockSource = createClockSourceMock(reading = createClockReading(instant = INPUT_CREATED_AT)),
        maxEntrySizeBytes: Long = BackupArchive.MAX_ENTRY_SIZE_BYTES,
        maxEntryCount: Int = BackupArchive.MAX_ENTRY_COUNT,
        maxTotalSizeBytes: Long = BackupArchive.MAX_TOTAL_SIZE_BYTES
    ): IBackupRepositoryImpl = IBackupRepositoryImpl(
        context = context,
        database = database,
        clockSource = clockSource,
        railVersionCode = INPUT_RAIL_VERSION_CODE,
        scope = backgroundScope,
        dateTimeZone = ZoneId.of("UTC"),
        dispatcher = databaseDispatcher,
        maxEntrySizeBytes = maxEntrySizeBytes,
        maxEntryCount = maxEntryCount,
        maxTotalSizeBytes = maxTotalSizeBytes
    )

    private fun writeAsset(directory: File, fileName: String, content: String) {
        directory.mkdirs()
        File(directory, fileName).writeText(content)
    }

    private fun assertArchivedDatabase(bytes: ByteArray, expectedSchemaVersion: Int) {
        val snapshotFile: File = File(context.cacheDir, TEST_SNAPSHOT_FILE_NAME)
        snapshotFile.writeBytes(bytes)
        val snapshotDatabase: SQLiteDatabase = SQLiteDatabase.openDatabase(snapshotFile.path, null, SQLiteDatabase.OPEN_READONLY)
        try {
            assertEquals(expectedSchemaVersion, snapshotDatabase.version)
            assertEquals(listOf(INPUT_FAVORITE_KEY), snapshotDatabase.keys(tableName = FavoriteRecord.TABLE_NAME))
            assertEquals(1, snapshotDatabase.countRows(tableName = FolderRecord.TABLE_NAME))
            assertEquals(1, snapshotDatabase.countRows(tableName = WidgetRecord.TABLE_NAME))
        } finally {
            snapshotDatabase.close()
            snapshotFile.delete()
        }
    }

    private fun SQLiteDatabase.keys(tableName: String): List<String> = rawQuery("SELECT key FROM $tableName", null).use { cursor ->
        buildList {
            while (cursor.moveToNext()) add(cursor.getString(0))
        }
    }

    private fun unzip(bytes: ByteArray): Map<String, ByteArray> = ZipInputStream(bytes.inputStream()).use { zip ->
        val entries: MutableMap<String, ByteArray> = mutableMapOf()
        while (true) {
            val entry: ZipEntry = zip.nextEntry ?: break
            entries[entry.name] = if (entry.isDirectory) ByteArray(0) else zip.readBytes()
            zip.closeEntry()
        }
        entries
    }
}
