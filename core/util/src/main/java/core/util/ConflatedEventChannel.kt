package core.util

import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.Flow

/**
 * A single-consumer event channel that keeps only the latest pending event. Sending never
 * suspends, a consumed event is never re-delivered, and only the latest queued event matters.
 */
class ConflatedEventChannel<T> {
    private val channel: EventChannel<T> = EventChannel(capacity = Channel.CONFLATED)

    val flow: Flow<T> = channel.flow

    /** Queues [event], replacing any pending event that was not collected. */
    fun send(event: T) {
        channel.trySend(event = event)
    }
}
