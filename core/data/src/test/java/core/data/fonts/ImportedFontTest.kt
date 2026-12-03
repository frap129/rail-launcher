package core.data.fonts

import core.data.testing.TEST_IMPORTED_FONT
import core.data.testing.TEST_IMPORTED_FONT_NAME
import org.junit.Assert.assertEquals
import org.junit.Test

class ImportedFontTest {
    @Test
    fun `shows the stored name`() {
        val actualLabel: String = TEST_IMPORTED_FONT.label(fallback = "Imported font")

        assertEquals(TEST_IMPORTED_FONT_NAME, actualLabel)
    }

    @Test
    fun `falls back when the file carried no name`() {
        val inputFont: ImportedFont = TEST_IMPORTED_FONT.copy(name = "")
        val expectedLabel: String = "Imported font"

        val actualLabel: String = inputFont.label(fallback = expectedLabel)

        assertEquals(expectedLabel, actualLabel)
    }
}
