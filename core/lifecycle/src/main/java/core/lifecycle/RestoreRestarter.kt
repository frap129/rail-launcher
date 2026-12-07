package core.lifecycle

import core.data.backup.BackupRestoreState
import core.data.backup.IBackupRepository
import core.data.runContained
import core.util.IRailProcess
import core.util.launchLogged
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.collectLatest

/** How long the Restore result stays before Rail restarts, so TalkBack can announce it first. */
internal const val RESTORE_RESTART_DELAY_MS: Long = 500L

/** Restarts Rail when a Restore finishes, whether or not the Settings that started it is still open. */
interface IRestoreRestarter {
    /** Starts following the Restore result on the application scope. */
    fun start()
}

/** Restarts Rail to Home at most once per Restore that reports Restored or SwapFailed. */
class IRestoreRestarterImpl(
    private val backupRepository: IBackupRepository,
    private val railProcess: IRailProcess,
    private val scope: CoroutineScope
) : IRestoreRestarter {
    private var restartedState: BackupRestoreState? = null

    override fun start() {
        scope.launchLogged(message = "Failed to follow the Restore result") {
            backupRepository.restoreState.collectLatest { state: BackupRestoreState ->
                when (state) {
                    BackupRestoreState.Restored -> {
                        delay(RESTORE_RESTART_DELAY_MS)
                        restartRail(state = state)
                    }

                    BackupRestoreState.SwapFailed -> restartRail(state = state)

                    else -> restartedState = null
                }
            }
        }
    }

    /** Restarts Rail once for [state], logging a failure instead of ending the Restore collector. */
    private suspend fun restartRail(state: BackupRestoreState) {
        if (restartedState == state) return
        restartedState = state
        runContained(message = "Failed to restart Rail after a Restore") { railProcess.restartToHome() }
    }
}
