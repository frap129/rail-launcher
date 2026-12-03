package core.data.appearance

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

private const val INPUT_HEX_ACCENT_COLOR: String = "123456"

class AccentColorTest {
    @Test
    fun `formats a palette Accent colour as six-digit hex`() {
        assertEquals("#2196F3", formatAccentColorHex(AccentColorPalette.blue))
    }

    @Test
    fun `parses a six-digit hex Accent colour with or without a leading hash`() {
        val expectedAccentColor: AccentColor.Custom = AccentColor.Custom(0xFF123456.toInt())

        assertEquals(expectedAccentColor, parseAccentColorHex(INPUT_HEX_ACCENT_COLOR))
        assertEquals(expectedAccentColor, parseAccentColorHex("#$INPUT_HEX_ACCENT_COLOR"))
        assertEquals(expectedAccentColor, parseAccentColorHex(" #$INPUT_HEX_ACCENT_COLOR "))
    }

    @Test
    fun `rejects an invalid hex Accent colour`() {
        val inputInvalidValues: List<String> = listOf("", "#", "#12345", "#1234567", "#GGGGGG", "red")

        inputInvalidValues.forEach { value -> assertNull(value, parseAccentColorHex(value)) }
    }
}
