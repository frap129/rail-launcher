package core.data.appearance

import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows

/**
 * Asserts [createSetting] rejects values outside [minPercent]..[maxPercent] and that [fractionOf]
 * reports the expected literal fractions at those bounds.
 */
internal fun <T : BoundedPercent> assertBoundedPercent(
    createSetting: (Int) -> T,
    fractionOf: (T) -> Float,
    minPercent: Int,
    maxPercent: Int,
    expectedMinFraction: Float,
    expectedMaxFraction: Float
) {
    assertThrows(IllegalArgumentException::class.java) { createSetting(minPercent - 1) }
    assertThrows(IllegalArgumentException::class.java) { createSetting(maxPercent + 1) }
    assertEquals(expectedMinFraction, fractionOf(createSetting(minPercent)), 0.0001f)
    assertEquals(expectedMaxFraction, fractionOf(createSetting(maxPercent)), 0.0001f)
}
