package core.data.appearance

import org.junit.Assert.assertEquals
import org.junit.Test

class TextSizeTest {
    @Test
    fun `defaults to 100 percent`() {
        assertEquals(100, TextSize.DEFAULT.percent)
    }

    @Test
    fun `honours its 85 and 130 percent bounds`() {
        assertBoundedPercent(
            createSetting = ::TextSize,
            coerceSetting = TextSize::coerced,
            minPercent = 85,
            maxPercent = 130,
            expectedMinFraction = 0.85f,
            expectedMaxFraction = 1.3f
        )
    }
}
