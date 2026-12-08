package core.lifecycle

import androidx.lifecycle.ViewModelStore
import core.data.backup.BackupRestoreState
import core.data.backup.IBackupRepository
import core.data.testing.MainDispatcherRule
import core.data.testing.createBackupRepositoryMock
import core.util.IAnnouncementDelay
import core.util.IRailProcess
import feature.settings.SettingsViewModel
import feature.settings.createSettingsViewModel
import io.mockk.every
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

/** The announcement delay the tests stub, so the restart runs on virtual time. */
private const val ANNOUNCEMENT_DELAY_MS: Long = 500L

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

        advanceTimeBy(ANNOUNCEMENT_DELAY_MS)
        runCurrent()
        verify(exactly = 1) { fixture.mockAnnouncementDelay.delayMillis }
        verify(exactly = 1) { fixture.mockRailProcess.restartToHome() }

        advanceTimeBy(ANNOUNCEMENT_DELAY_MS)
        runCurrent()
        verify(exactly = 1) { fixture.mockRailProcess.restartToHome() }
    }

    @Test
    fun `restarts Rail once per Restore`() = runTest {
        val fixture: RestarterFixture = startRestarter()

        fixture.inputRestoreState.value = BackupRestoreState.Restored
        advanceTimeBy(ANNOUNCEMENT_DELAY_MS)
        runCurrent()
        verify(exactly = 1) { fixture.mockRailProcess.restartToHome() }

        fixture.inputRestoreState.value = BackupRestoreState.Running
        runCurrent()
        fixture.inputRestoreState.value = BackupRestoreState.Restored
        advanceTimeBy(ANNOUNCEMENT_DELAY_MS)
        runCurrent()
        verify(exactly = 2) { fixture.mockRailProcess.restartToHome() }
    }

    @Test
    fun `restarts Rail at once when the Restore swap failed`() = runTest {
        val fixture: RestarterFixture = startRestarter()

        fixture.inputRestoreState.value = BackupRestoreState.SwapFailed
        runCurrent()

        verify(exactly = 0) { fixture.mockAnnouncementDelay.delayMillis }
        verify(exactly = 1) { fixture.mockRailProcess.restartToHome() }
    }

    @Test
    fun `does not restart Rail when the Restore failed before the swap`() = runTest {
        val fixture: RestarterFixture = startRestarter()

        fixture.inputRestoreState.value = BackupRestoreState.Failed
        runCurrent()
        advanceTimeBy(ANNOUNCEMENT_DELAY_MS + 1)
        runCurrent()

        verify(exactly = 0) { fixture.mockRailProcess.restartToHome() }
    }

    @Test
    fun `a newer Restore cancels the pending restart`() = runTest {
        val fixture: RestarterFixture = startRestarter()

        fixture.inputRestoreState.value = BackupRestoreState.Restored
        runCurrent()
        fixture.inputRestoreState.value = BackupRestoreState.Running
        advanceTimeBy(ANNOUNCEMENT_DELAY_MS + 1)
        runCurrent()
        verify(exactly = 0) { fixture.mockRailProcess.restartToHome() }

        fixture.inputRestoreState.value = BackupRestoreState.Restored
        advanceTimeBy(ANNOUNCEMENT_DELAY_MS)
        runCurrent()
        verify(exactly = 1) { fixture.mockRailProcess.restartToHome() }
    }

    @Test
    fun `restarts Rail after Restored once Settings was cleared`() = runTest {
        val fixture: RestarterFixture = startRestarterWithClearedSettings()

        fixture.inputRestoreState.value = BackupRestoreState.Restored
        advanceTimeBy(ANNOUNCEMENT_DELAY_MS)
        runCurrent()

        verify(exactly = 1) { fixture.mockRailProcess.restartToHome() }
    }

    @Test
    fun `restarts Rail after SwapFailed once Settings was cleared`() = runTest {
        val fixture: RestarterFixture = startRestarterWithClearedSettings()

        fixture.inputRestoreState.value = BackupRestoreState.SwapFailed
        runCurrent()

        verify(exactly = 1) { fixture.mockRailProcess.restartToHome() }
    }

    private fun TestScope.startRestarterWithClearedSettings(): RestarterFixture {
        val fixture: RestarterFixture = startRestarter()
        val actualSettingsViewModel: SettingsViewModel = createSettingsViewModel(mockBackupRepository = fixture.mockBackupRepository)
        val viewModelStore: ViewModelStore = ViewModelStore()
        viewModelStore.put("settings", actualSettingsViewModel)
        viewModelStore.clear()
        return fixture
    }

    private fun TestScope.startRestarter(
        inputRestoreState: MutableStateFlow<BackupRestoreState> = MutableStateFlow(BackupRestoreState.Running),
        mockRailProcess: IRailProcess = mockk(relaxed = true),
        mockBackupRepository: IBackupRepository = createBackupRepositoryMock(restoreState = inputRestoreState),
        mockAnnouncementDelay: IAnnouncementDelay = mockk()
    ): RestarterFixture {
        every { mockAnnouncementDelay.delayMillis } returns ANNOUNCEMENT_DELAY_MS
        val actualRestarter: IRestoreRestarter = IRestoreRestarterImpl(
            backupRepository = mockBackupRepository,
            announcementDelay = mockAnnouncementDelay,
            railProcess = mockRailProcess,
            scope = backgroundScope
        )
        actualRestarter.start()
        return RestarterFixture(
            inputRestoreState = inputRestoreState,
            mockRailProcess = mockRailProcess,
            mockBackupRepository = mockBackupRepository,
            mockAnnouncementDelay = mockAnnouncementDelay
        )
    }
}

private class RestarterFixture(
    val inputRestoreState: MutableStateFlow<BackupRestoreState>,
    val mockRailProcess: IRailProcess,
    val mockBackupRepository: IBackupRepository,
    val mockAnnouncementDelay: IAnnouncementDelay
)
