package core.data.testing

import core.data.backup.BackupCounts
import core.data.backup.BackupFileFormat
import core.data.backup.BackupPreview
import core.data.backup.BackupPreviewResult
import core.data.backup.BackupRestoreState
import core.data.backup.BackupShareRequest
import core.data.backup.BackupState
import core.data.backup.IBackupRepository
import io.mockk.coEvery
import io.mockk.every
import io.mockk.mockk
import java.time.Instant
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.emptyFlow

/** The display name the Backup repository mocks report, for tests that assert the saved file. */
const val TEST_BACKUP_FILE_NAME: String = "rail-backup-test" + BackupFileFormat.FILE_EXTENSION

/** The Backup preview the Backup repository mocks report, for tests that assert the Backup preview. */
val TEST_BACKUP_PREVIEW: BackupPreview = BackupPreview(
    createdAt = Instant.parse("2026-12-04T16:47:12Z"),
    railVersionCode = 42L,
    counts = BackupCounts(favorites = 3, folders = 1, widgets = 2)
)

/**
 * A MockK [IBackupRepository] reading [state] and [restoreState], reporting [shareRequests] and
 * [previewResult], and writing a Backup file when asked.
 */
fun createBackupRepositoryMock(
    state: MutableStateFlow<BackupState> = MutableStateFlow(BackupState.Idle),
    restoreState: MutableStateFlow<BackupRestoreState> = MutableStateFlow(BackupRestoreState.Idle),
    shareRequests: Flow<BackupShareRequest> = emptyFlow(),
    previewResult: BackupPreviewResult = BackupPreviewResult.Ready(preview = TEST_BACKUP_PREVIEW)
): IBackupRepository {
    val mockBackupRepository: IBackupRepository = mockk()
    val markBackupWritten: () -> Unit = { state.value = BackupState.Written(displayName = TEST_BACKUP_FILE_NAME) }
    every { mockBackupRepository.state } returns state
    every { mockBackupRepository.restoreState } returns restoreState
    every { mockBackupRepository.shareRequests } returns shareRequests
    every { mockBackupRepository.createBackup() } answers { markBackupWritten() }
    every { mockBackupRepository.shareBackup() } answers { markBackupWritten() }
    every { mockBackupRepository.reportShareFailure() } answers { state.value = BackupState.ShareFailed }
    coEvery { mockBackupRepository.previewBackup(any()) } returns previewResult
    every { mockBackupRepository.restoreBackup(any()) } answers { restoreState.value = BackupRestoreState.Running }
    return mockBackupRepository
}
