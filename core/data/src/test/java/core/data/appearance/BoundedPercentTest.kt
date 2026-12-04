package core.data.appearance

import org.junit.Assert.assertEquals
import org.junit.Test

class BoundedPercentTest {
    @Test
    fun `divides every bounded percentage range into whole steps`() {
        val inputSettings: List<BoundedPercent> = listOf(TextSize.DEFAULT, DimLevel.DEFAULT)

        val actualRemainders: List<Int> = inputSettings.map { setting ->
            (setting.maxPercent - setting.minPercent) %
                BoundedPercent.STEP_PERCENT
        }

        assertEquals(listOf(0, 0), actualRemainders)
    }
}
