package core.data.icons

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.PorterDuff
import android.graphics.PorterDuffColorFilter
import android.graphics.drawable.AdaptiveIconDrawable
import android.graphics.drawable.BitmapDrawable
import android.graphics.drawable.ColorDrawable
import android.graphics.drawable.Drawable
import core.data.icons.model.IconShape
import core.data.testing.TEST_GALLERY_ICON_SIZE
import core.data.testing.TEST_SDK
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

private const val TEST_WRAPPED_ICON_WIDTH_PX: Int = 48
private const val TEST_WRAPPED_ICON_HEIGHT_PX: Int = 32
private const val TEST_SQUIRCLE_SIZE_PX: Int = 1024
private const val TEST_SQUIRCLE_SUPERELLIPSE_PIXEL: Int = 85
private const val TEST_SQUIRCLE_BEYOND_ROUNDED_SQUARE_PIXEL: Int = 300
private const val TEST_SQUIRCLE_OUTSIDE_CORNER_PIXEL: Int = 0
private const val TEST_ADAPTIVE_SQUARE_CORNER_PIXEL: Int = 4
private const val TEST_ADAPTIVE_ROUNDED_SQUARE_PIXEL: Int = 20
private const val TEST_DIVERGING_SQUIRCLE_ROUNDED_SQUARE_PIXEL: Int = 60

@RunWith(RobolectricTestRunner::class)
@Config(manifest = Config.NONE, sdk = [TEST_SDK])
class ShapeMaskedDrawableTest {
    @Test
    fun `a shaped drawable reports the wrapped icon's intrinsic size so the system can badge it`() {
        // Arrange
        val inputIcon: Drawable = BitmapDrawable(
            RuntimeEnvironment.getApplication().resources,
            Bitmap.createBitmap(TEST_WRAPPED_ICON_WIDTH_PX, TEST_WRAPPED_ICON_HEIGHT_PX, Bitmap.Config.ARGB_8888)
        )
        val inputDrawable: Drawable = ShapeMaskedDrawable(icon = inputIcon, iconShape = IconShape.SQUARE)

        // Act
        val actualWidth: Int = inputDrawable.intrinsicWidth
        val actualHeight: Int = inputDrawable.intrinsicHeight

        // Assert
        assertEquals(TEST_WRAPPED_ICON_WIDTH_PX, actualWidth)
        assertEquals(TEST_WRAPPED_ICON_HEIGHT_PX, actualHeight)
        assertTrue(actualWidth > 0)
        assertTrue(actualHeight > 0)
    }

    @Test
    fun `a shaped adaptive drawable reports a positive intrinsic size so the system can badge it`() {
        // Arrange
        val inputIcon: Drawable = AdaptiveIconDrawable(ColorDrawable(Color.BLUE), ColorDrawable(Color.RED))
        val inputDrawable: Drawable = ShapeMaskedDrawable(icon = inputIcon, iconShape = IconShape.SQUARE)

        // Act
        val actualWidth: Int = inputDrawable.intrinsicWidth
        val actualHeight: Int = inputDrawable.intrinsicHeight

        // Assert
        assertTrue(actualWidth > 0)
        assertTrue(actualHeight > 0)
    }

    @Test
    @GraphicsMode(GraphicsMode.Mode.NATIVE)
    fun `an adaptive icon in a square shape fills just inside the square corner beyond the system mask`() {
        // Arrange
        val inputIcon: Drawable = AdaptiveIconDrawable(ColorDrawable(Color.BLUE), ColorDrawable(Color.RED))
        val inputDrawable: Drawable = ShapeMaskedDrawable(icon = inputIcon, iconShape = IconShape.SQUARE)

        // Act
        val actualBitmap: Bitmap = inputDrawable.drawnOntoSquare(sizePx = TEST_GALLERY_ICON_SIZE)

        // Assert
        val expectedPixel: Int = Color.RED
        assertEquals(expectedPixel, actualBitmap.getPixel(TEST_ADAPTIVE_SQUARE_CORNER_PIXEL, TEST_ADAPTIVE_SQUARE_CORNER_PIXEL))
        assertEquals(expectedPixel, actualBitmap.getPixel(TEST_GALLERY_ICON_SIZE / 2, TEST_GALLERY_ICON_SIZE / 2))
    }

    @Test
    @GraphicsMode(GraphicsMode.Mode.NATIVE)
    fun `an adaptive icon in a chosen shape draws with its colour filter, as a suspended App's grey-out`() {
        // Arrange
        val inputIcon: Drawable = AdaptiveIconDrawable(ColorDrawable(Color.BLUE), ColorDrawable(Color.RED))
        val inputDrawable: Drawable = ShapeMaskedDrawable(icon = inputIcon, iconShape = IconShape.SQUARE)
        inputDrawable.colorFilter = PorterDuffColorFilter(Color.GRAY, PorterDuff.Mode.SRC_IN)

        // Act
        val actualBitmap: Bitmap = inputDrawable.drawnOntoSquare(sizePx = TEST_GALLERY_ICON_SIZE)

        // Assert
        assertEquals(Color.GRAY, actualBitmap.getPixel(TEST_GALLERY_ICON_SIZE / 2, TEST_GALLERY_ICON_SIZE / 2))
        assertEquals(Color.GRAY, actualBitmap.getPixel(TEST_ADAPTIVE_SQUARE_CORNER_PIXEL, TEST_ADAPTIVE_SQUARE_CORNER_PIXEL))
    }

    @Test
    @GraphicsMode(GraphicsMode.Mode.NATIVE)
    fun `an adaptive icon in a rounded square shape fills beyond a circular system mask`() {
        // Arrange
        val inputIcon: Drawable = AdaptiveIconDrawable(ColorDrawable(Color.BLUE), ColorDrawable(Color.RED))
        val inputDrawable: Drawable = ShapeMaskedDrawable(icon = inputIcon, iconShape = IconShape.ROUNDED_SQUARE)

        // Act
        val actualBitmap: Bitmap = inputDrawable.drawnOntoSquare(sizePx = TEST_GALLERY_ICON_SIZE)

        // Assert
        assertEquals(Color.RED, actualBitmap.getPixel(TEST_ADAPTIVE_ROUNDED_SQUARE_PIXEL, TEST_ADAPTIVE_ROUNDED_SQUARE_PIXEL))
        assertEquals(Color.RED, actualBitmap.getPixel(TEST_GALLERY_ICON_SIZE / 2, TEST_GALLERY_ICON_SIZE / 2))
    }

    @Test
    @GraphicsMode(GraphicsMode.Mode.NATIVE)
    fun `an adaptive icon in a squircle shape fills beyond the inscribed circle`() {
        // Arrange
        val inputIcon: Drawable = AdaptiveIconDrawable(ColorDrawable(Color.BLUE), ColorDrawable(Color.RED))
        val inputDrawable: Drawable = ShapeMaskedDrawable(icon = inputIcon, iconShape = IconShape.SQUIRCLE)

        // Act
        val actualBitmap: Bitmap = inputDrawable.drawnOntoSquare(sizePx = TEST_SQUIRCLE_SIZE_PX)

        // Assert
        assertEquals(Color.RED, actualBitmap.getPixel(TEST_SQUIRCLE_SUPERELLIPSE_PIXEL, TEST_SQUIRCLE_SUPERELLIPSE_PIXEL))
        assertEquals(Color.RED, actualBitmap.getPixel(TEST_SQUIRCLE_SIZE_PX / 2, TEST_SQUIRCLE_SIZE_PX / 2))
    }

    @Test
    @GraphicsMode(GraphicsMode.Mode.NATIVE)
    fun `a squircle is a superellipse reaching beyond rounded rectangle and rounded square corners`() {
        // Arrange
        val inputSquircleDrawable: Drawable = ShapeMaskedDrawable(icon = solidIcon(), iconShape = IconShape.SQUIRCLE)
        val inputRoundedSquareDrawable: Drawable =
            ShapeMaskedDrawable(icon = solidIcon(), iconShape = IconShape.ROUNDED_SQUARE)

        // Act
        val actualSquircleBitmap: Bitmap = inputSquircleDrawable.drawnOntoSquare(sizePx = TEST_SQUIRCLE_SIZE_PX)
        val actualRoundedSquareBitmap: Bitmap = inputRoundedSquareDrawable.drawnOntoSquare(sizePx = TEST_SQUIRCLE_SIZE_PX)

        // Assert
        assertEquals(Color.RED, actualSquircleBitmap.getPixel(TEST_SQUIRCLE_SUPERELLIPSE_PIXEL, TEST_SQUIRCLE_SUPERELLIPSE_PIXEL))
        assertEquals(
            Color.RED,
            actualSquircleBitmap.getPixel(TEST_SQUIRCLE_BEYOND_ROUNDED_SQUARE_PIXEL, TEST_SQUIRCLE_BEYOND_ROUNDED_SQUARE_PIXEL)
        )
        assertEquals(
            Color.TRANSPARENT,
            actualSquircleBitmap.getPixel(TEST_SQUIRCLE_OUTSIDE_CORNER_PIXEL, TEST_SQUIRCLE_OUTSIDE_CORNER_PIXEL)
        )
        assertEquals(
            Color.TRANSPARENT,
            actualSquircleBitmap.getPixel(TEST_DIVERGING_SQUIRCLE_ROUNDED_SQUARE_PIXEL, TEST_DIVERGING_SQUIRCLE_ROUNDED_SQUARE_PIXEL)
        )
        assertEquals(
            Color.RED,
            actualRoundedSquareBitmap.getPixel(TEST_DIVERGING_SQUIRCLE_ROUNDED_SQUARE_PIXEL, TEST_DIVERGING_SQUIRCLE_ROUNDED_SQUARE_PIXEL)
        )
    }

    private fun solidIcon(): BitmapDrawable {
        val inputBitmap: Bitmap = Bitmap.createBitmap(
            TEST_SQUIRCLE_SIZE_PX,
            TEST_SQUIRCLE_SIZE_PX,
            Bitmap.Config.ARGB_8888
        ).apply { eraseColor(Color.RED) }
        return BitmapDrawable(RuntimeEnvironment.getApplication().resources, inputBitmap)
    }

    private fun Drawable.drawnOntoSquare(sizePx: Int): Bitmap {
        setBounds(0, 0, sizePx, sizePx)
        val actualBitmap: Bitmap = Bitmap.createBitmap(sizePx, sizePx, Bitmap.Config.ARGB_8888)
        draw(Canvas(actualBitmap))
        return actualBitmap
    }
}
