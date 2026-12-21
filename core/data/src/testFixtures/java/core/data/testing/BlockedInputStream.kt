package core.data.testing

import java.io.ByteArrayInputStream
import java.io.InputStream
import java.util.concurrent.CountDownLatch
import kotlin.time.Duration
import kotlin.time.Duration.Companion.seconds
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.job
import kotlinx.coroutines.launch

/** A stalled provider stream of [bytes]: its first read ignores interruption and blocks until [release]. */
class BlockedInputStream(bytes: ByteArray) : InputStream() {
    private val delegate: ByteArrayInputStream = ByteArrayInputStream(bytes)
    private val readStarted: CountDownLatch = CountDownLatch(1)
    private val released: CountDownLatch = CountDownLatch(1)

    /** Waits until a reader is blocked in this stream. */
    fun awaitBlockedRead() = readStarted.await()

    fun release() = released.countDown()

    /** Releases this stream and waits until [readScope]'s running reads, and their cleanup, have finished. */
    suspend fun releaseAndJoinReads(readScope: CoroutineScope) = coroutineScope {
        readScope.coroutineContext.job.children.toList().forEach { read: Job ->
            // Joining before the release registers after the read's own completion cleanup.
            launch(start = CoroutineStart.UNDISPATCHED) { read.join() }
        }
        release()
    }

    override fun read(): Int {
        waitForRelease()
        return delegate.read()
    }

    override fun read(buffer: ByteArray, offset: Int, length: Int): Int {
        waitForRelease()
        return delegate.read(buffer, offset, length)
    }

    private fun waitForRelease() {
        readStarted.countDown()
        released.awaitUninterruptibly()
    }
}

/** How long a test with a stalled provider read may run before it fails. */
val STALLED_TEST_TIMEOUT: Duration = 10.seconds

/** Runs [testBody] with a scope for this stream's reads, then releases the stream and cancels the scope. */
suspend fun BlockedInputStream.useWithReadScope(testBody: suspend (CoroutineScope) -> Unit) {
    val readScope: CoroutineScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    try {
        testBody(readScope)
    } finally {
        release()
        readScope.cancel()
    }
}

/** Waits for this latch even when interrupted, as a provider that ignores interruption does. */
fun CountDownLatch.awaitUninterruptibly() {
    var isInterrupted: Boolean = false
    while (true) {
        try {
            await()
            break
        } catch (_: InterruptedException) {
            isInterrupted = true
        }
    }
    if (isInterrupted) Thread.currentThread().interrupt()
}
