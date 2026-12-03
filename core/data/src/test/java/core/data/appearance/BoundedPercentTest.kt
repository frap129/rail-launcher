package core.data.appearance

import org.junit.Assert.assertThrows
import org.junit.Test

class BoundedPercentTest {
    @Test
    fun `rejects a percentage range that does not divide into whole steps`() {
        assertThrows(IllegalArgumentException::class.java) {
            object : BoundedPercent(percent = 10, minPercent = 10, maxPercent = 12) {
                override val percent: Int = 10
            }
        }
    }
}
