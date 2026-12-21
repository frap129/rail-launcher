package core.data.files

import android.net.Uri
import java.util.concurrent.atomic.AtomicBoolean
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.launch
import timber.log.Timber

/**
 * Runs one application-scoped file export or restore at a time and publishes written files to the
 * UI only while it listens, so a share never opens for an earlier tap.
 */
internal class FileExportRunner(
    private val scope: CoroutineScope,
    private val dispatcher: CoroutineDispatcher,
    private val description: String
) {
    private val shareRequestsStream: MutableSharedFlow<FileShareRequest> = MutableSharedFlow(extraBufferCapacity = 1)
    private val isBusy: AtomicBoolean = AtomicBoolean(false)

    val shareRequests: Flow<FileShareRequest> = shareRequestsStream.asSharedFlow()

    /** Runs [block] on the application scope unless another operation is busy, reporting through [state]. */
    fun <T> run(state: MutableStateFlow<T>, running: T, failed: T, failureMessage: String, block: suspend () -> Unit) {
        if (!isBusy.compareAndSet(false, true)) {
            Timber.w("A %s is already being written or restored", description)
            return
        }
        state.value = running
        scope.launch(dispatcher) {
            try {
                block()
            } catch (exception: CancellationException) {
                throw exception
            } catch (exception: Exception) {
                Timber.e(exception, failureMessage)
                state.value = failed
            } finally {
                if (state.value == running) state.value = failed
                isBusy.set(false)
            }
        }
    }

    /** Delivers [contentUri] to the UI only while it listens. */
    fun publishShareRequest(contentUri: Uri) {
        if (shareRequestsStream.subscriptionCount.value == 0) {
            Timber.w("Dropped the %s's share request because no UI is listening", description)
            return
        }
        if (!shareRequestsStream.tryEmit(FileShareRequest(contentUri = contentUri))) {
            Timber.w("Could not deliver the %s's share request", description)
        }
    }
}
