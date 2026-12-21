package core.data.files

import android.os.CancellationSignal
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Deferred
import kotlinx.coroutines.async
import kotlinx.coroutines.runInterruptible

/**
 * Runs the blocking provider [read] on this scope and [dispatcher], so cancelling the caller
 * releases it at once even when the provider ignores interruption. Cancellation cancels
 * [cancellationSignal], then interrupts [read]; a value [read] still returns for a caller that
 * left goes to [onUnclaimed] to release what it holds. [read] reports expected failures in its
 * result rather than throwing, because a throw also fails this scope's child.
 */
internal suspend fun <T> CoroutineScope.readDetached(
    dispatcher: CoroutineDispatcher,
    cancellationSignal: CancellationSignal? = null,
    onUnclaimed: (T) -> Unit = {},
    read: () -> T
): T {
    var completedValue: T? = null
    val detachedRead: Deferred<T> = async(dispatcher) {
        runInterruptible { read().also { value: T -> completedValue = value } }
    }
    try {
        return detachedRead.await()
    } catch (throwable: Throwable) {
        cancellationSignal?.cancel()
        detachedRead.cancel()
        detachedRead.invokeOnCompletion { completedValue?.let(onUnclaimed) }
        throw throwable
    }
}
