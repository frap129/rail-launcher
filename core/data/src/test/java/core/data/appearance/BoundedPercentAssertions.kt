package core.data.appearance

import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows

/**
 * Asserts [createSetting] rejects values outside [minPercent]..[maxPercent], that its fraction is
 * the expected literal at those bounds, and that [coerceSetting] clamps a corrupt stored value.
 */
internal fun <T : BoundedPercent> assertBoundedPercent(
    createSetting: (Int) -> T,
    coerceSetting: (Int) -> T,
    minPercent: Int,
    maxPercent: Int,
    expectedMinFraction: Float,
    expectedMaxFraction: Float
) {
    assertThrows(IllegalArgumentException::class.java) { createSetting(minPercent - 1) }
    assertThrows(IllegalArgumentException::class.java) { createSetting(maxPercent + 1) }
    assertEquals(expectedMinFraction, createSetting(minPercent).fraction, 0.0001f)
    assertEquals(expectedMaxFraction, createSetting(maxPercent).fraction, 0.0001f)
    assertEquals(minPercent, coerceSetting(minPercent - 1).percent)
    assertEquals(maxPercent, coerceSetting(maxPercent + 1).percent)
}
