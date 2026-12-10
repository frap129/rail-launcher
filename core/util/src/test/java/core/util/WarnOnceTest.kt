package core.util

import core.data.testing.TimberLogRecorder
import org.junit.Assert.assertEquals
import org.junit.Test
import timber.log.Timber

class WarnOnceTest {
    @Test
    fun `warns only once for each key`() {
        // Arrange
        val inputFirstKey: String = "missing"
        val inputSecondKey: String = "other"
        val warnOnce: WarnOnce<String> = WarnOnce()
        val mockLogRecorder: TimberLogRecorder = TimberLogRecorder()

        // Act
        mockLogRecorder.record {
            warnOnce.warnOnce(key = inputFirstKey) { Timber.w("No %s", inputFirstKey) }
            warnOnce.warnOnce(key = inputFirstKey) { Timber.w("No %s", inputFirstKey) }
            warnOnce.warnOnce(key = inputSecondKey) { Timber.w("No %s", inputSecondKey) }
        }

        // Assert
        assertEquals(1, mockLogRecorder.countLogged(text = inputFirstKey))
        assertEquals(1, mockLogRecorder.countLogged(text = inputSecondKey))
    }

    @Test
    fun `warns again for a key after it is forgotten`() {
        // Arrange
        val inputKey: String = "missing"
        val warnOnce: WarnOnce<String> = WarnOnce()
        val mockLogRecorder: TimberLogRecorder = TimberLogRecorder()

        // Act
        mockLogRecorder.record {
            warnOnce.warnOnce(key = inputKey) { Timber.w("No %s", inputKey) }
            warnOnce.forget(key = inputKey)
            warnOnce.warnOnce(key = inputKey) { Timber.w("No %s", inputKey) }
        }

        // Assert
        assertEquals(2, mockLogRecorder.countLogged(text = inputKey))
    }
}
