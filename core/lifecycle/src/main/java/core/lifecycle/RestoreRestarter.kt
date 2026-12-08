package core.lifecycle

import core.data.backup.BackupRestoreState
import core.data.backup.IBackupRepository
import core.data.runContained
import core.util.IAnnouncementDelay
import core.util.IRailProcess
import core.util.launchLogged
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.collectLatest

/** Restarts Rail when a Restore finishes, whether or not the Settings that started it is still open. */
interface IRestoreRestarter {
    /** Starts following the Restore result on the application scope. */
    fun start()
}

/** Restarts Rail to Home after each Restore that reports Restored or SwapFailed. */
class IRestoreRestarterImpl(
    private val backupRepository: IBackupRepository,
    private val announcementDelay: IAnnouncementDelay,
    private val railProcess: IRailProcess,
    private val scope: CoroutineScope
) : IRestoreRestarter {
    override fun start() {
        scope.launchLogged(message = "Failed to follow the Restore result") {
            backupRepository.restoreState.collectLatest { state: BackupRestoreState ->
                when (state) {
                    BackupRestoreState.Restored -> {
                        delay(announcementDelay.delayMillis)
                        restartRail()
                    }

                    BackupRestoreState.SwapFailed -> restartRail()

                    else -> Unit
                }
            }
        }
    }

    /** Restarts Rail to Home, logging a failure instead of ending the Restore collector. */
    private suspend fun restartRail() {
        runContained(message = "Failed to restart Rail after a Restore") { railProcess.restartToHome() }
    }
}
