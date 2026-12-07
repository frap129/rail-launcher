package core.data.backup

import android.content.ContentValues
import android.content.Context
import android.database.sqlite.SQLiteDatabase
import android.net.Uri
import android.os.Environment
import android.provider.MediaStore
import core.data.favorites.FavoriteRecord
import core.data.folders.FolderRecord
import core.data.room.AppDatabase
import core.data.time.IClockSource
import core.data.widgets.WidgetRecord
import java.io.BufferedInputStream
import java.io.BufferedOutputStream
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.IOException
import java.io.InputStream
import java.io.OutputStream
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale
import java.util.concurrent.atomic.AtomicBoolean
import java.util.zip.ZipEntry
import java.util.zip.ZipInputStream
import java.util.zip.ZipOutputStream
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import timber.log.Timber

private const val BACKUP_FILE_NAME_PREFIX: String = "rail-backup-"
private const val SNAPSHOT_FILE_PREFIX: String = "rail-backup-snapshot-"
private const val SNAPSHOT_FILE_SUFFIX: String = ".db"
private const val ENTRY_BUFFER_SIZE: Int = 8 * 1024
private const val MAX_MANIFEST_SIZE_BYTES: Long = 1024L * 1024L
private val WINDOWS_DRIVE_PREFIX: Regex = Regex("^[A-Za-z]:")
private val BACKUP_FILE_NAME_FORMATTER: DateTimeFormatter = DateTimeFormatter.ofPattern("yyyy-MM-dd-HHmmss", Locale.ROOT)

class IBackupRepositoryImpl(
    private val context: Context,
    private val database: AppDatabase,
    private val clockSource: IClockSource,
    private val railVersionCode: Long,
    private val restoreSwapper: IRestoreSetupSwapper,
    private val scope: CoroutineScope,
    private val dateTimeZone: ZoneId = ZoneId.systemDefault(),
    private val dispatcher: CoroutineDispatcher = Dispatchers.IO,
    private val maxEntrySizeBytes: Long = BackupArchive.MAX_ENTRY_SIZE_BYTES,
    private val maxEntryCount: Int = BackupArchive.MAX_ENTRY_COUNT,
    private val maxTotalSizeBytes: Long = BackupArchive.MAX_TOTAL_SIZE_BYTES
) : IBackupRepository {
    private val backupState: MutableStateFlow<BackupState> = MutableStateFlow(BackupState.Idle)
    private val backupRestoreState: MutableStateFlow<BackupRestoreState> = MutableStateFlow(BackupRestoreState.Idle)
    private val shareRequestsStream: MutableSharedFlow<BackupShareRequest> = MutableSharedFlow(extraBufferCapacity = 1)
    private val isBusy: AtomicBoolean = AtomicBoolean(false)

    /** Whether a Restore closed the live database, which only a restart reopens. */
    private val isDatabaseClosedAfterRestore: AtomicBoolean = AtomicBoolean(false)

    override val state: StateFlow<BackupState> = backupState.asStateFlow()

    override val shareRequests: Flow<BackupShareRequest> = shareRequestsStream.asSharedFlow()

    override val restoreState: StateFlow<BackupRestoreState> = backupRestoreState.asStateFlow()

    override fun createBackup() = writeBackup(share = false)

    override fun shareBackup() = writeBackup(share = true)

    override fun reportShareFailure() {
        backupState.value = BackupState.ShareFailed
    }

    /** Writes a Backup file, asking the UI to share it when [share] is set. */
    private fun writeBackup(share: Boolean) {
        if (isWaitingForRestart()) {
            backupState.value = BackupState.Failed
            return
        }
        if (!isBusy.compareAndSet(false, true)) {
            Timber.w("A Backup file is already being written or restored")
            return
        }
        backupState.value = BackupState.Running
        scope.launch(dispatcher) {
            try {
                val written: WrittenBackup? = writeBackupToDownloads()
                backupState.value = if (written == null) {
                    BackupState.Failed
                } else {
                    BackupState.Written(displayName = written.displayName)
                }
                if (written != null && share) publishShareRequest(written = written)
            } catch (exception: CancellationException) {
                throw exception
            } catch (exception: Exception) {
                Timber.e(exception, "Could not create the Backup file")
                backupState.value = BackupState.Failed
            } finally {
                if (backupState.value == BackupState.Running) backupState.value = BackupState.Failed
                isBusy.set(false)
            }
        }
    }

    /** Delivers [written] to the UI only while it listens, so a share never opens for an earlier tap. */
    private fun publishShareRequest(written: WrittenBackup) {
        if (shareRequestsStream.subscriptionCount.value == 0) {
            Timber.w("Dropped the Backup file's share request because no UI is listening")
            return
        }
        val request: BackupShareRequest = BackupShareRequest(contentUri = written.contentUri)
        if (!shareRequestsStream.tryEmit(request)) Timber.w("Could not deliver the Backup file's share request")
    }

    /** Refuses Backup work once a Restore closed the live database, which only a restart reopens. */
    private fun isWaitingForRestart(): Boolean {
        if (!isDatabaseClosedAfterRestore.get()) return false
        Timber.w("The App Database is closed after a Restore; waiting for Rail to restart")
        return true
    }

    /** Fails rather than letting a Backup operation reopen the database a Restore closed. */
    private fun checkDatabaseIsOpen() {
        if (isDatabaseClosedAfterRestore.get()) throw IllegalStateException("The App Database is closed after a Restore")
    }

    override suspend fun previewBackup(uri: Uri): BackupPreviewResult {
        checkDatabaseIsOpen()
        return withContext(dispatcher) {
            try {
                val input: InputStream = context.contentResolver.openInputStream(uri)
                    ?: return@withContext BackupPreviewResult.Rejected(rejection = BackupRejection.NOT_A_BACKUP)
                val read: BackupArchiveRead = input.use { stream -> readBackup(input = stream, extractor = null) }
                read.toPreviewResult()
            } catch (exception: CancellationException) {
                throw exception
            } catch (exception: Exception) {
                Timber.w(exception, "Could not read the Backup file")
                BackupPreviewResult.Rejected(rejection = BackupRejection.NOT_A_BACKUP)
            }
        }
    }

    override fun restoreBackup(uri: Uri) {
        if (isWaitingForRestart()) return
        if (!isBusy.compareAndSet(false, true)) {
            Timber.w("A Backup file is already being written or restored")
            return
        }
        backupRestoreState.value = BackupRestoreState.Running
        scope.launch(dispatcher) {
            try {
                when (val outcome: RestoreOutcome = restoreBackupFile(uri = uri)) {
                    RestoreOutcome.Restored -> {
                        isDatabaseClosedAfterRestore.set(true)
                        backupRestoreState.value = BackupRestoreState.Restored
                    }

                    is RestoreOutcome.Rejected -> backupRestoreState.value = BackupRestoreState.Rejected(rejection = outcome.rejection)

                    RestoreOutcome.Failed -> backupRestoreState.value = BackupRestoreState.Failed
                }
            } catch (exception: CancellationException) {
                throw exception
            } catch (exception: RestoreSwapException) {
                if (exception.isDatabaseClosed) isDatabaseClosedAfterRestore.set(true)
                Timber.e(exception, "Could not swap in the restored setup")
                backupRestoreState.value = exception.toRestoreState()
            } catch (exception: Exception) {
                Timber.e(exception, "Could not restore the Backup file")
                backupRestoreState.value = BackupRestoreState.Failed
            } finally {
                if (backupRestoreState.value == BackupRestoreState.Running) {
                    backupRestoreState.value = BackupRestoreState.Failed
                }
                isBusy.set(false)
            }
        }
    }

    /**
     * Reads and validates every entry of the archive in [input], optionally writing non-Manifest
     * entries through [extractor].
     */
    private fun readBackup(input: InputStream, extractor: BackupEntryExtractor?): BackupArchiveRead {
        var hasReadEntry: Boolean = false
        var manifest: BackupManifest? = null
        var hasDatabaseEntry: Boolean = false
        var hasIconsEntry: Boolean = false
        var hasFontsEntry: Boolean = false
        var entryCount: Int = 0
        var totalEntryBytes: Long = 0L
        try {
            ZipInputStream(BufferedInputStream(input)).use { zip ->
                while (true) {
                    val entry: ZipEntry = zip.nextEntry ?: break
                    hasReadEntry = true
                    entryCount++
                    if (entryCount > maxEntryCount) {
                        return BackupArchiveRead.Rejected(rejection = BackupRejection.TOO_LARGE)
                    }
                    val name: String = entry.name
                    if (!name.isSafeArchiveEntryName()) {
                        return BackupArchiveRead.Rejected(rejection = BackupRejection.UNSAFE_PATH)
                    }
                    if (!name.isBackupEntry()) {
                        return BackupArchiveRead.Rejected(rejection = BackupRejection.NOT_A_BACKUP)
                    }
                    val entrySizeLimit: Long = if (name == BackupArchive.MANIFEST_ENTRY) {
                        MAX_MANIFEST_SIZE_BYTES
                    } else {
                        maxEntrySizeBytes
                    }
                    val remainingTotalSize: Long = maxTotalSizeBytes - totalEntryBytes
                    val effectiveLimit: Long = minOf(entrySizeLimit, remainingTotalSize)
                    val rejectedSize: BackupRejection = if (entrySizeLimit <= remainingTotalSize) {
                        BackupRejection.ENTRY_TOO_LARGE
                    } else {
                        BackupRejection.TOO_LARGE
                    }
                    if (entry.size > effectiveLimit) {
                        return BackupArchiveRead.Rejected(rejection = rejectedSize)
                    }
                    val manifestContent: ByteArrayOutputStream? = if (name == BackupArchive.MANIFEST_ENTRY) {
                        ByteArrayOutputStream()
                    } else {
                        null
                    }
                    val entryOutput: OutputStream? = manifestContent ?: extractor?.open(entryName = name)
                    val bytesRead: Long = try {
                        zip.copyEntry(output = entryOutput, limit = effectiveLimit)
                    } finally {
                        if (manifestContent == null) entryOutput?.close()
                    } ?: return BackupArchiveRead.Rejected(rejection = rejectedSize)
                    totalEntryBytes += bytesRead
                    zip.closeEntry()
                    if (manifestContent != null) {
                        val parsedManifest: BackupManifest? = manifestContent.toByteArray().toString(Charsets.UTF_8)
                            .let(BackupManifest::fromJson)
                        if (parsedManifest == null) {
                            return BackupArchiveRead.Rejected(rejection = BackupRejection.MALFORMED_MANIFEST)
                        }
                        if (parsedManifest.formatVersion > BackupManifest.CURRENT_FORMAT_VERSION) {
                            return BackupArchiveRead.Rejected(rejection = BackupRejection.MADE_BY_NEWER_RAIL)
                        }
                        manifest = parsedManifest
                    }
                    when (name) {
                        BackupArchive.DATABASE_ENTRY -> hasDatabaseEntry = true
                        BackupAssetDirectory.ICONS.entryPrefix -> hasIconsEntry = true
                        BackupAssetDirectory.FONTS.entryPrefix -> hasFontsEntry = true
                    }
                }
            }
        } catch (exception: IOException) {
            Timber.w(exception, "Could not read the Backup file's archive")
            return BackupArchiveRead.Rejected(
                rejection = if (hasReadEntry) BackupRejection.TRUNCATED else BackupRejection.NOT_A_BACKUP
            )
        }
        return validateBackup(
            manifest = manifest,
            hasRequiredEntries = hasDatabaseEntry && hasIconsEntry && hasFontsEntry
        )
    }

    /** Validates the archive's Manifest against this Rail and reports what the Backup file holds. */
    private fun validateBackup(manifest: BackupManifest?, hasRequiredEntries: Boolean): BackupArchiveRead {
        val backupManifest: BackupManifest = manifest
            ?: return BackupArchiveRead.Rejected(rejection = BackupRejection.NOT_A_BACKUP)
        if (!hasRequiredEntries) return BackupArchiveRead.Rejected(rejection = BackupRejection.TRUNCATED)
        val currentSchemaVersion: Int = database.openHelper.readableDatabase.version
        if (backupManifest.databaseSchemaVersion > currentSchemaVersion) {
            return BackupArchiveRead.Rejected(rejection = BackupRejection.MADE_BY_NEWER_RAIL)
        }
        if (backupManifest.databaseSchemaVersion < oldestRestorableSchemaVersion(currentSchemaVersion)) {
            return BackupArchiveRead.Rejected(rejection = BackupRejection.TOO_OLD_TO_RESTORE)
        }
        if (backupManifest.formatVersion != BackupManifest.CURRENT_FORMAT_VERSION) {
            return BackupArchiveRead.Rejected(rejection = BackupRejection.MALFORMED_MANIFEST)
        }
        return BackupArchiveRead.Ready(manifest = backupManifest)
    }

    /** Reads, stages and swaps in the Backup file [uri], leaving the live setup untouched until the swap. */
    private suspend fun restoreBackupFile(uri: Uri): RestoreOutcome {
        val staging: RestoreStaging = restoreSwapper.createStaging()
        try {
            val input: InputStream = context.contentResolver.openInputStream(uri) ?: return RestoreOutcome.Failed
            val read: BackupArchiveRead = input.use { stream ->
                readBackup(input = stream, extractor = staging.extractor())
            }
            val ready: BackupArchiveRead.Ready = when (read) {
                is BackupArchiveRead.Ready -> read
                is BackupArchiveRead.Rejected -> return RestoreOutcome.Rejected(rejection = read.rejection)
            }
            restoreSwapper.swapIn(staging = staging, expectedSchemaVersion = ready.manifest.databaseSchemaVersion)
            return RestoreOutcome.Restored
        } finally {
            // A journal means a failed rollback still needs startup recovery, which needs the staging.
            if (!BackupRestoreFiles.journalFile(context).exists()) staging.delete()
        }
    }

    /** Writes the Backup file to Downloads and returns it, or null when it could not be written. */
    private fun writeBackupToDownloads(): WrittenBackup? {
        val createdAt: Instant = clockSource.now()
        val requestedName: String = backupFileName(createdAt = createdAt, zoneId = dateTimeZone)
        val uri: Uri? = try {
            context.contentResolver.insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, pendingDownloadValues(displayName = requestedName))
        } catch (exception: Exception) {
            Timber.e(exception, "Could not create the Backup file's Downloads entry")
            null
        }
        if (uri == null) return null
        return try {
            val output: OutputStream = context.contentResolver.openOutputStream(uri)
                ?: throw IOException("Downloads offered no output stream")
            output.use { stream -> writeArchive(output = stream, createdAt = createdAt) }
            context.contentResolver.update(uri, completedDownloadValues(), null, null)
            WrittenBackup(
                displayName = storedDisplayName(uri = uri, requestedName = requestedName),
                contentUri = uri
            )
        } catch (exception: CancellationException) {
            deleteDownload(uri = uri)
            throw exception
        } catch (exception: Exception) {
            Timber.e(exception, "Could not write the Backup file")
            deleteDownload(uri = uri)
            null
        }
    }

    /** Writes the archive to [output] and closes it. */
    private fun writeArchive(output: OutputStream, createdAt: Instant) {
        val snapshot: File = File.createTempFile(SNAPSHOT_FILE_PREFIX, SNAPSHOT_FILE_SUFFIX, context.cacheDir)
        snapshot.delete()
        try {
            database.openHelper.writableDatabase.execSQL("VACUUM INTO ?", arrayOf<Any>(snapshot.absolutePath))
            ZipOutputStream(BufferedOutputStream(output)).use { zip ->
                zip.writeEntry(
                    name = BackupArchive.MANIFEST_ENTRY,
                    content = createManifest(createdAt = createdAt, snapshot = snapshot).toJson().toByteArray(Charsets.UTF_8)
                )
                zip.putNextEntry(ZipEntry(BackupArchive.DATABASE_ENTRY))
                snapshot.inputStream().use { input -> input.copyTo(zip) }
                zip.closeEntry()
                BackupAssetDirectory.entries.forEach { asset ->
                    zip.writeDirectory(
                        directory = asset.liveDirectory(context),
                        entryPrefix = asset.entryPrefix,
                        excludedSuffix = asset.excludedSuffix
                    )
                }
            }
        } finally {
            snapshot.delete()
        }
    }

    /** Reads the Manifest's values from the [snapshot] file, so they describe the archived database and not the live one. */
    private fun createManifest(createdAt: Instant, snapshot: File): BackupManifest {
        val snapshotDatabase: SQLiteDatabase = SQLiteDatabase.openDatabase(snapshot.path, null, SQLiteDatabase.OPEN_READONLY)
        return try {
            BackupManifest(
                formatVersion = BackupManifest.CURRENT_FORMAT_VERSION,
                railVersionCode = railVersionCode,
                databaseSchemaVersion = snapshotDatabase.version,
                createdAt = createdAt,
                counts = BackupCounts(
                    favorites = snapshotDatabase.countRows(tableName = FavoriteRecord.TABLE_NAME),
                    folders = snapshotDatabase.countRows(tableName = FolderRecord.TABLE_NAME),
                    widgets = snapshotDatabase.countRows(tableName = WidgetRecord.TABLE_NAME)
                )
            )
        } finally {
            snapshotDatabase.close()
        }
    }

    /** The name Downloads stored for [uri], which may differ from [requestedName] when it resolved a collision. */
    private fun storedDisplayName(uri: Uri, requestedName: String): String {
        val storedName: String? = try {
            context.contentResolver.query(uri, arrayOf(MediaStore.Downloads.DISPLAY_NAME), null, null, null)?.use { cursor ->
                if (cursor.moveToFirst()) cursor.getString(0) else null
            }
        } catch (exception: Exception) {
            Timber.w(exception, "Could not read the Backup file's Downloads name")
            null
        }
        if (storedName.isNullOrBlank()) {
            Timber.w("Downloads did not return the Backup file's name")
            return requestedName
        }
        return storedName
    }

    /** Removes a partial Downloads entry without letting its own failure leave the backup Running. */
    private fun deleteDownload(uri: Uri) {
        try {
            context.contentResolver.delete(uri, null, null)
        } catch (exception: Exception) {
            Timber.w(exception, "Could not remove the incomplete Backup file")
        }
    }

    private fun pendingDownloadValues(displayName: String): ContentValues = ContentValues().apply {
        put(MediaStore.Downloads.DISPLAY_NAME, displayName)
        put(MediaStore.Downloads.MIME_TYPE, BackupArchive.MIME_TYPE)
        put(MediaStore.Downloads.RELATIVE_PATH, Environment.DIRECTORY_DOWNLOADS)
        put(MediaStore.Downloads.IS_PENDING, 1)
    }

    private fun completedDownloadValues(): ContentValues = ContentValues().apply {
        put(MediaStore.Downloads.IS_PENDING, 0)
    }
}

/** The Downloads entry a successful Backup write produced, with the content URI a share request carries. */
private data class WrittenBackup(val displayName: String, val contentUri: Uri)

/** What an archive read found, before the public preview or a Restore uses it. */
private sealed interface BackupArchiveRead {
    data class Ready(val manifest: BackupManifest) : BackupArchiveRead

    data class Rejected(val rejection: BackupRejection) : BackupArchiveRead
}

/** How a Restore ended before the caller restarts Rail. */
private sealed interface RestoreOutcome {
    data object Restored : RestoreOutcome

    data class Rejected(val rejection: BackupRejection) : RestoreOutcome

    data object Failed : RestoreOutcome
}

/** Opens a staged entry's output stream, or null for a directory marker or a file a Restore skips. */
internal fun interface BackupEntryExtractor {
    fun open(entryName: String): OutputStream?
}

/** An archive read as the public preview result. */
private fun BackupArchiveRead.toPreviewResult(): BackupPreviewResult = when (this) {
    is BackupArchiveRead.Ready -> BackupPreviewResult.Ready(preview = manifest.toPreview())
    is BackupArchiveRead.Rejected -> BackupPreviewResult.Rejected(rejection = rejection)
}

/** The terminal Restore state for a failed swap, distinguishing a safe failure from one that needs a restart. */
internal fun RestoreSwapException.toRestoreState(): BackupRestoreState =
    if (isDatabaseClosed || !isRolledBack) BackupRestoreState.SwapFailed else BackupRestoreState.Failed

/** The number of rows in [tableName], as the archived database stores them. */
internal fun SQLiteDatabase.countRows(tableName: String): Int = rawQuery("SELECT COUNT(*) FROM $tableName", null).use { cursor ->
    if (cursor.moveToFirst()) cursor.getInt(0) else 0
}

/** The Downloads name of a Backup file created at [createdAt], including its extension. */
private fun backupFileName(createdAt: Instant, zoneId: ZoneId): String =
    BACKUP_FILE_NAME_PREFIX + BACKUP_FILE_NAME_FORMATTER.withZone(zoneId).format(createdAt) + BackupArchive.FILE_EXTENSION

/** Whether this entry name stays inside the archive instead of escaping it. */
private fun String.isSafeArchiveEntryName(): Boolean {
    if (isEmpty() || startsWith('/') || contains('\\')) return false
    val withoutTrailingSlash: String = removeSuffix("/")
    if (withoutTrailingSlash.isEmpty()) return false
    val segments: List<String> = withoutTrailingSlash.split('/')
    if (segments.any { segment -> segment.isEmpty() || segment == ".." }) return false
    return !WINDOWS_DRIVE_PREFIX.matches(segments.first())
}

/** Whether this entry name is a part a Backup file may hold. */
private fun String.isBackupEntry(): Boolean = this == BackupArchive.MANIFEST_ENTRY ||
    this == BackupArchive.DATABASE_ENTRY ||
    startsWith(BackupAssetDirectory.ICONS.entryPrefix) ||
    startsWith(BackupAssetDirectory.FONTS.entryPrefix)

/** Reads this entry to its end, writing at most [limit] bytes to [output]; null once the entry grows past [limit]. */
private fun ZipInputStream.copyEntry(output: OutputStream?, limit: Long): Long? {
    val buffer: ByteArray = ByteArray(ENTRY_BUFFER_SIZE)
    var total: Long = 0L
    while (true) {
        val count: Int = read(buffer)
        if (count < 0) return total
        total += count
        if (total > limit) return null
        output?.write(buffer, 0, count)
    }
}

private fun ZipOutputStream.writeEntry(name: String, content: ByteArray) {
    putNextEntry(ZipEntry(name))
    write(content)
    closeEntry()
}

/** Writes the [entryPrefix] entry and every file in [directory] under it, except names ending in [excludedSuffix]. */
private fun ZipOutputStream.writeDirectory(directory: File, entryPrefix: String, excludedSuffix: String? = null) {
    putNextEntry(ZipEntry(entryPrefix))
    closeEntry()
    directory.listFiles().orEmpty()
        .filter { file -> file.isFile && (excludedSuffix == null || !file.name.endsWith(excludedSuffix)) }
        .sortedBy { file -> file.name }
        .forEach { file ->
            putNextEntry(ZipEntry(entryPrefix + file.name))
            file.inputStream().use { input -> input.copyTo(this) }
            closeEntry()
        }
}
