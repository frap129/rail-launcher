package core.ui.testing

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toPixelMap
import androidx.compose.ui.test.SemanticsNodeInteraction
import androidx.compose.ui.test.captureToImage
import kotlin.math.abs

private const val COLOR_CHANNEL_TOLERANCE: Float = 0.05f

/** Whether this colour matches [other] within the shared channel tolerance. */
fun Color.isCloseTo(other: Color): Boolean = abs(red - other.red) <= COLOR_CHANNEL_TOLERANCE &&
    abs(green - other.green) <= COLOR_CHANNEL_TOLERANCE &&
    abs(blue - other.blue) <= COLOR_CHANNEL_TOLERANCE

/** Whether this node draws a pixel [predicate] accepts anywhere within its bounds. */
fun SemanticsNodeInteraction.hasPixelMatching(predicate: (Color) -> Boolean): Boolean = captureToImage().toPixelMap().let { pixels ->
    (0 until pixels.width).any { x -> (0 until pixels.height).any { y -> predicate(pixels[x, y]) } }
}

/** Whether this node draws [color] anywhere within its bounds. */
fun SemanticsNodeInteraction.hasPixelCloseTo(color: Color): Boolean = hasPixelMatching { pixel -> pixel.isCloseTo(other = color) }
