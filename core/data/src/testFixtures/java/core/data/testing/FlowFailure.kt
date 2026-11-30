package core.data.testing

import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.onStart
import kotlinx.coroutines.launch

/**
 * Fails each collection as soon as [failureRequests] receives, so a collector that retries
 * subscribes again. Lets tests drive an upstream without waiting on a Room executor.
 */
fun <T> Flow<T>.failOnRequest(failureRequests: Channel<Unit>, onFailure: () -> Unit = {}): Flow<T> = flow {
    coroutineScope {
        launch {
            failureRequests.receive()
            onFailure()
            throw IllegalStateException("Upstream failure")
        }
        emitAll(this@failOnRequest)
    }
}

/**
 * A [source] flow that counts its collections and, when [requestFailure] runs, fails the current
 * collection so a collector that retries subscribes again; [awaitFailure] waits until that failure
 * reaches the collector.
 */
class FailingFlow<T>(source: Flow<T>) {
    private val failureRequests: Channel<Unit> = Channel(Channel.UNLIMITED)
    private val failureDeliveries: Channel<Unit> = Channel(Channel.UNLIMITED)
    private var collectedCount: Int = 0

    val flow: Flow<T> = source
        .onStart { collectedCount++ }
        .failOnRequest(failureRequests = failureRequests, onFailure = { failureDeliveries.trySend(Unit) })

    val collections: Int get() = collectedCount

    suspend fun requestFailure() {
        failureRequests.send(Unit)
    }

    suspend fun awaitFailure() {
        failureDeliveries.receive()
    }
}
