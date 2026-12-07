package core.lifecycle

import androidx.lifecycle.ViewModelStore
import core.data.backup.BackupRestoreState
import core.data.backup.IBackupRepository
import core.data.testing.MainDispatcherRule
import core.data.testing.createBackupRepositoryMock
import core.util.IRailProcess
import feature.settings.SettingsViewModel
import feature.settings.createSettingsViewModel
import io.mockk.mockk
import io.mockk.verify
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Rule
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class RestoreRestarterTest {
    @get:Rule
    val mainDispatcherRule: MainDispatcherRule = MainDispatcherRule()

    @Test
    fun `waits for the announcement before restarting Rail`() = runTest {
        val fixture: RestarterFixture = startRestarter()

        fixture.inputRestoreState.value = BackupRestoreState.Restored
        runCurrent()
        verify(exactly = 0) { fixture.mockRailProcess.restartToHome() }

        advanceTimeBy(RESTORE_RESTART_DELAY_MS)
        runCurrent()
        verify(exactly = 1) { fixture.mockRailProcess.restartToHome() }

        advanceTimeBy(RESTORE_RESTART_DELAY_MS)
        runCurrent()
        verify(exactly = 1) { fixture.mockRailProcess.restartToHome() }
    }

    @Test
    fun `restarts Rail once per Restore`() = runTest {
        val fixture: RestarterFixture = startRestarter()

        fixture.inputRestoreState.value = BackupRestoreState.Restored
        advanceTimeBy(RESTORE_RESTART_DELAY_MS)
        runCurrent()
        verify(exactly = 1) { fixture.mockRailProcess.restartToHome() }

        fixture.inputRestoreState.value = BackupRestoreState.Running
        runCurrent()
        fixture.inputRestoreState.value = BackupRestoreState.Restored
        advanceTimeBy(RESTORE_RESTART_DELAY_MS)
        runCurrent()
        verify(exactly = 2) { fixture.mockRailProcess.restartToHome() }
    }

    @Test
    fun `restarts Rail at once when the Restore swap failed`() = runTest {
        val fixture: RestarterFixture = startRestarter()

        fixture.inputRestoreState.value = BackupRestoreState.SwapFailed
        runCurrent()

        verify(exactly = 1) { fixture.mockRailProcess.restartToHome() }
    }

    @Test
    fun `does not restart Rail when the Restore failed before the swap`() = runTest {
        val fixture: RestarterFixture = startRestarter()

        fixture.inputRestoreState.value = BackupRestoreState.Failed
        runCurrent()
        advanceTimeBy(RESTORE_RESTART_DELAY_MS + 1)
        runCurrent()

        verify(exactly = 0) { fixture.mockRailProcess.restartToHome() }
    }

    @Test
    fun `a newer Restore cancels the pending restart`() = runTest {
        val fixture: RestarterFixture = startRestarter()

        fixture.inputRestoreState.value = BackupRestoreState.Restored
        runCurrent()
        fixture.inputRestoreState.value = BackupRestoreState.Running
        advanceTimeBy(RESTORE_RESTART_DELAY_MS + 1)
        runCurrent()
        verify(exactly = 0) { fixture.mockRailProcess.restartToHome() }

        fixture.inputRestoreState.value = BackupRestoreState.Restored
        advanceTimeBy(RESTORE_RESTART_DELAY_MS)
        runCurrent()
        verify(exactly = 1) { fixture.mockRailProcess.restartToHome() }
    }

    @Test
    fun `restarts Rail once when another collector starts after the Restore finished`() = runTest {
        val fixture: RestarterFixture = startRestarter()

        fixture.inputRestoreState.value = BackupRestoreState.Restored
        advanceTimeBy(RESTORE_RESTART_DELAY_MS)
        runCurrent()
        verify(exactly = 1) { fixture.mockRailProcess.restartToHome() }

        fixture.actualRestarter.start()
        advanceTimeBy(RESTORE_RESTART_DELAY_MS)
        runCurrent()
        verify(exactly = 1) { fixture.mockRailProcess.restartToHome() }
    }

    @Test
    fun `restarts Rail after a Restore finishes once Settings was cleared`() = runTest {
        val fixture: RestarterFixture = startRestarter()
        val actualSettingsViewModel: SettingsViewModel = createSettingsViewModel(mockBackupRepository = fixture.mockBackupRepository)
        val viewModelStore: ViewModelStore = ViewModelStore()
        viewModelStore.put("settings", actualSettingsViewModel)
        viewModelStore.clear()

        fixture.inputRestoreState.value = BackupRestoreState.Restored
        advanceTimeBy(RESTORE_RESTART_DELAY_MS)
        runCurrent()

        verify(exactly = 1) { fixture.mockRailProcess.restartToHome() }
    }

    private fun TestScope.startRestarter(
        inputRestoreState: MutableStateFlow<BackupRestoreState> = MutableStateFlow(BackupRestoreState.Running),
        mockRailProcess: IRailProcess = mockk(relaxed = true),
        mockBackupRepository: IBackupRepository = createBackupRepositoryMock(restoreState = inputRestoreState)
    ): RestarterFixture {
        val actualRestarter: IRestoreRestarter = IRestoreRestarterImpl(
            backupRepository = mockBackupRepository,
            railProcess = mockRailProcess,
            scope = backgroundScope
        )
        actualRestarter.start()
        return RestarterFixture(
            inputRestoreState = inputRestoreState,
            mockRailProcess = mockRailProcess,
            actualRestarter = actualRestarter,
            mockBackupRepository = mockBackupRepository
        )
    }
}

private class RestarterFixture(
    val inputRestoreState: MutableStateFlow<BackupRestoreState>,
    val mockRailProcess: IRailProcess,
    val actualRestarter: IRestoreRestarter,
    val mockBackupRepository: IBackupRepository
)
