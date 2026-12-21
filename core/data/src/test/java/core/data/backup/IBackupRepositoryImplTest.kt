package core.data.backup

import android.content.ContentResolver
import android.content.Context
import android.database.sqlite.SQLiteDatabase
import android.net.Uri
import android.os.Environment
import android.provider.MediaStore
import androidx.room.RoomDatabase
import androidx.sqlite.db.SupportSQLiteDatabase
import app.cash.turbine.test
import core.data.favorites.FavoriteRecord
import core.data.files.FileShareRequest
import core.data.files.IDownloadsFileWriterImpl
import core.data.files.PRIVATE_FILE_TEMP_SUFFIX
import core.data.files.ZipFormat
import core.data.folders.FolderRecord
import core.data.fonts.ImportedFontFileName
import core.data.icons.model.CustomIcon
import core.data.popups.PopupHiddenShortcut
import core.data.popups.PopupItemRecord
import core.data.popups.PopupSettingsRecord
import core.data.prefs.LaunchableCustomization
import core.data.prefs.LaunchablePackCustomIconRecord
import core.data.prefs.Settings
import core.data.room.APP_DATABASE_MIGRATIONS
import core.data.room.APP_DATABASE_SCHEMA_VERSION
import core.data.room.AppDatabase
import core.data.room.BooleanColumnDefault
import core.data.room.LastKnownAppDatabase
import core.data.room.buildAppDatabase
import core.data.shortcuts.StandaloneShortcutRecord
import core.data.testing.InMemoryDatabaseTest
import core.data.testing.TEST_BACKUP_PREVIEW
import core.data.testing.TEST_CUSTOM_NAME
import core.data.testing.TEST_DOWNLOADS_URI
import core.data.testing.TEST_FAVORITE_KEY
import core.data.testing.TEST_FONT_FILE_NAME
import core.data.testing.TEST_ICON_FILE_NAME
import core.data.testing.TEST_ICON_PACK_PACKAGE
import core.data.testing.TEST_WALLPAPER_STORED_NAME
import core.data.testing.TimberLogRecorder
import core.data.testing.centralDirectoryOffset
import core.data.testing.createAppDatabaseFromSchema
import core.data.testing.createClockReading
import core.data.testing.createClockSourceMock
import core.data.testing.createDownloadsContext
import core.data.testing.createVersionedDatabase
import core.data.testing.createZip
import core.data.testing.privateFontDirectory
import core.data.testing.privateWallpaperDirectory
import core.data.testing.recordDownloadNamesAcrossZones
import core.data.testing.stubDownloadsEntry
import core.data.testing.stubStoredDisplayName
import core.data.testing.unzipEntries
import core.data.testing.withCorruptedEntryData
import core.data.testing.withDeclaredEntryCount
import core.data.testing.withDeclaredEntrySize
import core.data.testing.withRenamedEntry
import core.data.testing.writeAssetFile
import core.data.testing.writeFile
import core.data.themes.ThemeRecord
import core.data.themes.ThemeSnapshot
import core.data.themes.toJson
import core.data.time.IClockSource
import core.data.widgets.PendingAppWidgetRecord
import core.data.widgets.WidgetKind
import core.data.widgets.WidgetPlaceRecord
import core.data.widgets.WidgetRecord
import io.mockk.every
import io.mockk.mockk
import io.mockk.verify
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.FilterInputStream
import java.io.IOException
import java.io.InputStream
import java.io.OutputStream
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.time.Instant
import java.time.ZoneId
import java.util.Random
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.test.TestScope
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

private const val INPUT_FOLDER_ID: Long = 1L
private const val INPUT_FAVORITE_POSITION: Int = 0
private const val INPUT_POPUP_SHORTCUT_POSITION: Int = INPUT_FAVORITE_POSITION + 1
private const val INPUT_WIDGET_PLACE_POSITION: Int = 0
private const val INPUT_WIDGET_PAGE_POSITION: Int = 0
private const val INPUT_FONT_TEMP_FILE_NAME: String = TEST_FONT_FILE_NAME + PRIVATE_FILE_TEMP_SUFFIX
private const val INPUT_ICON_CONTENT: String = "icon"
private const val INPUT_FONT_CONTENT: String = "font"
private const val INPUT_STALE_ICON_CONTENT: String = "stale icon"
private const val INPUT_STALE_FONT_CONTENT: String = "stale font"
private const val INPUT_EXTRA_ICON_FILE_NAME: String = "live-only.png"
private const val INPUT_EXTRA_FONT_FILE_NAME: String = "live-only.ttf"
private const val INPUT_DATABASE_CONTENT: String = "database"
private const val INPUT_LAST_KNOWN_CONTENT: String = "last known apps"
private const val INPUT_POPUP_ITEM_KEY: String = "com.example.shortcut/.Action"
private const val INPUT_STANDALONE_SHORTCUT_KEY: String = "shortcut:com.example.shortcut:action:UserHandle{0}"
private const val INPUT_STANDALONE_SHORTCUT_ADDED_AT: Long = 1L
private const val INPUT_POPUP_SHORTCUT_KEY: String = "shortcut:com.example.popup:action:UserHandle{0}"
private const val INPUT_HIDDEN_SHORTCUT_ID: String = "com.example.shortcut/.Action"
private const val INPUT_WIDGET_PROVIDER: String = "com.example.widget/.Provider"
private const val INPUT_SETTING_ICON_PACK: String = TEST_ICON_PACK_PACKAGE
private const val INPUT_PACK_CUSTOM_ICON_DRAWABLE_NAME: String = "calendar"
private const val INPUT_SECOND_ICON_PACK_PACKAGE: String = "com.example.othericonpack"
private const val INPUT_GALLERY_ICON_FILE_NAME: String = "gallery-icon.png"
private const val INPUT_WIDGET_HEIGHT_DP: Int = 120
private const val INPUT_APP_WIDGET_ID: Int = 9876
private const val INPUT_PROFILE_SERIAL: Long = 0L
private const val INPUT_WIDGET_PLACE_ID: Long = 1L
private const val INPUT_WIDGET_ID: Long = 1L
private const val INPUT_OLD_SCHEMA_DATABASE_NAME: String = "restore-old-schema"

/** v0.1.0-alpha.1, the oldest published release, shipped AppDatabase schema 24. */
private const val INPUT_OLDEST_RELEASE_SCHEMA_VERSION: Int = 24

/** The schema whose per-Icon-pack Custom icon table replaced the pack icon on the customization row. */
private const val INPUT_PER_PACK_CUSTOM_ICON_SCHEMA_VERSION: Int = 52
private val EXPECTED_ZONE_BACKUP_NAMES: List<String> = listOf("rail-backup-2026-12-04-084712.rlb", "rail-backup-2026-12-05-014712.rlb")
private const val INPUT_REQUESTED_FILE_NAME: String = "rail-backup-2026-12-04-164712" + BackupFileFormat.FILE_EXTENSION
private const val INPUT_STORED_FILE_NAME: String = "rail-backup-2026-12-04-164712 (1)" + BackupFileFormat.FILE_EXTENSION
private const val TEST_SNAPSHOT_FILE_NAME: String = "test-backup-snapshot.db"
private const val INPUT_OVERSIZED_ENTRY_SIZE: Int = 2048
private const val INPUT_TRUNCATED_ENTRY_SIZE: Int = 16 * 1024
private const val INPUT_TRUNCATED_SEED: Long = 1L
private const val INPUT_TOTAL_SIZE_LIMIT_SLACK: Long = 16L
private const val INPUT_MAX_ENTRY_COUNT: Int = 4
private const val INPUT_HIGHLY_COMPRESSED_ENTRY_SIZE: Int = 64 * 1024
private const val INPUT_DATABASE_PAGE_SIZE: Int = 4096
private const val INPUT_DATABASE_CHANGE_COUNTER: Int = 1
private const val INPUT_MALFORMED_MANIFEST: String = """{"format_version":1}"""
private val INPUT_RAIL_VERSION_CODE: Long = TEST_BACKUP_PREVIEW.railVersionCode
private val INPUT_CREATED_AT: Instant = TEST_BACKUP_PREVIEW.createdAt
private val INPUT_SETTINGS: Settings = Settings(showRail = false)
private val INPUT_POPUP_ITEMS: List<PopupItemRecord> = listOf(
    PopupItemRecord(ownerKey = TEST_FAVORITE_KEY, itemKey = INPUT_POPUP_ITEM_KEY, position = INPUT_FAVORITE_POSITION),
    PopupItemRecord(ownerKey = TEST_FAVORITE_KEY, itemKey = INPUT_POPUP_SHORTCUT_KEY, position = INPUT_POPUP_SHORTCUT_POSITION)
)
private val INPUT_WIDGET_PLACE: WidgetPlaceRecord = WidgetPlaceRecord(
    id = INPUT_WIDGET_PLACE_ID,
    position = INPUT_WIDGET_PLACE_POSITION,
    heightDp = INPUT_WIDGET_HEIGHT_DP
)
private val INPUT_RESTORED_WIDGET: WidgetRecord = WidgetRecord(
    id = INPUT_WIDGET_ID,
    placeId = INPUT_WIDGET_PLACE_ID,
    pagePosition = INPUT_WIDGET_PAGE_POSITION,
    kind = WidgetKind.APP_WIDGET,
    provider = INPUT_WIDGET_PROVIDER
)
private val INPUT_OLDEST_RESTORABLE_SCHEMA_VERSION: Int = APP_DATABASE_MIGRATIONS.minOf { migration -> migration.startVersion }
private val INPUT_TOO_OLD_SCHEMA_VERSION: Int = INPUT_OLDEST_RESTORABLE_SCHEMA_VERSION - 1

@OptIn(ExperimentalCoroutinesApi::class)
class IBackupRepositoryImplTest : InMemoryDatabaseTest() {
    private val mockContentResolver: ContentResolver = mockk(relaxed = true)
    private val context: Context = createDownloadsContext(contentResolver = mockContentResolver)
    private val output: ByteArrayOutputStream = ByteArrayOutputStream()
    private val inputBackupUri: Uri = Uri.parse("content://rail.test/backup")

    @Test
    fun `exports the seeded setup and its assets into a Downloads backup`() = databaseTest {
        val expectedSchemaVersion: Int = APP_DATABASE_SCHEMA_VERSION
        val inputPlaceId: Long = database.getWidgetAreaDao().insertPlace(WidgetPlaceRecord(position = INPUT_WIDGET_PLACE_POSITION))
        database.getWidgetAreaDao().insertWidget(
            WidgetRecord(placeId = inputPlaceId, pagePosition = INPUT_WIDGET_PAGE_POSITION, kind = WidgetKind.HEADER)
        )
        seedFavorite(key = TEST_FAVORITE_KEY, position = INPUT_FAVORITE_POSITION)
        database.getFolderDao().insert(FolderRecord(id = INPUT_FOLDER_ID))
        writeAssetFile(
            directory = BackupAssetDirectory.ICONS.liveDirectory(context),
            fileName = TEST_ICON_FILE_NAME,
            content = INPUT_ICON_CONTENT
        )
        writeAssetFile(directory = privateFontDirectory(context = context), fileName = TEST_FONT_FILE_NAME, content = INPUT_FONT_CONTENT)
        writeAssetFile(
            directory = privateFontDirectory(context = context),
            fileName = INPUT_FONT_TEMP_FILE_NAME,
            content = INPUT_FONT_CONTENT
        )

        val repository: IBackupRepositoryImpl = exportBackup(storedDisplayName = INPUT_STORED_FILE_NAME)

        assertEquals(BackupState.Written(displayName = INPUT_STORED_FILE_NAME), repository.state.value)
        val actualEntries: Map<String, ByteArray> = unzipEntries(bytes = output.toByteArray())
        assertEquals(
            setOf(
                ZipFormat.MANIFEST_ENTRY,
                BackupFileFormat.DATABASE_ENTRY,
                BackupAssetDirectory.ICONS.entryPrefix,
                BackupAssetDirectory.ICONS.entryPrefix + TEST_ICON_FILE_NAME,
                BackupAssetDirectory.FONTS.entryPrefix,
                BackupAssetDirectory.FONTS.entryPrefix + TEST_FONT_FILE_NAME
            ),
            actualEntries.keys
        )
        assertFalse(actualEntries.keys.any { entry -> entry.contains(LastKnownAppDatabase.DATABASE_NAME) })
        val actualManifest: JSONObject = JSONObject(String(actualEntries.getValue(ZipFormat.MANIFEST_ENTRY), Charsets.UTF_8))
        assertEquals(BackupManifest.CURRENT_FORMAT_VERSION, actualManifest.getInt(BackupManifest.KEY_FORMAT_VERSION))
        assertEquals(INPUT_RAIL_VERSION_CODE, actualManifest.getLong(BackupManifest.KEY_RAIL_VERSION_CODE))
        assertEquals(expectedSchemaVersion, actualManifest.getInt(BackupManifest.KEY_DATABASE_SCHEMA_VERSION))
        assertEquals(INPUT_CREATED_AT.toString(), actualManifest.getString(BackupManifest.KEY_CREATED_AT))
        assertEquals(1, actualManifest.getInt(BackupManifest.KEY_FAVORITES_COUNT))
        assertEquals(1, actualManifest.getInt(BackupManifest.KEY_FOLDERS_COUNT))
        assertEquals(1, actualManifest.getInt(BackupManifest.KEY_WIDGETS_COUNT))
        assertBackupDatabase(
            bytes = actualEntries.getValue(BackupFileFormat.DATABASE_ENTRY),
            expectedSchemaVersion = expectedSchemaVersion
        )
        assertEquals(INPUT_ICON_CONTENT, String(actualEntries.getValue(BackupAssetDirectory.ICONS.entryPrefix + TEST_ICON_FILE_NAME)))
        assertEquals(INPUT_FONT_CONTENT, String(actualEntries.getValue(BackupAssetDirectory.FONTS.entryPrefix + TEST_FONT_FILE_NAME)))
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
                TEST_DOWNLOADS_URI,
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
        mockContentResolver.stubDownloadsEntry(output = output)
        mockContentResolver.stubStoredDisplayName(name = INPUT_REQUESTED_FILE_NAME)
        val repository: IBackupRepositoryImpl = createRepository()

        repository.createBackup()
        repository.createBackup()
        finishPendingWork()

        verify(exactly = 1) {
            mockContentResolver.insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, any())
        }
    }

    @Test
    fun `reports a failure and removes the Downloads entry when the Backup file cannot be written`() = databaseTest {
        mockContentResolver.stubDownloadsEntry(output = output)
        every { mockContentResolver.openOutputStream(TEST_DOWNLOADS_URI) } throws IOException("No space left")
        every { mockContentResolver.delete(TEST_DOWNLOADS_URI, null, null) } throws IOException("Delete failed")
        val repository: IBackupRepositoryImpl = createRepository()

        repository.createBackup()
        finishPendingWork()

        assertEquals(BackupState.Failed, repository.state.value)
        verify { mockContentResolver.delete(TEST_DOWNLOADS_URI, null, null) }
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
    fun `shares the exported Backup file from Downloads`() = databaseTest {
        val repository: IBackupRepositoryImpl = prepareBackup(storedDisplayName = INPUT_STORED_FILE_NAME)

        repository.shareRequests.test {
            repository.shareBackup()
            finishPendingWork()
            assertEquals(FileShareRequest(contentUri = TEST_DOWNLOADS_URI), awaitItem())
        }
        assertEquals(BackupState.Written(displayName = INPUT_STORED_FILE_NAME), repository.state.value)
    }

    @Test
    fun `drops a share request when no UI is listening`() = databaseTest {
        val actualLogRecorder: TimberLogRecorder = TimberLogRecorder()
        lateinit var actualRepository: IBackupRepositoryImpl
        actualLogRecorder.record {
            actualRepository = writeBackup(storedDisplayName = INPUT_STORED_FILE_NAME) { shareBackup() }
        }

        assertEquals(BackupState.Written(displayName = INPUT_STORED_FILE_NAME), actualRepository.state.value)
        actualLogRecorder.assertLogged("Dropped the Backup file's share request")
        assertNoBufferedShareRequest(actualRepository)
    }

    @Test
    fun `does not share a Backup file created without sharing`() = databaseTest {
        val repository: IBackupRepositoryImpl = assertNoShareRequest(storedDisplayName = INPUT_REQUESTED_FILE_NAME) {
            createBackup()
        }

        assertEquals(BackupState.Written(displayName = INPUT_REQUESTED_FILE_NAME), repository.state.value)
    }

    @Test
    fun `shares nothing when the Backup file cannot be written`() = databaseTest {
        val repository: IBackupRepositoryImpl = assertNoShareRequest(
            storedDisplayName = INPUT_REQUESTED_FILE_NAME,
            prepare = {
                every { mockContentResolver.openOutputStream(TEST_DOWNLOADS_URI) } throws IOException("No space left")
            }
        ) { shareBackup() }

        assertEquals(BackupState.Failed, repository.state.value)
    }

    @Test
    fun `reports a Backup file that could not be shared`() = databaseTest {
        val repository: IBackupRepositoryImpl = exportBackup(storedDisplayName = INPUT_REQUESTED_FILE_NAME)

        repository.reportShareFailure()

        assertEquals(BackupState.ShareFailed, repository.state.value)
    }

    @Test
    fun `previews a Backup file without changing the stored setup`() = databaseTest {
        seedSetup()
        stubBackupFile(bytes = createBackupFile())
        val repository: IBackupRepositoryImpl = createRepository()

        val actualResult: BackupPreviewResult = repository.previewBackup(uri = inputBackupUri)

        assertEquals(BackupPreviewResult.Ready(preview = TEST_BACKUP_PREVIEW), actualResult)
        assertStoredSetup()
    }

    @Test
    fun `previews a Backup file from an older schema`() = databaseTest {
        val olderSchemaVersion: Int = APP_DATABASE_SCHEMA_VERSION - 1
        stubBackupFile(bytes = createBackupFile(manifest = createManifest(schemaVersion = olderSchemaVersion).toJson()))
        val repository: IBackupRepositoryImpl = createRepository()

        val actualResult: BackupPreviewResult = repository.previewBackup(uri = inputBackupUri)

        assertEquals(BackupPreviewResult.Ready(preview = TEST_BACKUP_PREVIEW), actualResult)
    }

    @Test
    fun `rejects a Backup file whose schema has no migration to the app's`() = databaseTest {
        assertRejected(
            bytes = createBackupFile(manifest = createManifest(schemaVersion = INPUT_TOO_OLD_SCHEMA_VERSION).toJson()),
            expectedRejection = BackupRejection.TOO_OLD_TO_RESTORE
        )
    }

    @Test
    fun `rejects a Backup file whose schema is newer than the app`() = databaseTest {
        val newerSchemaVersion: Int = APP_DATABASE_SCHEMA_VERSION + 1
        assertRejected(
            bytes = createBackupFile(manifest = createManifest(schemaVersion = newerSchemaVersion).toJson()),
            expectedRejection = BackupRejection.MADE_BY_NEWER_RAIL
        )
    }

    @Test
    fun `rejects a Backup file without a Manifest`() = databaseTest {
        assertRejected(
            bytes = createBackupFile(manifest = null),
            expectedRejection = BackupRejection.NOT_A_BACKUP
        )
    }

    @Test
    fun `rejects a Backup file with a malformed Manifest`() = databaseTest {
        assertRejected(
            bytes = createBackupFile(manifest = INPUT_MALFORMED_MANIFEST),
            expectedRejection = BackupRejection.MALFORMED_MANIFEST
        )
    }

    @Test
    fun `rejects a Backup file missing the asset entries a Backup file always holds`() = databaseTest {
        assertRejected(
            bytes = createBackupFile(includeAssetDirectories = false),
            expectedRejection = BackupRejection.TRUNCATED
        )
    }

    @Test
    fun `rejects a Backup file cut on an entry boundary`() = databaseTest {
        assertRejected(bytes = createBackupFileCutAtCentralDirectory(), expectedRejection = BackupRejection.TRUNCATED)
    }

    @Test
    fun `rejects a Backup file without a valid central directory`() = databaseTest {
        val complete: ByteArray = createBackupFile()
        val inputCorrupted: ByteArray = complete.copyOf()
        inputCorrupted[inputCorrupted.size - ZipFormat.END_OF_CENTRAL_DIRECTORY_SIZE] = 0
        assertRejected(bytes = inputCorrupted, expectedRejection = BackupRejection.TRUNCATED)
    }

    @Test
    fun `rejects a highly compressed Backup file before writing it to staging`() = databaseTest {
        assertRejectedBeforeStaging(
            bytes = createBackupFile(
                extraEntries = listOf(BackupAssetDirectory.ICONS.entryPrefix + "bomb.png" to ByteArray(INPUT_HIGHLY_COMPRESSED_ENTRY_SIZE))
            )
        )
    }

    @Test
    fun `rejects a highly compressed database entry before writing it to staging`() = databaseTest {
        assertRejectedBeforeStaging(bytes = createBackupFile(databaseContent = ByteArray(INPUT_HIGHLY_COMPRESSED_ENTRY_SIZE)))
    }

    @Test
    fun `stops staging a database entry at the page count its SQLite header declares`() = databaseTest {
        val staging: RestoreStaging = createSwapper().createStaging()
        try {
            val actualRead: BackupFileRead = createBackupFileReader().read(
                input = ByteArrayInputStream(
                    createBackupFile(
                        databaseContent = createDatabaseContent(pageCount = 1, contentSize = INPUT_HIGHLY_COMPRESSED_ENTRY_SIZE)
                    )
                ),
                extractor = staging.extractor()
            )

            assertEquals(BackupFileRead.Rejected(rejection = BackupRejection.ENTRY_TOO_LARGE), actualRead)
            assertTrue(stagedBytes() <= INPUT_DATABASE_PAGE_SIZE)
        } finally {
            staging.delete()
        }
    }

    @Test
    fun `removes the staging root when a staged sidecar cannot be deleted`() = databaseTest {
        val staging: RestoreStaging = createSwapper().createStaging()
        writeFile(file = staging.databaseFile, content = INPUT_DATABASE_CONTENT)
        val inputBlockingSidecar: File = createBlockingSidecar(databaseFile = staging.databaseFile)

        staging.delete()

        assertTrue(inputBlockingSidecar.exists())
        assertFalse(staging.databaseFile.exists())
        assertFalse(BackupRestoreFiles.stagingRoot(context).exists())
        inputBlockingSidecar.deleteRecursively()
    }

    @Test
    fun `reads an exported database copy of an empty setup`() = databaseTest {
        assertExportedDatabaseReads()
    }

    @Test
    fun `reads an exported database copy of a seeded setup`() = databaseTest {
        seedRestoredSetup()

        assertExportedDatabaseReads()
    }

    @Test
    fun `rejects a Backup file that declares more entries than Rail reads`() = databaseTest {
        assertRejected(
            bytes = createBackupFile().withDeclaredEntryCount(entryCount = INPUT_MAX_ENTRY_COUNT + 1),
            expectedRejection = BackupRejection.TOO_LARGE,
            maxEntryCount = INPUT_MAX_ENTRY_COUNT
        )
    }

    @Test
    fun `rejects a Backup file with a duplicate entry`() = databaseTest {
        assertRejected(
            bytes = createBackupFile(
                extraEntries = listOf(
                    BackupAssetDirectory.ICONS.entryPrefix + "first.png" to INPUT_ICON_CONTENT.toByteArray(),
                    BackupAssetDirectory.ICONS.entryPrefix + "other.png" to INPUT_ICON_CONTENT.toByteArray()
                )
            ).withRenamedEntry(
                entryName = BackupAssetDirectory.ICONS.entryPrefix + "other.png",
                newName = BackupAssetDirectory.ICONS.entryPrefix + "first.png"
            ),
            expectedRejection = BackupRejection.NOT_A_BACKUP
        )
    }

    @Test
    fun `rejects a Backup file with an entry at an absolute path`() = databaseTest {
        assertRejected(
            bytes = createBackupFile(extraEntries = listOf("/escape.txt" to INPUT_ICON_CONTENT.toByteArray())),
            expectedRejection = BackupRejection.UNSAFE_PATH
        )
    }

    @Test
    fun `rejects a Backup file with an entry holding a backslash`() = databaseTest {
        assertRejected(
            bytes = createBackupFile(extraEntries = listOf("icons\\escape.png" to INPUT_ICON_CONTENT.toByteArray())),
            expectedRejection = BackupRejection.UNSAFE_PATH
        )
    }

    @Test
    fun `rejects a Backup file with an entry holding a drive letter`() = databaseTest {
        assertRejected(
            bytes = createBackupFile(extraEntries = listOf("C:/escape.txt" to INPUT_ICON_CONTENT.toByteArray())),
            expectedRejection = BackupRejection.UNSAFE_PATH
        )
    }

    @Test
    fun `rejects a Backup file with an entry holding a control character`() = databaseTest {
        assertRejected(
            bytes = createBackupFile(
                extraEntries = listOf(BackupAssetDirectory.ICONS.entryPrefix + "\u0000.png" to INPUT_ICON_CONTENT.toByteArray())
            ),
            expectedRejection = BackupRejection.UNSAFE_PATH
        )
    }

    @Test
    fun `rejects a Backup file whose entry holds more than it declares`() = databaseTest {
        // The preview extracts nothing, so only the Restore can see the entry's real size.
        assertRejected(
            bytes = createBackupFile().withDeclaredEntrySize(entryName = BackupFileFormat.DATABASE_ENTRY, declaredSize = 4),
            expectedRejection = BackupRejection.ENTRY_TOO_LARGE,
            expectedPreview = BackupPreviewResult.Ready(preview = TEST_BACKUP_PREVIEW)
        )
    }

    @Test
    fun `rejects a Backup file whose entry holds less than it declares`() = databaseTest {
        // The preview extracts nothing, so only the Restore can see the entry's real size.
        assertRejected(
            bytes = createBackupFile().withDeclaredEntrySize(entryName = BackupFileFormat.DATABASE_ENTRY, declaredSize = 100),
            expectedRejection = BackupRejection.TRUNCATED,
            expectedPreview = BackupPreviewResult.Ready(preview = TEST_BACKUP_PREVIEW)
        )
    }

    @Test
    fun `rejects a Backup file whose Manifest holds less than it declares`() = databaseTest {
        assertRejected(
            bytes = createBackupFile().withDeclaredEntrySize(entryName = ZipFormat.MANIFEST_ENTRY, declaredSize = 4096),
            expectedRejection = BackupRejection.TRUNCATED
        )
    }

    @Test
    fun `removes a stale Backup read file before reading`() = databaseTest {
        val staleFile: File = File(context.cacheDir, BACKUP_READ_FILE_PREFIX + "stale")
        staleFile.writeText(INPUT_DATABASE_CONTENT)
        stubBackupFile(bytes = createBackupFile())
        val repository: IBackupRepositoryImpl = createRepository()

        repository.previewBackup(uri = inputBackupUri)

        assertFalse(staleFile.exists())
    }

    @Test
    fun `rejects a Backup file whose bytes cannot be read`() = databaseTest {
        val reader: IBackupFileReader = createBackupFileReader()
        val logRecorder: TimberLogRecorder = TimberLogRecorder()
        lateinit var actualBeforeAnyByte: BackupFileRead
        lateinit var actualAfterSomeBytes: BackupFileRead

        logRecorder.record {
            actualBeforeAnyByte = reader.read(input = failingInputStream(successfulReads = 0), extractor = null)
            actualAfterSomeBytes = reader.read(input = failingInputStream(successfulReads = 1), extractor = null)
        }

        assertEquals(BackupFileRead.Rejected(rejection = BackupRejection.NOT_A_BACKUP), actualBeforeAnyByte)
        assertEquals(BackupFileRead.Rejected(rejection = BackupRejection.TRUNCATED), actualAfterSomeBytes)
        logRecorder.assertLogged("Could not spool the Backup file")
        logRecorder.assertLogged("Read failed")
    }

    @Test
    fun `logs a Backup file that cannot be opened with its exception`() = databaseTest {
        val reader: IBackupFileReader = createBackupFileReader()
        val logRecorder: TimberLogRecorder = TimberLogRecorder()
        val brokenCentralDirectory: ByteArray = createBackupFile().also { bytes ->
            bytes[bytes.centralDirectoryOffset()] = 0
        }

        logRecorder.record { reader.read(input = ByteArrayInputStream(brokenCentralDirectory), extractor = null) }

        logRecorder.assertLogged("Could not open the Backup file")
        logRecorder.assertLogged("ZipException")
    }

    @Test
    fun `propagates a read failure while reading the database header`() = databaseTest {
        val inputFile: ByteArray = createBackupFile().withCorruptedEntryData(entryName = BackupFileFormat.DATABASE_ENTRY)
        val mockExtractor: BackupEntryExtractor = BackupEntryExtractor { ByteArrayOutputStream() }

        val actualException: Throwable? = runCatching {
            createBackupFileReader().read(input = ByteArrayInputStream(inputFile), extractor = mockExtractor)
        }.exceptionOrNull()

        assertTrue(actualException is IOException)
    }

    @Test
    fun `propagates a failure writing the staged entries`() = databaseTest {
        val mockOutput: OutputStream = object : OutputStream() {
            override fun write(b: Int): Unit = throw IOException("Disk full")
        }

        val actualException: Throwable? = runCatching {
            createBackupFileReader().read(
                input = ByteArrayInputStream(createBackupFile()),
                extractor = BackupEntryExtractor { mockOutput }
            )
        }.exceptionOrNull()

        assertTrue(actualException is IOException)
    }

    @Test
    fun `rejects a foreign file after reading only its first bytes`() = databaseTest {
        val inputFile: InputStream = "This is not a Backup file".toByteArray().inputStream()
        var totalRead: Int = 0
        val input: InputStream = object : InputStream() {
            override fun read(): Int = inputFile.read()

            override fun read(buffer: ByteArray, offset: Int, length: Int): Int {
                val count: Int = inputFile.read(buffer, offset, length)
                if (count > 0) totalRead += count
                return count
            }
        }

        val actualRead: BackupFileRead = createBackupFileReader().read(input = input, extractor = null)

        assertEquals(BackupFileRead.Rejected(rejection = BackupRejection.NOT_A_BACKUP), actualRead)
        assertEquals(ZipFormat.SIGNATURE_SIZE, totalRead)
    }

    @Test
    fun `rejects a Backup file whose entry escapes it`() = databaseTest {
        assertRejected(
            bytes = createBackupFile(extraEntries = listOf("../escape.txt" to INPUT_ICON_CONTENT.toByteArray())),
            expectedRejection = BackupRejection.UNSAFE_PATH
        )
    }

    @Test
    fun `rejects a Backup file with an entry larger than the cap`() = databaseTest {
        assertRejected(
            bytes = createBackupFile(
                extraEntries = listOf(
                    BackupAssetDirectory.ICONS.entryPrefix + "big.png" to ByteArray(INPUT_OVERSIZED_ENTRY_SIZE)
                )
            ),
            expectedRejection = BackupRejection.ENTRY_TOO_LARGE,
            maxEntrySizeBytes = INPUT_OVERSIZED_ENTRY_SIZE / 2L
        )
    }

    @Test
    fun `rejects a Backup file whose entries exceed the total size Rail reads`() = databaseTest {
        val manifest: String = createManifest().toJson()
        val databaseContent: ByteArray = ByteArray(INPUT_OVERSIZED_ENTRY_SIZE)
        val totalSizeLimit: Long = manifest.toByteArray(Charsets.UTF_8).size + databaseContent.size + INPUT_TOTAL_SIZE_LIMIT_SLACK
        assertRejected(
            bytes = createBackupFile(
                manifest = manifest,
                databaseContent = databaseContent,
                extraEntries = listOf(BackupAssetDirectory.ICONS.entryPrefix + "big.png" to ByteArray(INPUT_OVERSIZED_ENTRY_SIZE))
            ),
            expectedRejection = BackupRejection.TOO_LARGE,
            maxTotalSizeBytes = totalSizeLimit
        )
    }

    @Test
    fun `rejects a Backup file with more entries than Rail reads`() = databaseTest {
        assertRejected(
            bytes = createBackupFile(extraEntries = listOf(BackupAssetDirectory.ICONS.entryPrefix + "extra.png" to ByteArray(0))),
            expectedRejection = BackupRejection.TOO_LARGE,
            maxEntryCount = INPUT_MAX_ENTRY_COUNT
        )
    }

    @Test
    fun `rejects a truncated Backup file`() = databaseTest {
        val truncatedContent: ByteArray = ByteArray(INPUT_TRUNCATED_ENTRY_SIZE).also { bytes ->
            Random(INPUT_TRUNCATED_SEED).nextBytes(bytes)
        }
        val complete: ByteArray = createBackupFile(databaseContent = truncatedContent)
        assertRejected(
            bytes = complete.copyOf(complete.size / 2),
            expectedRejection = BackupRejection.TRUNCATED
        )
    }

    @Test
    fun `rejects a foreign file`() = databaseTest {
        assertRejected(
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
        writeAssetFile(directory = privateFontDirectory(context = context), fileName = inputFontFileName, content = INPUT_FONT_CONTENT)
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

    @Test
    fun `restores the exported setup and replaces its assets`() = databaseTest {
        seedRestoredSetup()
        val repository: IBackupRepositoryImpl = exportBackup(storedDisplayName = INPUT_REQUESTED_FILE_NAME)
        val inputBackupFile: ByteArray = output.toByteArray()
        wipeLiveDatabase()
        val liveDatabase: AppDatabase = openLiveDatabase()
        ageLiveAssets()
        val inputLastKnownFile: File = seedLastKnownAppList()
        stubBackupFile(bytes = inputBackupFile)
        val actualRepository: IBackupRepositoryImpl = createRepository(
            restoreSwapper = createSwapper(database = liveDatabase)
        )

        actualRepository.restoreBackup(uri = inputBackupUri)
        finishPendingWork()

        assertEquals(BackupRestoreState.Restored, actualRepository.restoreState.value)
        val actualRestoredDatabase: AppDatabase = openRestoredDatabase()
        try {
            assertStoredSetup(
                storedDatabase = actualRestoredDatabase,
                expectedPlaces = listOf(
                    WidgetPlaceRecord(
                        id = INPUT_WIDGET_PLACE_ID,
                        position = INPUT_WIDGET_PLACE_POSITION,
                        heightDp = INPUT_WIDGET_HEIGHT_DP
                    )
                ),
                expectedWidgets = listOf(
                    WidgetRecord(
                        id = INPUT_WIDGET_ID,
                        placeId = INPUT_WIDGET_PLACE_ID,
                        pagePosition = INPUT_WIDGET_PAGE_POSITION,
                        kind = WidgetKind.APP_WIDGET,
                        appWidgetId = null,
                        provider = INPUT_WIDGET_PROVIDER,
                        profileSerial = INPUT_PROFILE_SERIAL
                    )
                ),
                expectedSettings = INPUT_SETTINGS.copy(onboardingCompleted = true)
            )
            assertEquals(
                listOf(LaunchableCustomization(key = TEST_FAVORITE_KEY, name = TEST_CUSTOM_NAME)),
                actualRestoredDatabase.getLaunchableCustomizationDao().getAll()
            )
            actualRestoredDatabase.assertRestoredPopupRows()
            assertTrue(actualRestoredDatabase.getPendingAppWidgetDao().getIds().isEmpty())
        } finally {
            actualRestoredDatabase.close()
            context.deleteDatabase(AppDatabase.DATABASE_NAME)
        }
        assertEquals(INPUT_LAST_KNOWN_CONTENT, inputLastKnownFile.readText())
        inputLastKnownFile.delete()
        assertFalse(File(BackupAssetDirectory.ICONS.liveDirectory(context), INPUT_EXTRA_ICON_FILE_NAME).exists())
        assertFalse(File(privateFontDirectory(context = context), INPUT_EXTRA_FONT_FILE_NAME).exists())
        assertFalse(File(privateFontDirectory(context = context), INPUT_FONT_TEMP_FILE_NAME).exists())
    }

    @Test
    fun `clears restored Theme wallpaper references and removes wallpaper files because Backup files carry none`() = databaseTest {
        seedRestoredSetup()
        database.getThemeDao().insert(
            record = ThemeRecord(
                name = "Work",
                snapshot = ThemeSnapshot().toJson(),
                wallpaperFileName = TEST_WALLPAPER_STORED_NAME
            )
        )
        val repository: IBackupRepositoryImpl = exportBackup(storedDisplayName = INPUT_REQUESTED_FILE_NAME)
        val inputBackupFile: ByteArray = output.toByteArray()
        wipeLiveDatabase()
        val liveDatabase: AppDatabase = openLiveDatabase()
        val inputWallpaperDirectory: File = privateWallpaperDirectory(context = context).apply { mkdirs() }
        val inputWallpaperFile: File = File(inputWallpaperDirectory, TEST_WALLPAPER_STORED_NAME).apply { writeBytes(byteArrayOf(1, 2, 3)) }
        stubBackupFile(bytes = inputBackupFile)
        val actualRepository: IBackupRepositoryImpl = createRepository(
            restoreSwapper = createSwapper(database = liveDatabase)
        )

        actualRepository.restoreBackup(uri = inputBackupUri)
        finishPendingWork()

        assertEquals(BackupRestoreState.Restored, actualRepository.restoreState.value)
        val actualRestoredDatabase: AppDatabase = openRestoredDatabase()
        try {
            val actualTheme: ThemeRecord = actualRestoredDatabase.getThemeDao().getAll().single()
            assertEquals("Work", actualTheme.name)
            assertNull(actualTheme.wallpaperFileName)
        } finally {
            actualRestoredDatabase.close()
            context.deleteDatabase(AppDatabase.DATABASE_NAME)
        }
        assertFalse(inputWallpaperFile.exists())
    }

    @Test
    fun `round-trips per-pack Custom icons and a gallery icon through a Backup file`() = databaseTest {
        seedRestoredSetup()
        database.getLaunchableCustomizationDao().setIcon(
            key = TEST_FAVORITE_KEY,
            icon = CustomIcon.Image(fileName = INPUT_GALLERY_ICON_FILE_NAME)
        )
        seedPackCustomIcon(
            key = TEST_FAVORITE_KEY,
            iconPack = INPUT_SETTING_ICON_PACK,
            icon = CustomIcon.PackDrawable(
                packPackageName = INPUT_SETTING_ICON_PACK,
                drawableName = INPUT_PACK_CUSTOM_ICON_DRAWABLE_NAME
            )
        )
        seedPackCustomIcon(
            key = TEST_FAVORITE_KEY,
            iconPack = INPUT_SECOND_ICON_PACK_PACKAGE,
            icon = CustomIcon.PackDrawable(
                packPackageName = INPUT_SECOND_ICON_PACK_PACKAGE,
                drawableName = INPUT_PACK_CUSTOM_ICON_DRAWABLE_NAME
            )
        )
        writeAssetFile(
            directory = BackupAssetDirectory.ICONS.liveDirectory(context),
            fileName = INPUT_GALLERY_ICON_FILE_NAME,
            content = INPUT_ICON_CONTENT
        )
        exportBackup(storedDisplayName = INPUT_REQUESTED_FILE_NAME)
        val inputBackupFile: ByteArray = output.toByteArray()
        wipeLiveDatabase()
        val liveDatabase: AppDatabase = openLiveDatabase()
        stubBackupFile(bytes = inputBackupFile)
        val actualRepository: IBackupRepositoryImpl = createRepository(
            restoreSwapper = createSwapper(database = liveDatabase)
        )

        actualRepository.restoreBackup(uri = inputBackupUri)
        finishPendingWork()

        assertEquals(BackupRestoreState.Restored, actualRepository.restoreState.value)
        val actualRestoredDatabase: AppDatabase = openRestoredDatabase()
        try {
            assertEquals(
                setOf(
                    LaunchablePackCustomIconRecord(
                        key = TEST_FAVORITE_KEY,
                        iconPack = INPUT_SETTING_ICON_PACK,
                        icon = CustomIcon.PackDrawable(
                            packPackageName = INPUT_SETTING_ICON_PACK,
                            drawableName = INPUT_PACK_CUSTOM_ICON_DRAWABLE_NAME
                        )
                    ),
                    LaunchablePackCustomIconRecord(
                        key = TEST_FAVORITE_KEY,
                        iconPack = INPUT_SECOND_ICON_PACK_PACKAGE,
                        icon = CustomIcon.PackDrawable(
                            packPackageName = INPUT_SECOND_ICON_PACK_PACKAGE,
                            drawableName = INPUT_PACK_CUSTOM_ICON_DRAWABLE_NAME
                        )
                    )
                ),
                actualRestoredDatabase.getLaunchablePackCustomIconDao().getAll().toSet()
            )
            assertEquals(
                listOf(
                    LaunchableCustomization(
                        key = TEST_FAVORITE_KEY,
                        name = TEST_CUSTOM_NAME,
                        icon = CustomIcon.Image(fileName = INPUT_GALLERY_ICON_FILE_NAME)
                    )
                ),
                actualRestoredDatabase.getLaunchableCustomizationDao().getAll()
            )
        } finally {
            actualRestoredDatabase.close()
            context.deleteDatabase(AppDatabase.DATABASE_NAME)
        }
    }

    @Test
    fun `keeps the current setup when a Restore fails after reading the Backup file`() = databaseTest {
        seedSetup()
        stubBackupFile(bytes = createBackupFile(databaseContent = INPUT_DATABASE_CONTENT.toByteArray()))
        val repository: IBackupRepositoryImpl = createRepository()

        repository.restoreBackup(uri = inputBackupUri)
        finishPendingWork()

        assertEquals(BackupRestoreState.Failed, repository.restoreState.value)
        assertStoredSetup()
    }

    @Test
    fun `keeps the current setup when a Restore fails while writing the staged setup`() = databaseTest {
        seedSetup()
        stubBackupFile(
            bytes = createBackupFile(
                extraEntries = listOf(
                    BackupAssetDirectory.ICONS.entryPrefix + "collision" to INPUT_ICON_CONTENT.toByteArray(),
                    BackupAssetDirectory.ICONS.entryPrefix + "collision/child.png" to INPUT_ICON_CONTENT.toByteArray()
                )
            )
        )
        val repository: IBackupRepositoryImpl = createRepository()

        repository.restoreBackup(uri = inputBackupUri)
        finishPendingWork()

        assertEquals(BackupRestoreState.Failed, repository.restoreState.value)
        assertStoredSetup()
        assertFalse(BackupRestoreFiles.stagingRoot(context).exists())
    }

    @Test
    fun `rechecks a Backup file that changed after its preview`() = databaseTest {
        seedSetup()
        stubBackupFile(bytes = createBackupFile())
        val repository: IBackupRepositoryImpl = createRepository()
        assertEquals(BackupPreviewResult.Ready(preview = TEST_BACKUP_PREVIEW), repository.previewBackup(uri = inputBackupUri))
        stubBackupFile(bytes = "This is not a Backup file".toByteArray())

        repository.restoreBackup(uri = inputBackupUri)
        finishPendingWork()

        assertEquals(
            BackupRestoreState.Rejected(rejection = BackupRejection.NOT_A_BACKUP),
            repository.restoreState.value
        )
        assertStoredSetup()
    }

    @Test
    fun `restores a Backup file from the oldest release schema`() = databaseTest {
        restoreOldSchemaBackup(schemaVersion = INPUT_OLDEST_RELEASE_SCHEMA_VERSION) {
            assertOldSchemaRestore(expectedOnboardingCompleted = null)
        }
    }

    @Test
    fun `restores a Backup file from the previous schema and marks onboarding complete`() = databaseTest {
        val previousSchemaVersion: Int = APP_DATABASE_SCHEMA_VERSION - 1

        restoreOldSchemaBackup(schemaVersion = previousSchemaVersion) {
            assertOldSchemaRestore(expectedOnboardingCompleted = true)
        }
    }

    @Test
    fun `swaps the database before the asset directories`() = databaseTest {
        val liveDatabase: AppDatabase = openRestoredDatabase()
        liveDatabase.getFavoriteDao().add(TEST_FAVORITE_KEY)
        val moves: MutableList<Pair<File, File>> = mutableListOf()
        val swapper: IRestoreSetupSwapper = createSwapper(
            database = liveDatabase,
            fileMover = RestoreFileMover { source: File, target: File ->
                moves.add(source to target)
                moveFile(source = source, target = target)
            }
        )
        val staging: RestoreStaging = swapper.createStaging()
        createAppDatabaseFromSchema(context = context, name = STAGING_DATABASE_NAME, version = APP_DATABASE_SCHEMA_VERSION)

        swapper.swapIn(staging = staging, expectedSchemaVersion = APP_DATABASE_SCHEMA_VERSION)

        val liveDatabaseFile: File = BackupRestoreFiles.liveDatabaseFile(context)
        val asideDatabaseFile: File = BackupRestoreFiles.asideDatabaseFile(context)
        val actualDatabaseMoveIndex: Int = moves.indexOfFirst { (source, target) ->
            source == liveDatabaseFile && target == asideDatabaseFile
        }
        val actualFirstAssetMoveIndex: Int = moves.indexOfFirst { (_, target) ->
            BackupAssetDirectory.entries.any { asset -> target == asset.liveDirectory(context) }
        }
        assertTrue(actualDatabaseMoveIndex >= 0)
        assertTrue(actualFirstAssetMoveIndex > actualDatabaseMoveIndex)
        staging.delete()
        context.deleteDatabase(AppDatabase.DATABASE_NAME)
    }

    @Test
    fun `keeps the old database and assets when an asset move fails during the swap`() = databaseTest {
        writeAssetFile(
            directory = BackupAssetDirectory.ICONS.liveDirectory(context),
            fileName = TEST_ICON_FILE_NAME,
            content = INPUT_ICON_CONTENT
        )
        writeAssetFile(
            directory = BackupAssetDirectory.FONTS.liveDirectory(context),
            fileName = TEST_FONT_FILE_NAME,
            content = INPUT_FONT_CONTENT
        )

        restoreBlockedSwap(blockedLiveDirectory = BackupAssetDirectory.ICONS.liveDirectory(context)) {
            assertReopenedFavoriteDatabase()
            assertEquals(INPUT_ICON_CONTENT, File(BackupAssetDirectory.ICONS.liveDirectory(context), TEST_ICON_FILE_NAME).readText())
            assertEquals(INPUT_FONT_CONTENT, File(BackupAssetDirectory.FONTS.liveDirectory(context), TEST_FONT_FILE_NAME).readText())
        }
    }

    @Test
    fun `removes the new asset directories when a swap fails on a device with no assets`() = databaseTest {
        restoreBlockedSwap(blockedLiveDirectory = BackupAssetDirectory.FONTS.liveDirectory(context)) {
            assertNoLiveAssetDirectories(context = context)
            assertReopenedFavoriteDatabase()
        }
    }

    @Test
    fun `a closed App Database refuses DAO work instead of reopening its file`() = databaseTest {
        val liveDatabase: AppDatabase = openRestoredDatabase(journalMode = RoomDatabase.JournalMode.WRITE_AHEAD_LOGGING)
        liveDatabase.getFavoriteDao().add(TEST_FAVORITE_KEY)
        val liveDatabaseFile: File = BackupRestoreFiles.liveDatabaseFile(context)
        assertTrue(databaseWalFile(databaseFile = liveDatabaseFile).exists())
        liveDatabase.close()

        val actualException: Throwable? = runCatching {
            liveDatabase.getFavoriteDao().add(TEST_FAVORITE_KEY)
        }.exceptionOrNull()

        assertNotNull(actualException)
        assertFalse(databaseWalFile(databaseFile = liveDatabaseFile).exists())
        assertReopenedFavoriteDatabase()
    }

    @Test
    fun `refuses to create or restore but still previews once a swap closed the database`() = databaseTest {
        val liveDatabase: AppDatabase = openLiveDatabase()
        liveDatabase.getFavoriteDao().add(TEST_FAVORITE_KEY)
        mockContentResolver.stubDownloadsEntry(output = output)
        mockContentResolver.stubStoredDisplayName(name = INPUT_REQUESTED_FILE_NAME)
        val repository: IBackupRepositoryImpl = createRepository(
            database = liveDatabase,
            restoreSwapper = createSwapper(database = liveDatabase)
        )
        repository.createBackup()
        finishPendingWork()
        stubBackupFile(bytes = output.toByteArray())

        repository.restoreBackup(uri = inputBackupUri)
        finishPendingWork()

        assertEquals(BackupRestoreState.Restored, repository.restoreState.value)
        repository.shareBackup()
        finishPendingWork()
        assertEquals(BackupState.Failed, repository.state.value)
        repository.createBackup()
        finishPendingWork()
        repository.restoreBackup(uri = inputBackupUri)
        finishPendingWork()
        val actualPreview: BackupPreviewResult = repository.previewBackup(uri = inputBackupUri)
        val expectedPreview: BackupPreviewResult = BackupPreviewResult.Ready(
            preview = BackupPreview(
                createdAt = INPUT_CREATED_AT,
                railVersionCode = INPUT_RAIL_VERSION_CODE,
                counts = BackupCounts(favorites = 1, folders = 0, widgets = 0)
            )
        )
        assertEquals(expectedPreview, actualPreview)
        assertEquals(BackupState.Failed, repository.state.value)
        assertEquals(BackupRestoreState.Restored, repository.restoreState.value)
        verify(exactly = 1) { mockContentResolver.insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, any()) }
        context.deleteDatabase(AppDatabase.DATABASE_NAME)
    }

    @Test
    fun `previews a Backup file across a swap without reopening the closed database`() = databaseTest {
        val liveDatabase: AppDatabase = openRestoredDatabase(journalMode = RoomDatabase.JournalMode.WRITE_AHEAD_LOGGING)
        liveDatabase.getFavoriteDao().add(TEST_FAVORITE_KEY)
        // The swap runs inside the file read and blocks the test thread, so its staged database
        // must not dispatch back to the test dispatcher, which would deadlock. Default runs it elsewhere.
        val swapper: IRestoreSetupSwapper = createSwapper(database = liveDatabase, dispatcher = Dispatchers.Default)
        val staging: RestoreStaging = swapper.createStaging()
        createAppDatabaseFromSchema(context = context, name = STAGING_DATABASE_NAME, version = APP_DATABASE_SCHEMA_VERSION)
        val liveDatabaseFile: File = BackupRestoreFiles.liveDatabaseFile(context)
        stubBackupFileSwappingMidRead(
            swapper = swapper,
            staging = staging,
            liveDatabaseFile = liveDatabaseFile,
            bytes = createBackupFile()
        )

        val actualResult: BackupPreviewResult = createRepository(database = liveDatabase).previewBackup(uri = inputBackupUri)

        assertEquals(BackupPreviewResult.Ready(preview = TEST_BACKUP_PREVIEW), actualResult)
        assertFalse(staging.databaseFile.exists())
        assertFalse(liveDatabaseFile.exists())
        staging.delete()
        context.deleteDatabase(AppDatabase.DATABASE_NAME)
    }

    @Test
    fun `keeps the database rows when removing a sidecar fails during the swap`() = databaseTest {
        val liveDatabase: AppDatabase = openRestoredDatabase()
        liveDatabase.getFavoriteDao().add(TEST_FAVORITE_KEY)
        val liveDatabaseFile: File = BackupRestoreFiles.liveDatabaseFile(context)
        val inputBlockingSidecar: File = createBlockingSidecar(databaseFile = liveDatabaseFile)
        val swapper: IRestoreSetupSwapper = createSwapper(database = liveDatabase)
        val staging: RestoreStaging = swapper.createStaging()
        createAppDatabaseFromSchema(
            context = context,
            name = STAGING_DATABASE_NAME,
            version = APP_DATABASE_SCHEMA_VERSION
        )
        writeAssetFile(
            directory = staging.assetDirectories.getValue(BackupAssetDirectory.ICONS),
            fileName = INPUT_EXTRA_ICON_FILE_NAME,
            content = INPUT_STALE_ICON_CONTENT
        )
        writeAssetFile(
            directory = staging.assetDirectories.getValue(BackupAssetDirectory.FONTS),
            fileName = INPUT_EXTRA_FONT_FILE_NAME,
            content = INPUT_STALE_FONT_CONTENT
        )
        writeAssetFile(
            directory = BackupAssetDirectory.ICONS.liveDirectory(context),
            fileName = TEST_ICON_FILE_NAME,
            content = INPUT_ICON_CONTENT
        )
        writeAssetFile(
            directory = BackupAssetDirectory.FONTS.liveDirectory(context),
            fileName = TEST_FONT_FILE_NAME,
            content = INPUT_FONT_CONTENT
        )

        val actualException: Throwable? = runCatching {
            swapper.swapIn(staging = staging, expectedSchemaVersion = APP_DATABASE_SCHEMA_VERSION)
        }.exceptionOrNull()

        assertTrue(actualException is RestoreSwapException)
        assertFalse(BackupRestoreFiles.journalFile(context).exists())
        inputBlockingSidecar.deleteRecursively()
        assertReopenedFavoriteDatabase()
        assertEquals(INPUT_ICON_CONTENT, File(BackupAssetDirectory.ICONS.liveDirectory(context), TEST_ICON_FILE_NAME).readText())
        assertEquals(INPUT_FONT_CONTENT, File(BackupAssetDirectory.FONTS.liveDirectory(context), TEST_FONT_FILE_NAME).readText())
        staging.delete()
    }

    @Test
    fun `fails before swapping when a leftover aside cannot be removed`() = databaseTest {
        val liveDatabase: AppDatabase = openRestoredDatabase()
        liveDatabase.getFavoriteDao().add(TEST_FAVORITE_KEY)
        val asideDatabaseFile: File = BackupRestoreFiles.asideDatabaseFile(context)
        writeAssetFile(directory = asideDatabaseFile, fileName = TEST_ICON_FILE_NAME, content = INPUT_DATABASE_CONTENT)
        val swapper: IRestoreSetupSwapper = createSwapper(database = liveDatabase)
        val staging: RestoreStaging = swapper.createStaging()
        createAppDatabaseFromSchema(context = context, name = STAGING_DATABASE_NAME, version = APP_DATABASE_SCHEMA_VERSION)

        val actualException: Throwable? = runCatching {
            swapper.swapIn(staging = staging, expectedSchemaVersion = APP_DATABASE_SCHEMA_VERSION)
        }.exceptionOrNull()

        assertTrue(actualException is IOException)
        assertFalse(BackupRestoreFiles.journalFile(context).exists())
        assertTrue(asideDatabaseFile.exists())
        assertEquals(
            listOf(FavoriteRecord(key = TEST_FAVORITE_KEY, position = INPUT_FAVORITE_POSITION)),
            liveDatabase.favoriteRecords()
        )
        asideDatabaseFile.deleteRecursively()
        liveDatabase.close()
        context.deleteDatabase(AppDatabase.DATABASE_NAME)
        staging.delete()
    }

    @Test
    fun `fails staging without wiping the current setup when the schema has no migration`() = databaseTest {
        seedSetup()
        val swapper: IRestoreSetupSwapper = createSwapper()
        val staging: RestoreStaging = swapper.createStaging()
        createVersionedDatabase(context = context, name = STAGING_DATABASE_NAME, version = 1)

        val actualException: Throwable? = runCatching {
            swapper.swapIn(staging = staging, expectedSchemaVersion = 1)
        }.exceptionOrNull()

        assertTrue(actualException is IllegalStateException)
        assertFalse(BackupRestoreFiles.journalFile(context).exists())
        assertStoredSetup()
        staging.delete()
    }

    @Test
    fun `reports SwapFailed and removes the journal when a swap failure rolls back`() = databaseTest {
        restoreFailingSwap(canRollBack = true)
    }

    @Test
    fun `reports SwapFailed and keeps the journal when a swap failure cannot roll back`() = databaseTest {
        restoreFailingSwap(canRollBack = false)
    }

    @Test
    fun `names each Backup file in the time zone the phone has when it is written`() = databaseTest {
        mockContentResolver.stubDownloadsEntry(output = output)
        val repository: IBackupRepositoryImpl = createRepository(timeZone = ZoneId::systemDefault)

        val actualNames: List<String> = mockContentResolver.recordDownloadNamesAcrossZones {
            repository.createBackup()
            finishPendingWork()
        }

        assertEquals(EXPECTED_ZONE_BACKUP_NAMES, actualNames)
    }

    /** This zip with the first stored byte of [entryName]'s local data corrupted. */

    private fun stubBackupFile(bytes: ByteArray) {
        every { mockContentResolver.openInputStream(inputBackupUri) } answers { ByteArrayInputStream(bytes) }
    }

    /**
     * Stubs the picked Backup file so a swap runs while it is read, as a Restore's swap does: the
     * live database closes before the Manifest is validated. The swapped-in database file is then
     * removed, so any later open of it fails the test: a read-write open recreates it and a
     * read-only one cannot open it.
     */
    private fun stubBackupFileSwappingMidRead(
        swapper: IRestoreSetupSwapper,
        staging: RestoreStaging,
        liveDatabaseFile: File,
        bytes: ByteArray
    ) {
        every { mockContentResolver.openInputStream(inputBackupUri) } answers {
            object : FilterInputStream(bytes.inputStream()) {
                private var isSwapped: Boolean = false

                override fun read(buffer: ByteArray, offset: Int, length: Int): Int {
                    val count: Int = super.read(buffer, offset, length)
                    if (count < 0 && !isSwapped) {
                        isSwapped = true
                        runBlocking {
                            swapper.swapIn(staging = staging, expectedSchemaVersion = APP_DATABASE_SCHEMA_VERSION)
                        }
                        assertTrue(liveDatabaseFile.delete())
                    }
                    return count
                }
            }
        }
    }

    /** A repository whose Downloads entry is stubbed for [storedDisplayName], prepared by [prepare]. */
    private fun TestScope.prepareBackup(storedDisplayName: String, prepare: () -> Unit = {}): IBackupRepositoryImpl {
        mockContentResolver.stubDownloadsEntry(output = output)
        mockContentResolver.stubStoredDisplayName(name = storedDisplayName)
        prepare()
        return createRepository()
    }

    /** Writes a Backup file through the Downloads entry under [storedDisplayName] and returns the repository that wrote it. */
    private fun TestScope.exportBackup(storedDisplayName: String): IBackupRepositoryImpl =
        writeBackup(storedDisplayName = storedDisplayName) { createBackup() }

    /** Writes a Backup file through the Downloads entry under [storedDisplayName] by [write], after [prepare]. */
    private fun TestScope.writeBackup(
        storedDisplayName: String,
        prepare: () -> Unit = {},
        write: IBackupRepositoryImpl.() -> Unit
    ): IBackupRepositoryImpl {
        val repository: IBackupRepositoryImpl = prepareBackup(storedDisplayName = storedDisplayName, prepare = prepare)
        repository.write()
        finishPendingWork()
        return repository
    }

    /** Asserts [write] sends no share request to a listening UI. */
    private suspend fun TestScope.assertNoShareRequest(
        storedDisplayName: String,
        prepare: () -> Unit = {},
        write: IBackupRepositoryImpl.() -> Unit
    ): IBackupRepositoryImpl {
        val repository: IBackupRepositoryImpl = prepareBackup(storedDisplayName = storedDisplayName, prepare = prepare)
        repository.shareRequests.test {
            repository.write()
            finishPendingWork()
            expectNoEvents()
        }
        return repository
    }

    /** Asserts the already-written [repository] holds no share request to replay. */
    private suspend fun TestScope.assertNoBufferedShareRequest(repository: IBackupRepositoryImpl) {
        repository.shareRequests.test {
            expectNoEvents()
        }
    }

    /**
     * Asserts both the Backup preview and a Restore of [bytes] end in [expectedPreview] and
     * [expectedRejection], leaving the stored setup as it was.
     */
    private suspend fun TestScope.assertRejected(
        bytes: ByteArray,
        expectedRejection: BackupRejection,
        expectedPreview: BackupPreviewResult = BackupPreviewResult.Rejected(rejection = expectedRejection),
        maxEntrySizeBytes: Long = BackupFileFormat.MAX_ENTRY_SIZE_BYTES,
        maxEntryCount: Int = BackupFileFormat.MAX_ENTRY_COUNT,
        maxTotalSizeBytes: Long = BackupFileFormat.MAX_TOTAL_SIZE_BYTES
    ) {
        seedSetup()
        stubBackupFile(bytes = bytes)
        val repository: IBackupRepositoryImpl = createRepository(
            maxEntrySizeBytes = maxEntrySizeBytes,
            maxEntryCount = maxEntryCount,
            maxTotalSizeBytes = maxTotalSizeBytes
        )
        val actualPreview: BackupPreviewResult = repository.previewBackup(uri = inputBackupUri)
        assertEquals(expectedPreview, actualPreview)
        assertStoredSetup()

        repository.restoreBackup(uri = inputBackupUri)
        finishPendingWork()

        assertEquals(BackupRestoreState.Rejected(rejection = expectedRejection), repository.restoreState.value)
        assertStoredSetup()
        assertFalse(BackupRestoreFiles.journalFile(context).exists())
        assertFalse(BackupRestoreFiles.stagingRoot(context).exists())
    }

    private suspend fun seedSetup() {
        seedFavorite(key = TEST_FAVORITE_KEY, position = INPUT_FAVORITE_POSITION)
        database.getFolderDao().insert(FolderRecord(id = INPUT_FOLDER_ID))
        database.getWidgetAreaDao().insertPlace(
            WidgetPlaceRecord(id = INPUT_WIDGET_PLACE_ID, position = INPUT_WIDGET_PLACE_POSITION)
        )
        database.getWidgetAreaDao().insertWidget(
            WidgetRecord(
                id = INPUT_WIDGET_ID,
                placeId = INPUT_WIDGET_PLACE_ID,
                pagePosition = INPUT_WIDGET_PAGE_POSITION,
                kind = WidgetKind.HEADER
            )
        )
        database.getSettingsDao().upsert(INPUT_SETTINGS)
        writeAssetFile(
            directory = BackupAssetDirectory.ICONS.liveDirectory(context),
            fileName = TEST_ICON_FILE_NAME,
            content = INPUT_ICON_CONTENT
        )
        writeAssetFile(directory = privateFontDirectory(context = context), fileName = TEST_FONT_FILE_NAME, content = INPUT_FONT_CONTENT)
    }

    /** Seeds every kind the round-trip Restore must bring back, including App Widget ids that must not survive. */
    private suspend fun seedRestoredSetup() {
        seedFavorite(key = TEST_FAVORITE_KEY, position = INPUT_FAVORITE_POSITION)
        database.getFolderDao().insert(FolderRecord(id = INPUT_FOLDER_ID))
        database.getPopupDao().insertItems(INPUT_POPUP_ITEMS)
        database.getPopupDao().setShortcutHidden(
            ownerKey = TEST_FAVORITE_KEY,
            shortcutId = INPUT_HIDDEN_SHORTCUT_ID,
            hidden = true
        )
        database.getPopupDao().upsertSettings(PopupSettingsRecord(notificationsEnabled = true))
        database.getLaunchableCustomizationDao().setName(key = TEST_FAVORITE_KEY, name = TEST_CUSTOM_NAME)
        database.getStandaloneShortcutDao().insert(
            StandaloneShortcutRecord(key = INPUT_STANDALONE_SHORTCUT_KEY, addedAt = INPUT_STANDALONE_SHORTCUT_ADDED_AT)
        )
        database.getWidgetAreaDao().insertPlace(INPUT_WIDGET_PLACE)
        database.getWidgetAreaDao().insertWidget(
            WidgetRecord(
                id = INPUT_WIDGET_ID,
                placeId = INPUT_WIDGET_PLACE_ID,
                pagePosition = INPUT_WIDGET_PAGE_POSITION,
                kind = WidgetKind.APP_WIDGET,
                appWidgetId = INPUT_APP_WIDGET_ID,
                provider = INPUT_WIDGET_PROVIDER,
                profileSerial = INPUT_PROFILE_SERIAL
            )
        )
        database.getPendingAppWidgetDao().insertAll(listOf(PendingAppWidgetRecord(appWidgetId = INPUT_APP_WIDGET_ID)))
        database.getSettingsDao().upsert(INPUT_SETTINGS)
        writeAssetFile(
            directory = BackupAssetDirectory.ICONS.liveDirectory(context),
            fileName = TEST_ICON_FILE_NAME,
            content = INPUT_ICON_CONTENT
        )
        writeAssetFile(directory = privateFontDirectory(context = context), fileName = TEST_FONT_FILE_NAME, content = INPUT_FONT_CONTENT)
        writeAssetFile(
            directory = privateFontDirectory(context = context),
            fileName = INPUT_FONT_TEMP_FILE_NAME,
            content = INPUT_FONT_CONTENT
        )
    }

    /** Wipes the live database, leaving its assets stale and with extra files the Backup file does not hold. */
    private fun wipeLiveDatabase() {
        context.deleteDatabase(AppDatabase.DATABASE_NAME)
    }

    private fun ageLiveAssets() {
        writeAssetFile(
            directory = BackupAssetDirectory.ICONS.liveDirectory(context),
            fileName = TEST_ICON_FILE_NAME,
            content = INPUT_STALE_ICON_CONTENT
        )
        writeAssetFile(
            directory = privateFontDirectory(context = context),
            fileName = TEST_FONT_FILE_NAME,
            content = INPUT_STALE_FONT_CONTENT
        )
        writeAssetFile(
            directory = BackupAssetDirectory.ICONS.liveDirectory(context),
            fileName = INPUT_EXTRA_ICON_FILE_NAME,
            content = INPUT_STALE_ICON_CONTENT
        )
        writeAssetFile(
            directory = privateFontDirectory(context = context),
            fileName = INPUT_EXTRA_FONT_FILE_NAME,
            content = INPUT_STALE_FONT_CONTENT
        )
    }

    private fun seedLastKnownAppList(): File = context.getDatabasePath(LastKnownAppDatabase.DATABASE_NAME).apply {
        parentFile?.mkdirs()
        writeText(INPUT_LAST_KNOWN_CONTENT)
    }

    /** A setup swapper over [database], moving files with [fileMover] as the running app does. */
    private fun createSwapper(
        database: AppDatabase = this.database,
        fileMover: RestoreFileMover = RestoreFileMover(::moveFile),
        dispatcher: CoroutineDispatcher = databaseDispatcher
    ): IRestoreSetupSwapper = IRestoreSetupSwapperImpl(
        context = context,
        database = database,
        dispatcher = dispatcher,
        fileMover = fileMover
    )

    /**
     * Swaps a staged setup into a fresh live database holding [TEST_FAVORITE_KEY], with the install
     * of the staged asset directory at [blockedLiveDirectory] failing, and runs [assertRolledBack]
     * once the swap reports a rollback and removes the journal.
     */
    private suspend fun TestScope.restoreBlockedSwap(blockedLiveDirectory: File, assertRolledBack: suspend () -> Unit) {
        val liveDatabase: AppDatabase = openRestoredDatabase()
        liveDatabase.getFavoriteDao().add(TEST_FAVORITE_KEY)
        val swapper: IRestoreSetupSwapper = createSwapper(
            database = liveDatabase,
            fileMover = RestoreFileMover { source: File, target: File ->
                if (target == blockedLiveDirectory) throw IOException("Blocked the asset install")
                moveFile(source = source, target = target)
            }
        )
        val staging: RestoreStaging = swapper.createStaging()
        createAppDatabaseFromSchema(context = context, name = STAGING_DATABASE_NAME, version = APP_DATABASE_SCHEMA_VERSION)
        writeAssetFile(
            directory = staging.assetDirectories.getValue(BackupAssetDirectory.ICONS),
            fileName = INPUT_EXTRA_ICON_FILE_NAME,
            content = INPUT_STALE_ICON_CONTENT
        )
        writeAssetFile(
            directory = staging.assetDirectories.getValue(BackupAssetDirectory.FONTS),
            fileName = INPUT_EXTRA_FONT_FILE_NAME,
            content = INPUT_STALE_FONT_CONTENT
        )

        val actualException: Throwable? = runCatching {
            swapper.swapIn(staging = staging, expectedSchemaVersion = APP_DATABASE_SCHEMA_VERSION)
        }.exceptionOrNull()

        assertTrue(actualException is RestoreSwapException)
        assertFalse(BackupRestoreFiles.journalFile(context).exists())
        assertRolledBack()
        staging.delete()
    }

    /** Asserts the live database reopens holding only the seeded Favorite, then removes it. */
    private suspend fun assertReopenedFavoriteDatabase() {
        val actualReopenedDatabase: AppDatabase = openRestoredDatabase()
        try {
            assertEquals(
                listOf(FavoriteRecord(key = TEST_FAVORITE_KEY, position = INPUT_FAVORITE_POSITION)),
                actualReopenedDatabase.favoriteRecords()
            )
        } finally {
            actualReopenedDatabase.close()
            context.deleteDatabase(AppDatabase.DATABASE_NAME)
        }
    }

    /** Opens the live database file, which a Restore closes and replaces. */
    private fun openLiveDatabase(): AppDatabase = openRestoredDatabase().apply { openHelper.writableDatabase }

    /** Opens the live database file through the same builder the app uses. */
    private fun openRestoredDatabase(journalMode: RoomDatabase.JournalMode = RoomDatabase.JournalMode.TRUNCATE): AppDatabase =
        buildAppDatabase(context = context, name = AppDatabase.DATABASE_NAME) {
            setJournalMode(journalMode)
            setQueryCoroutineContext(databaseDispatcher)
        }

    private suspend fun assertStoredSetup(
        storedDatabase: AppDatabase = database,
        expectedPlaces: List<WidgetPlaceRecord> = listOf(
            WidgetPlaceRecord(id = INPUT_WIDGET_PLACE_ID, position = INPUT_WIDGET_PLACE_POSITION)
        ),
        expectedWidgets: List<WidgetRecord> = listOf(
            WidgetRecord(
                id = INPUT_WIDGET_ID,
                placeId = INPUT_WIDGET_PLACE_ID,
                pagePosition = INPUT_WIDGET_PAGE_POSITION,
                kind = WidgetKind.HEADER
            )
        ),
        expectedSettings: Settings = INPUT_SETTINGS
    ) {
        storedDatabase.assertStoredRows(
            expectedPlaces = expectedPlaces,
            expectedWidgets = expectedWidgets,
            expectedSettings = expectedSettings
        )
        assertEquals(
            INPUT_ICON_CONTENT,
            File(BackupAssetDirectory.ICONS.liveDirectory(context), TEST_ICON_FILE_NAME).readText()
        )
        assertEquals(
            INPUT_FONT_CONTENT,
            File(privateFontDirectory(context = context), TEST_FONT_FILE_NAME).readText()
        )
    }

    /**
     * Asserts the Favorites, Folders, Widget Area rows and Settings [this] database holds.
     * [expectedOnboardingCompleted] is checked apart from the row: only a Restore from a schema
     * that already stores it can tell the Restore's own update apart, so it is null for an older fixture.
     */
    private suspend fun AppDatabase.assertStoredRows(
        expectedPlaces: List<WidgetPlaceRecord>,
        expectedWidgets: List<WidgetRecord>,
        expectedSettings: Settings,
        expectedOnboardingCompleted: Boolean? = expectedSettings.onboardingCompleted
    ) {
        assertEquals(
            listOf(FavoriteRecord(key = TEST_FAVORITE_KEY, position = INPUT_FAVORITE_POSITION)),
            favoriteRecords()
        )
        assertEquals(listOf(FolderRecord(id = INPUT_FOLDER_ID)), getFolderDao().observeAll().first())
        assertEquals(expectedPlaces, getWidgetAreaDao().observePlaces().first())
        assertEquals(expectedWidgets, getWidgetAreaDao().observeWidgets().first())
        val actualSettings: Settings? = getSettingsDao().getRow()
        assertEquals(expectedSettings.copy(onboardingCompleted = false), actualSettings?.copy(onboardingCompleted = false))
        expectedOnboardingCompleted?.let { expected -> assertEquals(expected, actualSettings?.onboardingCompleted) }
    }

    /** Restores a Backup file made at [schemaVersion] from the shared old-schema fixture, then runs [assertRestored]. */
    private suspend fun TestScope.restoreOldSchemaBackup(schemaVersion: Int, assertRestored: suspend AppDatabase.() -> Unit) {
        stubBackupFile(
            bytes = createBackupFileWithDatabase(schemaVersion = schemaVersion) { db ->
                db.seedOldSchemaFixture(schemaVersion = schemaVersion)
            }
        )
        val inputLastKnownFile: File = seedLastKnownAppList()
        val liveDatabase: AppDatabase = openLiveDatabase()
        val actualRepository: IBackupRepositoryImpl = createRepository(
            restoreSwapper = createSwapper(database = liveDatabase)
        )

        actualRepository.restoreBackup(uri = inputBackupUri)
        finishPendingWork()

        assertEquals(BackupRestoreState.Restored, actualRepository.restoreState.value)
        val actualRestoredDatabase: AppDatabase = openRestoredDatabase()
        try {
            assertEquals(APP_DATABASE_SCHEMA_VERSION, actualRestoredDatabase.openHelper.readableDatabase.version)
            actualRestoredDatabase.assertRestored()
        } finally {
            actualRestoredDatabase.close()
            context.deleteDatabase(AppDatabase.DATABASE_NAME)
        }
        assertEquals(INPUT_LAST_KNOWN_CONTENT, inputLastKnownFile.readText())
        inputLastKnownFile.delete()
    }

    /**
     * Restores a Backup file whose swap fails while installing the database, [canRollBack] deciding
     * whether the rollback can put the old setup back, and asserts what production leaves behind.
     */
    private suspend fun TestScope.restoreFailingSwap(canRollBack: Boolean) {
        val liveDatabase: AppDatabase = openRestoredDatabase()
        liveDatabase.getFavoriteDao().add(TEST_FAVORITE_KEY)
        stubBackupFile(bytes = createBackupFileWithDatabase(schemaVersion = APP_DATABASE_SCHEMA_VERSION))
        val liveDatabaseFile: File = BackupRestoreFiles.liveDatabaseFile(context)
        val stagingDatabaseFile: File = BackupRestoreFiles.stagingDatabaseFile(context)
        val swapper: IRestoreSetupSwapper = createSwapper(
            database = liveDatabase,
            fileMover = RestoreFileMover { source: File, target: File ->
                if (source == stagingDatabaseFile && target == liveDatabaseFile) {
                    if (!canRollBack) createBlockingSidecar(databaseFile = liveDatabaseFile)
                    throw IOException("Blocked the database install")
                }
                moveFile(source = source, target = target)
            }
        )
        val repository: IBackupRepositoryImpl = createRepository(restoreSwapper = swapper)

        repository.restoreBackup(uri = inputBackupUri)
        finishPendingWork()

        assertEquals(BackupRestoreState.SwapFailed, repository.restoreState.value)
        assertEquals(!canRollBack, BackupRestoreFiles.journalFile(context).exists())
        assertEquals(!canRollBack, BackupRestoreFiles.stagingRoot(context).exists())
        assertEquals(!canRollBack, BackupRestoreFiles.asideDatabaseFile(context).exists())
        if (canRollBack) {
            assertReopenedFavoriteDatabase()
        }
        databaseWalFile(databaseFile = liveDatabaseFile).deleteRecursively()
        cleanRestoreFiles(context = context)
    }

    /** A Backup file holding a database at [schemaVersion], created from the exported schema with [insertRows]. */
    private fun createBackupFileWithDatabase(schemaVersion: Int, insertRows: (SupportSQLiteDatabase) -> Unit = {}): ByteArray {
        createAppDatabaseFromSchema(
            context = context,
            name = INPUT_OLD_SCHEMA_DATABASE_NAME,
            version = schemaVersion,
            insertRows = insertRows
        )
        val inputDatabaseBytes: ByteArray = context.getDatabasePath(INPUT_OLD_SCHEMA_DATABASE_NAME).readBytes()
        context.deleteDatabase(INPUT_OLD_SCHEMA_DATABASE_NAME)
        return createBackupFile(
            manifest = createManifest(schemaVersion = schemaVersion).toJson(),
            databaseContent = inputDatabaseBytes
        )
    }

    /** A non-empty directory where [databaseFile]'s WAL sidecar belongs, so removing the sidecar fails. */
    private fun createBlockingSidecar(databaseFile: File): File = databaseWalFile(databaseFile = databaseFile).apply {
        mkdirs()
        File(this, "blocker").writeText(INPUT_DATABASE_CONTENT)
    }

    /** Seeds every kind the old-schema Restore fixtures hold, in the columns schema 24 already has. */
    private fun SupportSQLiteDatabase.seedOldSchemaFixture(schemaVersion: Int) {
        execSQL(
            "INSERT INTO ${Settings.TABLE_NAME} (id, icon_pack, search_suggestions) " +
                "VALUES (0, '$INPUT_SETTING_ICON_PACK', ${BooleanColumnDefault.FALSE})"
        )
        execSQL("INSERT INTO ${FavoriteRecord.TABLE_NAME} (key, position) VALUES ('$TEST_FAVORITE_KEY', $INPUT_FAVORITE_POSITION)")
        execSQL("INSERT INTO ${FolderRecord.TABLE_NAME} (id) VALUES ($INPUT_FOLDER_ID)")
        INPUT_POPUP_ITEMS.forEach { item ->
            execSQL(
                "INSERT INTO ${PopupItemRecord.TABLE_NAME} " +
                    "(${PopupItemRecord.COLUMN_OWNER_KEY}, ${PopupItemRecord.COLUMN_ITEM_KEY}, position) " +
                    "VALUES ('${item.ownerKey}', '${item.itemKey}', ${item.position})"
            )
        }
        execSQL(
            "INSERT INTO ${PopupHiddenShortcut.TABLE_NAME} " +
                "(${PopupHiddenShortcut.COLUMN_OWNER_KEY}, ${PopupHiddenShortcut.COLUMN_SHORTCUT_ID}) " +
                "VALUES ('$TEST_FAVORITE_KEY', '$INPUT_HIDDEN_SHORTCUT_ID')"
        )
        execSQL("INSERT INTO popup_settings (id, notifications_enabled) VALUES (0, ${BooleanColumnDefault.TRUE})")
        if (schemaVersion >= INPUT_PER_PACK_CUSTOM_ICON_SCHEMA_VERSION) {
            execSQL(
                "INSERT INTO ${LaunchablePackCustomIconRecord.TABLE_NAME} " +
                    "(key, ${LaunchablePackCustomIconRecord.COLUMN_ICON_PACK}, icon) " +
                    "VALUES ('$TEST_FAVORITE_KEY', '$INPUT_SETTING_ICON_PACK', " +
                    "'${CustomIcon.PackDrawable.ENCODING_PREFIX}$INPUT_SETTING_ICON_PACK:$INPUT_PACK_CUSTOM_ICON_DRAWABLE_NAME')"
            )
        } else {
            execSQL(
                "INSERT INTO ${LaunchableCustomization.TABLE_NAME} (key, name, icon) " +
                    "VALUES ('$TEST_FAVORITE_KEY', NULL, '${CustomIcon.PackDrawable.ENCODING_PREFIX}$INPUT_SETTING_ICON_PACK:$INPUT_PACK_CUSTOM_ICON_DRAWABLE_NAME')"
            )
        }
        execSQL(
            "INSERT INTO widget_places (id, position, height_dp) " +
                "VALUES (${INPUT_WIDGET_PLACE.id}, ${INPUT_WIDGET_PLACE.position}, ${INPUT_WIDGET_PLACE.heightDp})"
        )
        execSQL(
            "INSERT INTO ${WidgetRecord.TABLE_NAME} (id, place_id, page_position, kind, app_widget_id, provider) " +
                "VALUES (${INPUT_RESTORED_WIDGET.id}, ${INPUT_RESTORED_WIDGET.placeId}, ${INPUT_RESTORED_WIDGET.pagePosition}, " +
                "'${INPUT_RESTORED_WIDGET.kind.name}', $INPUT_APP_WIDGET_ID, '${INPUT_RESTORED_WIDGET.provider}')"
        )
        execSQL(
            "INSERT INTO ${StandaloneShortcutRecord.TABLE_NAME} " +
                "(${StandaloneShortcutRecord.COLUMN_KEY}, ${StandaloneShortcutRecord.COLUMN_ADDED_AT}) " +
                "VALUES ('$INPUT_STANDALONE_SHORTCUT_KEY', $INPUT_STANDALONE_SHORTCUT_ADDED_AT)"
        )
    }

    /** Asserts the shared old-schema fixture after a Restore, checking onboarding only when it can fail. */
    private suspend fun AppDatabase.assertOldSchemaRestore(expectedOnboardingCompleted: Boolean?) {
        assertStoredRows(
            expectedPlaces = listOf(INPUT_WIDGET_PLACE),
            expectedWidgets = listOf(INPUT_RESTORED_WIDGET),
            expectedSettings = Settings(iconPack = INPUT_SETTING_ICON_PACK, searchSuggestions = false),
            expectedOnboardingCompleted = expectedOnboardingCompleted
        )
        assertRestoredPopupRows()
        assertEquals(
            listOf(
                LaunchablePackCustomIconRecord(
                    key = TEST_FAVORITE_KEY,
                    iconPack = INPUT_SETTING_ICON_PACK,
                    icon = CustomIcon.PackDrawable(
                        packPackageName = INPUT_SETTING_ICON_PACK,
                        drawableName = INPUT_PACK_CUSTOM_ICON_DRAWABLE_NAME
                    )
                )
            ),
            getLaunchablePackCustomIconDao().getAll()
        )
        assertEquals(emptyList<LaunchableCustomization>(), getLaunchableCustomizationDao().getAll())
    }

    /** Asserts the Pop-up rows, Standalone shortcut and Shortcut placeholder marks [this] restored database holds. */
    private suspend fun AppDatabase.assertRestoredPopupRows() {
        assertEquals(INPUT_POPUP_ITEMS, getPopupDao().getAllItems())
        assertEquals(
            listOf(PopupHiddenShortcut(ownerKey = TEST_FAVORITE_KEY, shortcutId = INPUT_HIDDEN_SHORTCUT_ID)),
            getPopupDao().observeAllHiddenShortcuts().first()
        )
        assertEquals(PopupSettingsRecord(notificationsEnabled = true), getPopupDao().observeSettings().first())
        assertEquals(
            listOf(StandaloneShortcutRecord(key = INPUT_STANDALONE_SHORTCUT_KEY, addedAt = INPUT_STANDALONE_SHORTCUT_ADDED_AT)),
            getStandaloneShortcutDao().getAll()
        )
        assertEquals(
            listOf(INPUT_POPUP_SHORTCUT_KEY, INPUT_STANDALONE_SHORTCUT_KEY).sorted(),
            getShortcutPlaceholderMarkDao().observeKeys().first()
        )
    }

    private suspend fun AppDatabase.favoriteRecords(): List<FavoriteRecord> = getFavoriteDao().observeAll().first()

    private fun createManifest(
        formatVersion: Int = BackupManifest.CURRENT_FORMAT_VERSION,
        schemaVersion: Int = APP_DATABASE_SCHEMA_VERSION,
        createdAt: Instant = INPUT_CREATED_AT,
        counts: BackupCounts = TEST_BACKUP_PREVIEW.counts
    ): BackupManifest = BackupManifest(
        formatVersion = formatVersion,
        railVersionCode = INPUT_RAIL_VERSION_CODE,
        databaseSchemaVersion = schemaVersion,
        createdAt = createdAt,
        counts = counts
    )

    private fun createBackupFile(
        manifest: String? = createManifest().toJson(),
        databaseContent: ByteArray = INPUT_DATABASE_CONTENT.toByteArray(Charsets.UTF_8),
        includeAssetDirectories: Boolean = true,
        extraEntries: List<Pair<String, ByteArray>> = emptyList()
    ): ByteArray = createZip(
        entries = buildList {
            manifest?.let { content -> add(ZipFormat.MANIFEST_ENTRY to content.toByteArray(Charsets.UTF_8)) }
            add(BackupFileFormat.DATABASE_ENTRY to databaseContent)
            if (includeAssetDirectories) {
                add(BackupAssetDirectory.ICONS.entryPrefix to ByteArray(0))
                add(BackupAssetDirectory.FONTS.entryPrefix to ByteArray(0))
            }
            addAll(extraEntries)
        }
    )

    /** A Backup file cut exactly where its central directory starts, after its last entry. */
    private fun createBackupFileCutAtCentralDirectory(): ByteArray = createBackupFile().let { complete ->
        complete.copyOf(complete.centralDirectoryOffset())
    }

    /** A Backup file reader over the test database with [limits], as the repository builds one. */
    private fun createBackupFileReader(
        maxEntrySizeBytes: Long = BackupFileFormat.MAX_ENTRY_SIZE_BYTES,
        maxEntryCount: Int = BackupFileFormat.MAX_ENTRY_COUNT,
        maxTotalSizeBytes: Long = BackupFileFormat.MAX_TOTAL_SIZE_BYTES
    ): IBackupFileReader = IBackupFileReaderImpl(
        context = context,
        maxEntrySizeBytes = maxEntrySizeBytes,
        maxEntryCount = maxEntryCount,
        maxTotalSizeBytes = maxTotalSizeBytes
    )

    /** Asserts [bytes] is rejected as too large before any entry reaches staging. */
    private fun assertRejectedBeforeStaging(bytes: ByteArray) {
        val staging: RestoreStaging = createSwapper().createStaging()
        try {
            val actualRead: BackupFileRead = createBackupFileReader().read(
                input = ByteArrayInputStream(bytes),
                extractor = staging.extractor()
            )

            assertEquals(BackupFileRead.Rejected(rejection = BackupRejection.TOO_LARGE), actualRead)
            assertEquals(0L, stagedBytes())
        } finally {
            staging.delete()
        }
    }

    /** Every byte written to Restore staging: the staging directories, the staged database and its sidecars. */
    private fun stagedBytes(): Long {
        val stagingDatabaseFile: File = BackupRestoreFiles.stagingDatabaseFile(context)
        val stagedFiles: Sequence<File> = BackupRestoreFiles.stagingRoot(context).walkTopDown() +
            stagingDatabaseFile +
            databaseSidecarFiles(databaseFile = stagingDatabaseFile)
        return stagedFiles.filter { file -> file.isFile }.sumOf { file -> file.length() }
    }

    /** Exports the stored setup and asserts the reader accepts the database copy it wrote. */
    private fun TestScope.assertExportedDatabaseReads() {
        exportBackup(storedDisplayName = INPUT_REQUESTED_FILE_NAME)
        val staging: RestoreStaging = createSwapper().createStaging()
        try {
            val actualRead: BackupFileRead = createBackupFileReader().read(
                input = output.toByteArray().inputStream(),
                extractor = staging.extractor()
            )

            assertTrue(actualRead is BackupFileRead.Ready)
        } finally {
            staging.delete()
        }
    }

    /** A SQLite database file of [contentSize] bytes whose header declares [pageCount] pages. */
    private fun createDatabaseContent(pageCount: Int, contentSize: Int): ByteArray {
        val content: ByteArray = ByteArray(contentSize).also { bytes -> Random(INPUT_TRUNCATED_SEED).nextBytes(bytes) }
        SQLITE_HEADER_SIGNATURE.copyInto(content)
        val fields: ByteBuffer = ByteBuffer.wrap(content).order(ByteOrder.BIG_ENDIAN)
        fields.putShort(SQLITE_PAGE_SIZE_OFFSET, INPUT_DATABASE_PAGE_SIZE.toShort())
        fields.putInt(SQLITE_CHANGE_COUNTER_OFFSET, INPUT_DATABASE_CHANGE_COUNTER)
        fields.putInt(SQLITE_PAGE_COUNT_OFFSET, pageCount)
        fields.putInt(SQLITE_VERSION_VALID_FOR_OFFSET, INPUT_DATABASE_CHANGE_COUNTER)
        return content
    }

    /** A stream over a valid Backup file that fails after [successfulReads] reads. */
    private fun failingInputStream(successfulReads: Int): InputStream {
        val inputFile: InputStream = createBackupFile().inputStream()
        var reads: Int = 0
        return object : InputStream() {
            override fun read(): Int = throw IOException("Read failed")

            override fun read(buffer: ByteArray, offset: Int, length: Int): Int {
                if (reads++ >= successfulReads) throw IOException("Read failed")
                return inputFile.read(buffer, offset, length)
            }
        }
    }

    private fun TestScope.createRepository(
        timeZone: () -> ZoneId = { ZoneId.of("UTC") },
        database: AppDatabase = this@IBackupRepositoryImplTest.database,
        clockSource: IClockSource = createClockSourceMock(reading = createClockReading(instant = INPUT_CREATED_AT)),
        maxEntrySizeBytes: Long = BackupFileFormat.MAX_ENTRY_SIZE_BYTES,
        maxEntryCount: Int = BackupFileFormat.MAX_ENTRY_COUNT,
        maxTotalSizeBytes: Long = BackupFileFormat.MAX_TOTAL_SIZE_BYTES,
        restoreSwapper: IRestoreSetupSwapper = createSwapper()
    ): IBackupRepositoryImpl = IBackupRepositoryImpl(
        context = context,
        clockSource = clockSource,
        restoreSwapper = restoreSwapper,
        backupFileReader = createBackupFileReader(
            maxEntrySizeBytes = maxEntrySizeBytes,
            maxEntryCount = maxEntryCount,
            maxTotalSizeBytes = maxTotalSizeBytes
        ),
        backupFileWriter = IBackupFileWriterImpl(
            context = context,
            database = database,
            railVersionCode = INPUT_RAIL_VERSION_CODE
        ),
        downloadsFileWriter = IDownloadsFileWriterImpl(context = context, timeZone = timeZone),
        scope = backgroundScope,
        dispatcher = databaseDispatcher
    )

    private fun assertBackupDatabase(bytes: ByteArray, expectedSchemaVersion: Int) {
        val snapshotFile: File = File(context.cacheDir, TEST_SNAPSHOT_FILE_NAME)
        snapshotFile.writeBytes(bytes)
        val snapshotDatabase: SQLiteDatabase = SQLiteDatabase.openDatabase(snapshotFile.path, null, SQLiteDatabase.OPEN_READONLY)
        try {
            assertEquals(expectedSchemaVersion, snapshotDatabase.version)
            assertEquals(listOf(TEST_FAVORITE_KEY), snapshotDatabase.keys(tableName = FavoriteRecord.TABLE_NAME))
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
}
