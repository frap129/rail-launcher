package core.data.appearance

import org.junit.Assert.assertEquals
import org.junit.Test

class DimLevelTest {
    @Test
    fun `defaults to no dimming`() {
        assertEquals(0, DimLevel.DEFAULT.percent)
        assertEquals(0f, DimLevel.DEFAULT.fraction, 0.0001f)
    }

    @Test
    fun `honours its 0 and 60 percent bounds`() {
        assertBoundedPercent(
            createSetting = ::DimLevel,
            coerceSetting = DimLevel::coerced,
            minPercent = 0,
            maxPercent = 60,
            expectedMinFraction = 0f,
            expectedMaxFraction = 0.6f
        )
    }
}
