package core.data.backup

import android.content.ContentResolver
import android.content.Context
import android.content.ContextWrapper
import android.database.MatrixCursor
import android.database.sqlite.SQLiteDatabase
import android.net.Uri
import android.os.Environment
import android.provider.MediaStore
import androidx.room.RoomDatabase
import app.cash.turbine.test
import core.data.favorites.FavoriteRecord
import core.data.folders.FolderRecord
import core.data.fonts.FONT_TEMP_FILE_SUFFIX
import core.data.fonts.ImportedFontFileName
import core.data.popups.PopupHiddenShortcut
import core.data.popups.PopupItemRecord
import core.data.popups.PopupSettingsRecord
import core.data.prefs.LaunchableCustomization
import core.data.prefs.Settings
import core.data.room.APP_DATABASE_MIGRATIONS
import core.data.room.AppDatabase
import core.data.room.LastKnownAppDatabase
import core.data.room.buildAppDatabase
import core.data.shortcuts.StandaloneShortcutRecord
import core.data.testing.InMemoryDatabaseTest
import core.data.testing.TEST_BACKUP_PREVIEW
import core.data.testing.TEST_FONT_FILE_NAME
import core.data.testing.TEST_ICON_FILE_NAME
import core.data.testing.TEST_ICON_PACK_PACKAGE
import core.data.testing.TimberLogRecorder
import core.data.testing.createAppDatabaseFromSchema
import core.data.testing.createClockReading
import core.data.testing.createClockSourceMock
import core.data.testing.createVersionedDatabase
import core.data.testing.privateFontDirectory
import core.data.testing.writeAssetFile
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
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.robolectric.RuntimeEnvironment

private const val INPUT_FAVORITE_KEY: String = "com.example.app/.MainActivity_UserHandle{0}"
private const val INPUT_FOLDER_ID: Long = 1L
private const val INPUT_FAVORITE_POSITION: Int = 0
private const val INPUT_WIDGET_PLACE_POSITION: Int = 0
private const val INPUT_WIDGET_PAGE_POSITION: Int = 0
private const val INPUT_FONT_TEMP_FILE_NAME: String = TEST_FONT_FILE_NAME + FONT_TEMP_FILE_SUFFIX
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
private const val INPUT_POPUP_SHORTCUT_KEY: String = "shortcut:com.example.popup:action:UserHandle{0}"
private const val INPUT_HIDDEN_SHORTCUT_ID: String = "com.example.shortcut/.Action"
private const val INPUT_WIDGET_PROVIDER: String = "com.example.widget/.Provider"
private const val INPUT_SETTING_ICON_PACK: String = TEST_ICON_PACK_PACKAGE
private const val INPUT_CUSTOM_NAME: String = "Custom name"
private const val INPUT_WIDGET_HEIGHT_DP: Int = 120
private const val INPUT_APP_WIDGET_ID: Int = 9876
private const val INPUT_PROFILE_SERIAL: Long = 0L
private const val INPUT_WIDGET_PLACE_ID: Long = 1L
private const val INPUT_WIDGET_ID: Long = 1L
private const val INPUT_OLD_SCHEMA_DATABASE_NAME: String = "restore-old-schema"
private const val INPUT_REQUESTED_FILE_NAME: String = "rail-backup-2026-12-04-164712" + BackupFileFormat.FILE_EXTENSION
private const val INPUT_STORED_FILE_NAME: String = "rail-backup-2026-12-04-164712 (1)" + BackupFileFormat.FILE_EXTENSION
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
        val actualEntries: Map<String, ByteArray> = unzip(bytes = output.toByteArray())
        assertEquals(
            setOf(
                BackupFileFormat.MANIFEST_ENTRY,
                BackupFileFormat.DATABASE_ENTRY,
                BackupAssetDirectory.ICONS.entryPrefix,
                BackupAssetDirectory.ICONS.entryPrefix + TEST_ICON_FILE_NAME,
                BackupAssetDirectory.FONTS.entryPrefix,
                BackupAssetDirectory.FONTS.entryPrefix + TEST_FONT_FILE_NAME
            ),
            actualEntries.keys
        )
        assertFalse(actualEntries.keys.any { entry -> entry.contains(LastKnownAppDatabase.DATABASE_NAME) })
        val actualManifest: JSONObject = JSONObject(String(actualEntries.getValue(BackupFileFormat.MANIFEST_ENTRY), Charsets.UTF_8))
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
    fun `reports a failure and removes the Downloads entry when the Backup file cannot be written`() = databaseTest {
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
    fun `shares the exported Backup file from Downloads`() = databaseTest {
        val repository: IBackupRepositoryImpl = prepareBackup(storedDisplayName = INPUT_STORED_FILE_NAME)

        repository.shareRequests.test {
            repository.shareBackup()
            finishPendingWork()
            assertEquals(BackupShareRequest(contentUri = inputDownloadUri), awaitItem())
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
                every { mockContentResolver.openOutputStream(inputDownloadUri) } throws IOException("No space left")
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
        val olderSchemaVersion: Int = database.openHelper.readableDatabase.version - 1
        stubBackupFile(bytes = createBackupFile(manifest = createManifest(schemaVersion = olderSchemaVersion).toJson()))
        val repository: IBackupRepositoryImpl = createRepository()

        val actualResult: BackupPreviewResult = repository.previewBackup(uri = inputBackupUri)

        assertEquals(BackupPreviewResult.Ready(preview = TEST_BACKUP_PREVIEW), actualResult)
    }

    @Test
    fun `rejects a Backup file whose schema has no migration to the app's`() = databaseTest {
        assertPreviewRejected(
            bytes = createBackupFile(manifest = createManifest(schemaVersion = INPUT_TOO_OLD_SCHEMA_VERSION).toJson()),
            expectedRejection = BackupRejection.TOO_OLD_TO_RESTORE
        )
    }

    @Test
    fun `rejects a Backup file whose schema is newer than the app`() = databaseTest {
        val newerSchemaVersion: Int = database.openHelper.readableDatabase.version + 1
        assertPreviewRejected(
            bytes = createBackupFile(manifest = createManifest(schemaVersion = newerSchemaVersion).toJson()),
            expectedRejection = BackupRejection.MADE_BY_NEWER_RAIL
        )
    }

    @Test
    fun `rejects a Backup file without a Manifest`() = databaseTest {
        assertPreviewRejected(
            bytes = createBackupFile(manifest = null),
            expectedRejection = BackupRejection.NOT_A_BACKUP
        )
    }

    @Test
    fun `rejects a Backup file with a malformed Manifest`() = databaseTest {
        assertPreviewRejected(
            bytes = createBackupFile(manifest = """{"format_version":1}"""),
            expectedRejection = BackupRejection.MALFORMED_MANIFEST
        )
    }

    @Test
    fun `rejects a Backup file missing the asset entries a Backup file always holds`() = databaseTest {
        assertPreviewRejected(
            bytes = createBackupFile(includeAssetDirectories = false),
            expectedRejection = BackupRejection.TRUNCATED
        )
    }

    @Test
    fun `rejects a Backup file cut on an entry boundary`() = databaseTest {
        val complete: ByteArray = createBackupFile()
        assertPreviewRejected(
            bytes = complete.copyOf(complete.indexOfEntryName(BackupAssetDirectory.FONTS.entryPrefix) - LOCAL_FILE_HEADER_SIZE),
            expectedRejection = BackupRejection.TRUNCATED
        )
    }

    @Test
    fun `rejects a Backup file whose entry escapes it`() = databaseTest {
        assertPreviewRejected(
            bytes = createBackupFile(extraEntries = listOf("../escape.txt" to INPUT_ICON_CONTENT.toByteArray())),
            expectedRejection = BackupRejection.UNSAFE_PATH
        )
    }

    @Test
    fun `rejects a Backup file with an entry whose actual size exceeds the cap`() = databaseTest {
        // ZipOutputStream streams every entry with no declared size, so only the actual bytes can trip the cap.
        assertPreviewRejected(
            bytes = createBackupFile(extraEntries = listOf("icons/big.png" to ByteArray(INPUT_OVERSIZED_ENTRY_SIZE))),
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
            bytes = createBackupFile(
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
            bytes = createBackupFile(extraEntries = listOf("icons/extra.png" to ByteArray(0))),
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
                listOf(
                    PopupItemRecord(ownerKey = INPUT_FAVORITE_KEY, itemKey = INPUT_POPUP_ITEM_KEY, position = INPUT_FAVORITE_POSITION),
                    PopupItemRecord(
                        ownerKey = INPUT_FAVORITE_KEY,
                        itemKey = INPUT_POPUP_SHORTCUT_KEY,
                        position =
                        INPUT_FAVORITE_POSITION + 1
                    )
                ),
                actualRestoredDatabase.getPopupDao().getAllItems()
            )
            assertEquals(
                listOf(PopupHiddenShortcut(ownerKey = INPUT_FAVORITE_KEY, shortcutId = INPUT_HIDDEN_SHORTCUT_ID)),
                actualRestoredDatabase.getPopupDao().observeAllHiddenShortcuts().first()
            )
            assertEquals(PopupSettingsRecord(notificationsEnabled = true), actualRestoredDatabase.getPopupDao().observeSettings().first())
            assertEquals(
                listOf(LaunchableCustomization(key = INPUT_FAVORITE_KEY, name = INPUT_CUSTOM_NAME)),
                actualRestoredDatabase.getLaunchableCustomizationDao().observeAll().first()
            )
            assertEquals(
                listOf(StandaloneShortcutRecord(key = INPUT_STANDALONE_SHORTCUT_KEY, addedAt = 1L)),
                actualRestoredDatabase.getStandaloneShortcutDao().getAll()
            )
            assertEquals(
                listOf(INPUT_POPUP_SHORTCUT_KEY, INPUT_STANDALONE_SHORTCUT_KEY).sorted(),
                actualRestoredDatabase.getRestoredShortcutDao().observeKeys().first()
            )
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
    fun `restores a Backup file from an older schema and marks onboarding complete`() = databaseTest {
        val currentSchemaVersion: Int = database.openHelper.readableDatabase.version
        val olderSchemaVersion: Int = currentSchemaVersion - 1
        createAppDatabaseFromSchema(context = context, name = INPUT_OLD_SCHEMA_DATABASE_NAME, version = olderSchemaVersion) { db ->
            db.execSQL("INSERT INTO ${Settings.TABLE_NAME} (id, icon_pack) VALUES (0, '$INPUT_SETTING_ICON_PACK')")
            db.execSQL(
                "INSERT INTO ${FavoriteRecord.TABLE_NAME} (key, position) VALUES ('$INPUT_FAVORITE_KEY', $INPUT_FAVORITE_POSITION)"
            )
            db.execSQL(
                "INSERT INTO ${StandaloneShortcutRecord.TABLE_NAME} (key, added_at) VALUES ('$INPUT_STANDALONE_SHORTCUT_KEY', 1)"
            )
            db.execSQL(
                "INSERT INTO ${PopupItemRecord.TABLE_NAME} (owner_key, item_key, position) " +
                    "VALUES ('$INPUT_FAVORITE_KEY', '$INPUT_POPUP_SHORTCUT_KEY', $INPUT_FAVORITE_POSITION)"
            )
        }
        val inputOlderDatabaseBytes: ByteArray = context.getDatabasePath(INPUT_OLD_SCHEMA_DATABASE_NAME).readBytes()
        context.deleteDatabase(INPUT_OLD_SCHEMA_DATABASE_NAME)
        val inputLastKnownFile: File = seedLastKnownAppList()
        stubBackupFile(
            bytes = createBackupFile(
                manifest = createManifest(schemaVersion = olderSchemaVersion).toJson(),
                databaseContent = inputOlderDatabaseBytes
            )
        )
        val liveDatabase: AppDatabase = openLiveDatabase()
        val actualRepository: IBackupRepositoryImpl = createRepository(
            restoreSwapper = createSwapper(database = liveDatabase)
        )

        actualRepository.restoreBackup(uri = inputBackupUri)
        finishPendingWork()

        assertEquals(BackupRestoreState.Restored, actualRepository.restoreState.value)
        val actualRestoredDatabase: AppDatabase = openRestoredDatabase()
        try {
            assertEquals(currentSchemaVersion, actualRestoredDatabase.openHelper.readableDatabase.version)
            assertEquals(
                INPUT_SETTING_ICON_PACK,
                actualRestoredDatabase.getSettingsDao().getRow()?.iconPack
            )
            assertEquals(true, actualRestoredDatabase.getSettingsDao().getRow()?.onboardingCompleted)
            assertEquals(
                listOf(FavoriteRecord(key = INPUT_FAVORITE_KEY, position = INPUT_FAVORITE_POSITION)),
                actualRestoredDatabase.favoriteRecords()
            )
            assertEquals(
                listOf(INPUT_POPUP_SHORTCUT_KEY, INPUT_STANDALONE_SHORTCUT_KEY).sorted(),
                actualRestoredDatabase.getRestoredShortcutDao().observeKeys().first()
            )
        } finally {
            actualRestoredDatabase.close()
            context.deleteDatabase(AppDatabase.DATABASE_NAME)
        }
        assertEquals(INPUT_LAST_KNOWN_CONTENT, inputLastKnownFile.readText())
        inputLastKnownFile.delete()
    }

    @Test
    fun `swaps the database before the asset directories`() = databaseTest {
        val liveDatabase: AppDatabase = openRestoredDatabase()
        val currentSchemaVersion: Int = liveDatabase.openHelper.readableDatabase.version
        val moves: MutableList<Pair<File, File>> = mutableListOf()
        val swapper: IRestoreSetupSwapper = createSwapper(
            database = liveDatabase,
            fileMover = RestoreFileMover { source: File, target: File ->
                moves.add(source to target)
                moveFile(source = source, target = target)
            }
        )
        val staging: RestoreStaging = swapper.createStaging()
        createAppDatabaseFromSchema(context = context, name = STAGING_DATABASE_NAME, version = currentSchemaVersion)

        swapper.swapIn(staging = staging, expectedSchemaVersion = currentSchemaVersion)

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
        val liveDatabase: AppDatabase = openRestoredDatabase()
        liveDatabase.getFavoriteDao().add(INPUT_FAVORITE_KEY)
        val currentSchemaVersion: Int = liveDatabase.openHelper.readableDatabase.version
        val liveIconsDirectory: File = BackupAssetDirectory.ICONS.liveDirectory(context)
        val asideIconsDirectory: File = BackupAssetDirectory.ICONS.asideDirectory(context)
        val swapper: IRestoreSetupSwapper = createSwapper(
            database = liveDatabase,
            fileMover = RestoreFileMover { source: File, target: File ->
                if (target == liveIconsDirectory && source != asideIconsDirectory) throw IOException("Blocked the icon install")
                moveFile(source = source, target = target)
            }
        )
        val staging: RestoreStaging = swapper.createStaging()
        createAppDatabaseFromSchema(context = context, name = STAGING_DATABASE_NAME, version = currentSchemaVersion)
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
            swapper.swapIn(staging = staging, expectedSchemaVersion = currentSchemaVersion)
        }.exceptionOrNull()

        assertTrue(actualException is RestoreSwapException)
        assertTrue((actualException as RestoreSwapException).isDatabaseClosed)
        assertTrue(actualException.isRolledBack)
        assertFalse(BackupRestoreFiles.journalFile(context).exists())
        val actualReopenedDatabase: AppDatabase = openRestoredDatabase()
        try {
            assertEquals(
                listOf(FavoriteRecord(key = INPUT_FAVORITE_KEY, position = INPUT_FAVORITE_POSITION)),
                actualReopenedDatabase.favoriteRecords()
            )
        } finally {
            actualReopenedDatabase.close()
            context.deleteDatabase(AppDatabase.DATABASE_NAME)
        }
        assertEquals(INPUT_ICON_CONTENT, File(BackupAssetDirectory.ICONS.liveDirectory(context), TEST_ICON_FILE_NAME).readText())
        assertEquals(INPUT_FONT_CONTENT, File(BackupAssetDirectory.FONTS.liveDirectory(context), TEST_FONT_FILE_NAME).readText())
        staging.delete()
    }

    @Test
    fun `a closed App Database refuses DAO work instead of reopening its file`() = databaseTest {
        val liveDatabase: AppDatabase = openRestoredDatabase(journalMode = RoomDatabase.JournalMode.WRITE_AHEAD_LOGGING)
        liveDatabase.getFavoriteDao().add(INPUT_FAVORITE_KEY)
        val liveDatabaseFile: File = context.getDatabasePath(AppDatabase.DATABASE_NAME)
        assertTrue(File(liveDatabaseFile.path + "-wal").exists())
        liveDatabase.close()

        val actualException: Throwable? = runCatching {
            liveDatabase.getFavoriteDao().add(INPUT_FAVORITE_KEY)
        }.exceptionOrNull()

        assertNotNull(actualException)
        assertFalse(File(liveDatabaseFile.path + "-wal").exists())
        val actualReopenedDatabase: AppDatabase = openRestoredDatabase()
        try {
            assertEquals(
                listOf(FavoriteRecord(key = INPUT_FAVORITE_KEY, position = INPUT_FAVORITE_POSITION)),
                actualReopenedDatabase.favoriteRecords()
            )
        } finally {
            actualReopenedDatabase.close()
            context.deleteDatabase(AppDatabase.DATABASE_NAME)
        }
    }

    @Test
    fun `refuses more backup work once a swap closed the database`() = databaseTest {
        val liveDatabase: AppDatabase = openLiveDatabase()
        liveDatabase.getFavoriteDao().add(INPUT_FAVORITE_KEY)
        stubDownloadsEntry()
        stubStoredDisplayName(name = INPUT_REQUESTED_FILE_NAME)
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
        val actualPreviewException: Throwable? = runCatching { repository.previewBackup(uri = inputBackupUri) }.exceptionOrNull()
        repository.createBackup()
        finishPendingWork()
        repository.restoreBackup(uri = inputBackupUri)
        finishPendingWork()
        assertTrue(actualPreviewException is IllegalStateException)
        assertEquals(BackupState.Failed, repository.state.value)
        assertEquals(BackupRestoreState.Restored, repository.restoreState.value)
        verify(exactly = 1) { mockContentResolver.insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, any()) }
        context.deleteDatabase(AppDatabase.DATABASE_NAME)
    }

    @Test
    fun `keeps the database rows when removing a sidecar fails during the swap`() = databaseTest {
        val liveDatabase: AppDatabase = openRestoredDatabase()
        liveDatabase.getFavoriteDao().add(INPUT_FAVORITE_KEY)
        val currentSchemaVersion: Int = liveDatabase.openHelper.readableDatabase.version
        val liveDatabaseFile: File = context.getDatabasePath(AppDatabase.DATABASE_NAME)
        val inputBlockingSidecar: File = File(liveDatabaseFile.path + "-wal").apply {
            mkdirs()
            File(this, "blocker").writeText(INPUT_DATABASE_CONTENT)
        }
        val swapper: IRestoreSetupSwapper = createSwapper(database = liveDatabase)
        val staging: RestoreStaging = swapper.createStaging()
        createAppDatabaseFromSchema(
            context = context,
            name = STAGING_DATABASE_NAME,
            version = currentSchemaVersion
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
            swapper.swapIn(staging = staging, expectedSchemaVersion = currentSchemaVersion)
        }.exceptionOrNull()

        assertTrue(actualException is RestoreSwapException)
        assertTrue((actualException as RestoreSwapException).isDatabaseClosed)
        assertTrue(actualException.isRolledBack)
        assertFalse(BackupRestoreFiles.journalFile(context).exists())
        inputBlockingSidecar.deleteRecursively()
        val actualReopenedDatabase: AppDatabase = openRestoredDatabase()
        try {
            assertEquals(
                listOf(FavoriteRecord(key = INPUT_FAVORITE_KEY, position = INPUT_FAVORITE_POSITION)),
                actualReopenedDatabase.favoriteRecords()
            )
        } finally {
            actualReopenedDatabase.close()
            context.deleteDatabase(AppDatabase.DATABASE_NAME)
        }
        assertEquals(INPUT_ICON_CONTENT, File(BackupAssetDirectory.ICONS.liveDirectory(context), TEST_ICON_FILE_NAME).readText())
        assertEquals(INPUT_FONT_CONTENT, File(BackupAssetDirectory.FONTS.liveDirectory(context), TEST_FONT_FILE_NAME).readText())
        staging.delete()
    }

    @Test
    fun `fails before swapping when a leftover aside cannot be removed`() = databaseTest {
        val liveDatabase: AppDatabase = openRestoredDatabase()
        liveDatabase.getFavoriteDao().add(INPUT_FAVORITE_KEY)
        val currentSchemaVersion: Int = liveDatabase.openHelper.readableDatabase.version
        val asideDatabaseFile: File = BackupRestoreFiles.asideDatabaseFile(context)
        writeAssetFile(directory = asideDatabaseFile, fileName = TEST_ICON_FILE_NAME, content = INPUT_DATABASE_CONTENT)
        val swapper: IRestoreSetupSwapper = createSwapper(database = liveDatabase)
        val staging: RestoreStaging = swapper.createStaging()
        createAppDatabaseFromSchema(context = context, name = STAGING_DATABASE_NAME, version = currentSchemaVersion)

        val actualException: Throwable? = runCatching {
            swapper.swapIn(staging = staging, expectedSchemaVersion = currentSchemaVersion)
        }.exceptionOrNull()

        assertTrue(actualException is IOException)
        assertFalse(BackupRestoreFiles.journalFile(context).exists())
        assertTrue(asideDatabaseFile.exists())
        assertEquals(
            listOf(FavoriteRecord(key = INPUT_FAVORITE_KEY, position = INPUT_FAVORITE_POSITION)),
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
    fun `reports Failed when a swap failure rolled back before closing the database`() {
        val actualState: BackupRestoreState = RestoreSwapException(
            cause = IOException("Move failed"),
            isDatabaseClosed = false,
            isRolledBack = true
        ).toRestoreState()

        assertEquals(BackupRestoreState.Failed, actualState)
    }

    @Test
    fun `reports SwapFailed when a swap failure closed the database or failed to roll back`() {
        val actualClosedState: BackupRestoreState = RestoreSwapException(
            cause = IOException("Close failed"),
            isDatabaseClosed = true,
            isRolledBack = true
        ).toRestoreState()
        val actualUnrolledBackState: BackupRestoreState = RestoreSwapException(
            cause = IOException("Rollback failed"),
            isDatabaseClosed = false,
            isRolledBack = false
        ).toRestoreState()

        assertEquals(BackupRestoreState.SwapFailed, actualClosedState)
        assertEquals(BackupRestoreState.SwapFailed, actualUnrolledBackState)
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

    /** A repository whose Downloads entry is stubbed for [storedDisplayName], prepared by [prepare]. */
    private fun TestScope.prepareBackup(storedDisplayName: String, prepare: () -> Unit = {}): IBackupRepositoryImpl {
        stubDownloadsEntry()
        stubStoredDisplayName(name = storedDisplayName)
        prepare()
        return createRepository()
    }

    /** Writes a Backup file through [stubDownloadsEntry] under [storedDisplayName] and returns the repository that wrote it. */
    private fun TestScope.exportBackup(storedDisplayName: String): IBackupRepositoryImpl =
        writeBackup(storedDisplayName = storedDisplayName) { createBackup() }

    /** Writes a Backup file through [stubDownloadsEntry] under [storedDisplayName] by [write], after [prepare]. */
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

    private suspend fun TestScope.assertPreviewRejected(
        bytes: ByteArray,
        expectedRejection: BackupRejection,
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
        val actualResult: BackupPreviewResult = repository.previewBackup(uri = inputBackupUri)
        assertEquals(BackupPreviewResult.Rejected(rejection = expectedRejection), actualResult)
        assertStoredSetup()
    }

    private suspend fun seedSetup() {
        seedFavorite(key = INPUT_FAVORITE_KEY, position = INPUT_FAVORITE_POSITION)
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
        seedFavorite(key = INPUT_FAVORITE_KEY, position = INPUT_FAVORITE_POSITION)
        database.getFolderDao().insert(FolderRecord(id = INPUT_FOLDER_ID))
        database.getPopupDao().appendItems(
            ownerKey = INPUT_FAVORITE_KEY,
            itemKeys = listOf(INPUT_POPUP_ITEM_KEY, INPUT_POPUP_SHORTCUT_KEY)
        )
        database.getPopupDao().setShortcutHidden(
            ownerKey = INPUT_FAVORITE_KEY,
            shortcutId = INPUT_HIDDEN_SHORTCUT_ID,
            hidden = true
        )
        database.getPopupDao().upsertSettings(PopupSettingsRecord(notificationsEnabled = true))
        database.getLaunchableCustomizationDao().setName(key = INPUT_FAVORITE_KEY, name = INPUT_CUSTOM_NAME)
        database.getStandaloneShortcutDao().insert(
            StandaloneShortcutRecord(key = INPUT_STANDALONE_SHORTCUT_KEY, addedAt = 1L)
        )
        database.getWidgetAreaDao().insertPlace(
            WidgetPlaceRecord(
                id = INPUT_WIDGET_PLACE_ID,
                position = INPUT_WIDGET_PLACE_POSITION,
                heightDp = INPUT_WIDGET_HEIGHT_DP
            )
        )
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
        fileMover: RestoreFileMover = RestoreFileMover(::moveFile)
    ): IRestoreSetupSwapper = IRestoreSetupSwapperImpl(
        context = context,
        database = database,
        dispatcher = databaseDispatcher,
        fileMover = fileMover
    )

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
        assertEquals(
            listOf(FavoriteRecord(key = INPUT_FAVORITE_KEY, position = INPUT_FAVORITE_POSITION)),
            storedDatabase.favoriteRecords()
        )
        assertEquals(listOf(FolderRecord(id = INPUT_FOLDER_ID)), storedDatabase.getFolderDao().observeAll().first())
        assertEquals(expectedPlaces, storedDatabase.getWidgetAreaDao().observePlaces().first())
        assertEquals(expectedWidgets, storedDatabase.getWidgetAreaDao().observeWidgets().first())
        assertEquals(expectedSettings, storedDatabase.getSettingsDao().getRow())
        assertEquals(
            INPUT_ICON_CONTENT,
            File(BackupAssetDirectory.ICONS.liveDirectory(context), TEST_ICON_FILE_NAME).readText()
        )
        assertEquals(
            INPUT_FONT_CONTENT,
            File(privateFontDirectory(context = context), TEST_FONT_FILE_NAME).readText()
        )
    }

    private suspend fun AppDatabase.favoriteRecords(): List<FavoriteRecord> = getFavoriteDao().observeAll().first()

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

    private fun createBackupFile(
        manifest: String? = createManifest().toJson(),
        databaseContent: ByteArray = INPUT_DATABASE_CONTENT.toByteArray(Charsets.UTF_8),
        includeAssetDirectories: Boolean = true,
        extraEntries: List<Pair<String, ByteArray>> = emptyList()
    ): ByteArray = createZip(
        entries = buildList {
            manifest?.let { content -> add(BackupFileFormat.MANIFEST_ENTRY to content.toByteArray(Charsets.UTF_8)) }
            add(BackupFileFormat.DATABASE_ENTRY to databaseContent)
            if (includeAssetDirectories) {
                add(BackupAssetDirectory.ICONS.entryPrefix to ByteArray(0))
                add(BackupAssetDirectory.FONTS.entryPrefix to ByteArray(0))
            }
            addAll(extraEntries)
        }
    )

    private fun createZip(entries: List<Pair<String, ByteArray>>): ByteArray {
        val zipOutput: ByteArrayOutputStream = ByteArrayOutputStream()
        ZipOutputStream(zipOutput).use { zip ->
            entries.forEach { (name, content) ->
                zip.putNextEntry(ZipEntry(name))
                zip.write(content)
                zip.closeEntry()
            }
        }
        return zipOutput.toByteArray()
    }

    /** The offset of [entryName]'s local header in this Backup file, before its entry data. */
    private fun ByteArray.indexOfEntryName(entryName: String): Int =
        toString(Charsets.ISO_8859_1).indexOf(entryName) - LOCAL_FILE_HEADER_SIZE

    private fun TestScope.createRepository(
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
        backupFileReader = IBackupFileReaderImpl(
            database = database,
            maxEntrySizeBytes = maxEntrySizeBytes,
            maxEntryCount = maxEntryCount,
            maxTotalSizeBytes = maxTotalSizeBytes
        ),
        backupFileWriter = IBackupFileWriterImpl(
            context = context,
            database = database,
            railVersionCode = INPUT_RAIL_VERSION_CODE
        ),
        scope = backgroundScope,
        dateTimeZone = ZoneId.of("UTC"),
        dispatcher = databaseDispatcher
    )

    private fun assertBackupDatabase(bytes: ByteArray, expectedSchemaVersion: Int) {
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
