package core.data.testing

import core.data.backup.BackupState
import core.data.backup.IBackupRepository
import io.mockk.every
import io.mockk.mockk
import kotlinx.coroutines.flow.MutableStateFlow

/** The display name the Backup repository mocks report, for tests that assert the saved file. */
const val TEST_BACKUP_FILE_NAME: String = "rail-backup-test.rlb"

/** A MockK [IBackupRepository] reading [state] and reporting a completed Backup file when asked to create one. */
fun createBackupRepositoryMock(state: MutableStateFlow<BackupState> = MutableStateFlow(BackupState.Idle)): IBackupRepository {
    val mockBackupRepository: IBackupRepository = mockk()
    every { mockBackupRepository.state } returns state
    every { mockBackupRepository.createBackup() } answers { state.value = BackupState.Written(displayName = TEST_BACKUP_FILE_NAME) }
    return mockBackupRepository
}
