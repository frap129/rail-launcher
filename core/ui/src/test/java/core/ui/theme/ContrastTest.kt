package core.ui.theme

import androidx.compose.ui.graphics.Color
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

private const val CONTRAST_DELTA: Float = 0.01f

class ContrastTest {
    @Test
    fun `black and white have the maximum contrast ratio`() {
        assertEquals(21f, Color.Black.contrastRatio(Color.White), CONTRAST_DELTA)
    }

    @Test
    fun `a colour has no contrast against itself`() {
        assertEquals(1f, Color.Blue.contrastRatio(Color.Blue), CONTRAST_DELTA)
    }

    @Test
    fun `treats black as dark and white as light`() {
        assertTrue(Color.Black.isDarkSurface())
        assertFalse(Color.White.isDarkSurface())
    }
}
