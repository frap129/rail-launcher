package core.data.backup

import android.content.ContentValues
import android.content.Context
import android.net.Uri
import android.os.Environment
import android.provider.MediaStore
import core.data.time.IClockSource
import java.io.IOException
import java.io.InputStream
import java.io.OutputStream
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale
import java.util.concurrent.atomic.AtomicBoolean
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
private val BACKUP_FILE_NAME_FORMATTER: DateTimeFormatter = DateTimeFormatter.ofPattern("yyyy-MM-dd-HHmmss", Locale.ROOT)

class IBackupRepositoryImpl(
    private val context: Context,
    private val clockSource: IClockSource,
    private val restoreSwapper: IRestoreSetupSwapper,
    private val backupFileReader: IBackupFileReader,
    private val backupFileWriter: IBackupFileWriter,
    private val scope: CoroutineScope,
    private val dateTimeZone: ZoneId = ZoneId.systemDefault(),
    private val dispatcher: CoroutineDispatcher = Dispatchers.IO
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

    /** Runs one Backup file operation at a time, refusing a second while one runs. */
    private fun <T : Any> runBackupOperation(operation: BackupOperation<T>, block: suspend () -> Unit) {
        if (isWaitingForRestart()) {
            operation.onWaitingForRestart?.invoke()
            return
        }
        if (!isBusy.compareAndSet(false, true)) {
            Timber.w("A Backup file is already being written or restored")
            return
        }
        operation.state.value = operation.running
        scope.launch(dispatcher) {
            try {
                block()
            } catch (exception: CancellationException) {
                throw exception
            } catch (exception: Exception) {
                Timber.e(exception, operation.failureMessage)
                operation.state.value = operation.failed
            } finally {
                if (operation.state.value == operation.running) operation.state.value = operation.failed
                isBusy.set(false)
            }
        }
    }

    /** Writes a Backup file, asking the UI to share it when [share] is set. */
    private fun writeBackup(share: Boolean) = runBackupOperation(
        operation = BackupOperation(
            state = backupState,
            running = BackupState.Running,
            failed = BackupState.Failed,
            failureMessage = "Could not create the Backup file",
            onWaitingForRestart = { backupState.value = BackupState.Failed }
        )
    ) {
        val written: WrittenBackup? = writeBackupToDownloads()
        backupState.value = if (written == null) {
            BackupState.Failed
        } else {
            BackupState.Written(displayName = written.displayName)
        }
        if (written != null && share) publishShareRequest(written = written)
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
                input.use { stream -> backupFileReader.read(input = stream, extractor = null) }.toPreviewResult()
            } catch (exception: CancellationException) {
                throw exception
            } catch (exception: Exception) {
                Timber.w(exception, "Could not read the Backup file")
                BackupPreviewResult.Rejected(rejection = BackupRejection.NOT_A_BACKUP)
            }
        }
    }

    override fun restoreBackup(uri: Uri) = runBackupOperation(
        operation = BackupOperation(
            state = backupRestoreState,
            running = BackupRestoreState.Running,
            failed = BackupRestoreState.Failed,
            failureMessage = "Could not restore the Backup file"
        )
    ) {
        try {
            when (val outcome: RestoreOutcome = restoreBackupFile(uri = uri)) {
                RestoreOutcome.Restored -> {
                    isDatabaseClosedAfterRestore.set(true)
                    backupRestoreState.value = BackupRestoreState.Restored
                }

                is RestoreOutcome.Rejected -> backupRestoreState.value = BackupRestoreState.Rejected(rejection = outcome.rejection)

                RestoreOutcome.Failed -> backupRestoreState.value = BackupRestoreState.Failed
            }
        } catch (exception: RestoreSwapException) {
            if (exception.isDatabaseClosed) isDatabaseClosedAfterRestore.set(true)
            Timber.e(exception, "Could not swap in the restored setup")
            backupRestoreState.value = exception.toRestoreState()
        }
    }

    /** Reads, stages and swaps in the Backup file [uri], leaving the live setup untouched until the swap. */
    private suspend fun restoreBackupFile(uri: Uri): RestoreOutcome {
        val staging: RestoreStaging = restoreSwapper.createStaging()
        try {
            val input: InputStream = context.contentResolver.openInputStream(uri) ?: return RestoreOutcome.Failed
            val read: BackupFileRead = input.use { stream ->
                backupFileReader.read(input = stream, extractor = staging.extractor())
            }
            val ready: BackupFileRead.Ready = when (read) {
                is BackupFileRead.Ready -> read
                is BackupFileRead.Rejected -> return RestoreOutcome.Rejected(rejection = read.rejection)
            }
            restoreSwapper.swapIn(staging = staging, expectedSchemaVersion = ready.databaseSchemaVersion)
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
            output.use { stream -> backupFileWriter.write(output = stream, createdAt = createdAt) }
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
        put(MediaStore.Downloads.MIME_TYPE, BackupFileFormat.MIME_TYPE)
        put(MediaStore.Downloads.RELATIVE_PATH, Environment.DIRECTORY_DOWNLOADS)
        put(MediaStore.Downloads.IS_PENDING, 1)
    }

    private fun completedDownloadValues(): ContentValues = ContentValues().apply {
        put(MediaStore.Downloads.IS_PENDING, 0)
    }
}

/**
 * The state one Backup file operation reports through: it starts [running] and ends [failed]
 * unless it set a result of its own, and a request made after a Restore closed the database calls
 * [onWaitingForRestart] when one is set.
 */
private class BackupOperation<T : Any>(
    val state: MutableStateFlow<T>,
    val running: T,
    val failed: T,
    val failureMessage: String,
    val onWaitingForRestart: (() -> Unit)? = null
)

/** The Downloads entry a successful Backup write produced, with the content URI a share request carries. */
private data class WrittenBackup(val displayName: String, val contentUri: Uri)

/** How a Restore ended before the caller restarts Rail. */
private sealed interface RestoreOutcome {
    data object Restored : RestoreOutcome

    data class Rejected(val rejection: BackupRejection) : RestoreOutcome

    data object Failed : RestoreOutcome
}

/** A Backup file read as the public preview result. */
private fun BackupFileRead.toPreviewResult(): BackupPreviewResult = when (this) {
    is BackupFileRead.Ready -> BackupPreviewResult.Ready(preview = preview)
    is BackupFileRead.Rejected -> BackupPreviewResult.Rejected(rejection = rejection)
}

/** The terminal Restore state for a failed swap, distinguishing a safe failure from one that needs a restart. */
internal fun RestoreSwapException.toRestoreState(): BackupRestoreState =
    if (isDatabaseClosed || !isRolledBack) BackupRestoreState.SwapFailed else BackupRestoreState.Failed

/** The Downloads name of a Backup file created at [createdAt], including its extension. */
private fun backupFileName(createdAt: Instant, zoneId: ZoneId): String =
    BACKUP_FILE_NAME_PREFIX + BACKUP_FILE_NAME_FORMATTER.withZone(zoneId).format(createdAt) + BackupFileFormat.FILE_EXTENSION
