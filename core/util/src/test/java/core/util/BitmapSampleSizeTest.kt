package core.util

import org.junit.Assert.assertEquals
import org.junit.Test

class BitmapSampleSizeTest {
    @Test
    fun `samples when either dimension stays at or above its target`() {
        assertEquals(
            2,
            bitmapSampleSize(width = 4000, height = 3000, targetWidth = 1080, targetHeight = 1920, mustFitBothDimensions = false)
        )
        assertEquals(
            4,
            bitmapSampleSize(width = 8000, height = 6000, targetWidth = 1080, targetHeight = 1920, mustFitBothDimensions = false)
        )
        assertEquals(1, bitmapSampleSize(width = 800, height = 600, targetWidth = 1080, targetHeight = 1920, mustFitBothDimensions = false))
        assertEquals(
            1,
            bitmapSampleSize(width = 2560, height = 1440, targetWidth = 2560, targetHeight = 2560, mustFitBothDimensions = false)
        )
        assertEquals(1, bitmapSampleSize(width = 800, height = 600, targetWidth = 0, targetHeight = 0, mustFitBothDimensions = false))
    }

    @Test
    fun `samples both dimensions only when both stay at or above their targets`() {
        assertEquals(
            2,
            bitmapSampleSize(width = 8000, height = 6000, targetWidth = 1080, targetHeight = 1920, mustFitBothDimensions = true)
        )
        assertEquals(
            2,
            bitmapSampleSize(width = 8000, height = 6000, targetWidth = 2560, targetHeight = 2560, mustFitBothDimensions = true)
        )
        assertEquals(1, bitmapSampleSize(width = 800, height = 600, targetWidth = 1080, targetHeight = 1920, mustFitBothDimensions = true))
    }
}
