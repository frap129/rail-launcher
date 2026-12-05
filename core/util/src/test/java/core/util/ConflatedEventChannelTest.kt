package core.util

import app.cash.turbine.test
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Test

class ConflatedEventChannelTest {
    @Test
    fun `an event sent before a collector attaches is delivered once it attaches`() = runTest {
        val conflatedEventChannel: ConflatedEventChannel<String> = ConflatedEventChannel()
        conflatedEventChannel.send(event = "first")

        conflatedEventChannel.flow.test {
            assertEquals("first", awaitItem())
            expectNoEvents()
        }
    }

    @Test
    fun `a consumed event is not re-delivered to a later collector`() = runTest {
        val conflatedEventChannel: ConflatedEventChannel<String> = ConflatedEventChannel()
        conflatedEventChannel.send(event = "first")
        conflatedEventChannel.flow.first()

        conflatedEventChannel.flow.test {
            expectNoEvents()
        }
    }

    @Test
    fun `events sent while no collector attaches conflate into the latest event`() = runTest {
        val conflatedEventChannel: ConflatedEventChannel<String> = ConflatedEventChannel()
        conflatedEventChannel.send(event = "first")
        conflatedEventChannel.send(event = "latest")

        conflatedEventChannel.flow.test {
            assertEquals("latest", awaitItem())
            expectNoEvents()
        }
    }

    @Test
    fun `an event sent to an attached collector is delivered`() = runTest {
        val conflatedEventChannel: ConflatedEventChannel<String> = ConflatedEventChannel()

        conflatedEventChannel.flow.test {
            conflatedEventChannel.send(event = "event")
            assertEquals("event", awaitItem())
        }
    }

    @Test
    fun `each event is delivered after the previous one is consumed`() = runTest {
        val conflatedEventChannel: ConflatedEventChannel<String> = ConflatedEventChannel()

        conflatedEventChannel.flow.test {
            conflatedEventChannel.send(event = "first")
            assertEquals("first", awaitItem())
            conflatedEventChannel.send(event = "second")
            assertEquals("second", awaitItem())
        }
    }
}
