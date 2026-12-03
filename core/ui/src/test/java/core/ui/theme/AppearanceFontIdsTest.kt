package core.ui.theme

import core.data.appearance.FontId
import org.junit.Assert.assertEquals
import org.junit.Test

class AppearanceFontIdsTest {
    @Test
    fun `uses each Font while Two-font mode is on`() {
        val actualFontIds: AppearanceFontIds = resolveAppearanceFontIds(
            fontId = FontId.SPACE_GROTESK,
            decorativeFontId = FontId.FRAUNCES,
            twoFontMode = true
        )

        assertEquals(FontId.SPACE_GROTESK, actualFontIds.main)
        assertEquals(FontId.FRAUNCES, actualFontIds.decorative)
    }

    @Test
    fun `follows the main Font while Two-font mode is off`() {
        val actualFontIds: AppearanceFontIds = resolveAppearanceFontIds(
            fontId = FontId.SPACE_GROTESK,
            decorativeFontId = FontId.FRAUNCES,
            twoFontMode = false
        )

        assertEquals(FontId.SPACE_GROTESK, actualFontIds.main)
        assertEquals(FontId.SPACE_GROTESK, actualFontIds.decorative)
    }

    @Test
    fun `follows the main Font while the Decorative font is unset`() {
        val actualFontIds: AppearanceFontIds = resolveAppearanceFontIds(
            fontId = FontId.SPACE_GROTESK,
            decorativeFontId = null,
            twoFontMode = true
        )

        assertEquals(FontId.SPACE_GROTESK, actualFontIds.main)
        assertEquals(FontId.SPACE_GROTESK, actualFontIds.decorative)
    }
}
