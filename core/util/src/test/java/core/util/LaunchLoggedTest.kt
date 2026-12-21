package core.util

import app.cash.turbine.test
import core.data.testing.TimberLogRecorder
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class LaunchLoggedTest {
    @Test
    fun `runLogged logs an ordinary failure without rethrowing`() = runTest {
        val logRecorder: TimberLogRecorder = TimberLogRecorder()

        logRecorder.recordSuspending {
            runLogged(message = "Failed to handle the event") { error("boom") }
        }

        logRecorder.assertLogged("Failed to handle the event")
        logRecorder.assertLogged("IllegalStateException")
    }

    @Test
    fun `runLogged rethrows cancellation without logging it`() = runTest {
        val logRecorder: TimberLogRecorder = TimberLogRecorder()
        var actualFailure: Throwable? = null

        logRecorder.recordSuspending {
            actualFailure = runCatching {
                runLogged(message = "Cancelled the event") { throw CancellationException("stop") }
            }.exceptionOrNull()
        }

        assertTrue(actualFailure is CancellationException)
        assertEquals("stop", actualFailure?.message)
        logRecorder.assertNotLogged("Cancelled the event")
    }

    @Test
    fun `a collector keeps running after a failed event`() = runTest {
        val logRecorder: TimberLogRecorder = TimberLogRecorder()
        val inputEvents: MutableSharedFlow<Int> = MutableSharedFlow()
        val handledEvents: MutableSharedFlow<Int> = MutableSharedFlow(extraBufferCapacity = 2)

        logRecorder.recordSuspending {
            val collectorJob: Job = backgroundScope.launch {
                inputEvents.collect { value: Int ->
                    runLogged(message = "Failed to handle $value") {
                        if (value == 1) error("boom")
                        handledEvents.emit(value)
                    }
                }
            }
            runCurrent()
            handledEvents.test {
                inputEvents.emit(1)
                inputEvents.emit(2)
                inputEvents.emit(3)
                assertEquals(2, awaitItem())
                assertEquals(3, awaitItem())
                expectNoEvents()
            }
            collectorJob.cancel()
        }

        logRecorder.assertLogged("Failed to handle 1")
        logRecorder.assertNotLogged("Failed to handle 2")
    }

    @Test
    fun `launchLogged logs an ordinary failure`() = runTest {
        val logRecorder: TimberLogRecorder = TimberLogRecorder()

        logRecorder.recordSuspending {
            launchLogged(message = "Failed to launch the work") { error("boom") }.join()
        }

        logRecorder.assertLogged("Failed to launch the work")
    }
}
