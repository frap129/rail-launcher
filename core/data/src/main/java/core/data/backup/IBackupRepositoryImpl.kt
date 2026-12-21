package core.data.backup

import android.content.Context
import android.net.Uri
import core.data.files.DownloadsFileSpec
import core.data.files.ExportedFile
import core.data.files.FileExportRunner
import core.data.files.FileShareRequest
import core.data.files.IDownloadsFileWriter
import core.data.time.IClockSource
import java.io.InputStream
import java.time.Instant
import java.util.concurrent.atomic.AtomicBoolean
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.withContext
import timber.log.Timber

private const val BACKUP_FILE_NAME_PREFIX: String = "rail-backup-"

class IBackupRepositoryImpl(
    private val context: Context,
    private val clockSource: IClockSource,
    private val restoreSwapper: IRestoreSetupSwapper,
    private val backupFileReader: IBackupFileReader,
    private val backupFileWriter: IBackupFileWriter,
    private val downloadsFileWriter: IDownloadsFileWriter,
    private val scope: CoroutineScope,
    private val dispatcher: CoroutineDispatcher = Dispatchers.IO
) : IBackupRepository {
    private val backupState: MutableStateFlow<BackupState> = MutableStateFlow(BackupState.Idle)
    private val backupRestoreState: MutableStateFlow<BackupRestoreState> = MutableStateFlow(BackupRestoreState.Idle)
    private val exportRunner: FileExportRunner = FileExportRunner(
        scope = scope,
        dispatcher = dispatcher,
        description = "Backup file"
    )

    /** Whether a Restore closed the live database, which only a restart reopens. */
    private val isDatabaseClosedAfterRestore: AtomicBoolean = AtomicBoolean(false)

    override val state: StateFlow<BackupState> = backupState.asStateFlow()

    override val shareRequests: Flow<FileShareRequest> = exportRunner.shareRequests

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
        exportRunner.run(
            state = operation.state,
            running = operation.running,
            failed = operation.failed,
            failureMessage = operation.failureMessage,
            block = block
        )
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
        val createdAt: Instant = clockSource.now()
        val written: ExportedFile? = downloadsFileWriter.write(spec = backupFileSpec(createdAt = createdAt)) { output ->
            backupFileWriter.write(output = output, createdAt = createdAt)
        }
        backupState.value = if (written == null) {
            BackupState.Failed
        } else {
            BackupState.Written(displayName = written.displayName)
        }
        if (written != null && share) exportRunner.publishShareRequest(contentUri = written.contentUri)
    }

    /** The Downloads file specification for a Backup file created at [createdAt]. */
    private fun backupFileSpec(createdAt: Instant): DownloadsFileSpec = DownloadsFileSpec(
        fileNamePrefix = BACKUP_FILE_NAME_PREFIX,
        fileExtension = BackupFileFormat.FILE_EXTENSION,
        mimeType = BackupFileFormat.MIME_TYPE,
        createdAt = createdAt
    )

    /**
     * Whether Backup work must wait for a restart because a Restore closed the live database.
     * This is the one check for every operation that touches the database; the Backup preview
     * reads only the picked file, so it never asks.
     */
    private fun isWaitingForRestart(): Boolean {
        if (!isDatabaseClosedAfterRestore.get()) return false
        Timber.w("The App Database is closed after a Restore; waiting for Rail to restart")
        return true
    }

    override suspend fun previewBackup(uri: Uri): BackupPreviewResult {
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
            isDatabaseClosedAfterRestore.set(true)
            Timber.e(exception, "Could not swap in the restored setup")
            backupRestoreState.value = BackupRestoreState.SwapFailed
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
