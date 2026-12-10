package core.data.icons

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.ColorFilter
import android.graphics.Paint
import android.graphics.Path
import android.graphics.PixelFormat
import android.graphics.Rect
import android.graphics.drawable.Drawable
import core.data.icons.model.IconShape
import kotlin.math.min
import kotlin.math.roundToInt

private const val RESHAPED_ICON_FRACTION: Float = 0.72f
private const val DOMINANT_COLOR_SAMPLE_SIZE_PX: Int = 48
private const val DOMINANT_COLOR_BUCKET_SHIFT: Int = 5
private const val OPAQUE_ALPHA_THRESHOLD: Int = 128

/**
 * The average colour of this drawable's most frequent opaque colour bucket, or grey when the
 * icon has no opaque pixels (a fully transparent icon): the tint a plate or a dominant-colour
 * dot draws in from the icon itself. The grey is the empty-icon fallback shared with the
 * Reshape plate, not an Accent-colour fallback — an Accent colour dot always carries its colour.
 */
internal fun Drawable.dominantColor(): Int {
    val sampleWidth: Int = intrinsicWidth.takeIf { width -> width > 0 }?.coerceAtMost(DOMINANT_COLOR_SAMPLE_SIZE_PX)
        ?: DOMINANT_COLOR_SAMPLE_SIZE_PX
    val sampleHeight: Int = intrinsicHeight.takeIf { height -> height > 0 }?.coerceAtMost(DOMINANT_COLOR_SAMPLE_SIZE_PX)
        ?: DOMINANT_COLOR_SAMPLE_SIZE_PX
    val bitmap: Bitmap = Bitmap.createBitmap(sampleWidth, sampleHeight, Bitmap.Config.ARGB_8888)
    val previousBounds: Rect = Rect(bounds)
    bounds = Rect(0, 0, sampleWidth, sampleHeight)
    draw(Canvas(bitmap))
    bounds = previousBounds
    val buckets: MutableMap<Int, IntArray> = mutableMapOf()
    for (x: Int in 0 until sampleWidth) {
        for (y: Int in 0 until sampleHeight) {
            val pixel: Int = bitmap.getPixel(x, y)
            if (Color.alpha(pixel) < OPAQUE_ALPHA_THRESHOLD) {
                continue
            }
            val bucket: Int = bucketOf(pixel = pixel)
            val totals: IntArray = buckets.getOrPut(bucket) { intArrayOf(0, 0, 0, 0) }
            totals[0] += Color.red(pixel)
            totals[1] += Color.green(pixel)
            totals[2] += Color.blue(pixel)
            totals[3] += 1
        }
    }
    val dominantTotals: IntArray = buckets.values.maxByOrNull { totals -> totals[3] } ?: return Color.GRAY
    val count: Int = dominantTotals[3]
    return Color.rgb(
        dominantTotals[0] / count,
        dominantTotals[1] / count,
        dominantTotals[2] / count
    )
}

private fun bucketOf(pixel: Int): Int {
    val redBucket: Int = Color.red(pixel) shr DOMINANT_COLOR_BUCKET_SHIFT
    val greenBucket: Int = Color.green(pixel) shr DOMINANT_COLOR_BUCKET_SHIFT
    val blueBucket: Int = Color.blue(pixel) shr DOMINANT_COLOR_BUCKET_SHIFT
    return (redBucket shl 6) or (greenBucket shl 3) or blueBucket
}

/**
 * A non-adaptive [icon] scaled onto a plate in plateColor, clipped to [iconShape]: the plate
 * is the average colour of the icon's most frequent colour bucket, sampled when the icon loads,
 * so an older icon matches the adaptive icons beside it instead of sitting in its own shape.
 * Reports [icon]'s intrinsic size (or [ICON_IMAGE_SIZE] when it has none) so the system can
 * badge it.
 */
internal class ReshapedIconDrawable(private val icon: Drawable, private val iconShape: IconShape, plateColor: Int) : Drawable() {
    private val mask: Path = Path()
    private val platePaint: Paint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = plateColor }

    override fun getIntrinsicWidth(): Int = icon.intrinsicWidthOrIconSize()

    override fun getIntrinsicHeight(): Int = icon.intrinsicHeightOrIconSize()

    override fun onBoundsChange(bounds: Rect) {
        super.onBoundsChange(bounds)
        mask.setIconShapeMask(bounds = bounds, iconShape = iconShape)
        icon.bounds = reshapedBounds(bounds = bounds)
    }

    override fun draw(canvas: Canvas) {
        val checkpoint: Int = canvas.save()
        canvas.clipPath(mask)
        canvas.drawPath(mask, platePaint)
        icon.draw(canvas)
        canvas.restoreToCount(checkpoint)
    }

    override fun setAlpha(alpha: Int) {
        platePaint.alpha = alpha
        icon.alpha = alpha
    }

    override fun setColorFilter(colorFilter: ColorFilter?) {
        platePaint.colorFilter = colorFilter
        icon.colorFilter = colorFilter
    }

    @Deprecated("Deprecated in Java")
    override fun getOpacity(): Int = PixelFormat.TRANSLUCENT

    /** This icon fitted and centred in [bounds] at [RESHAPED_ICON_FRACTION] of its smaller side. */
    private fun reshapedBounds(bounds: Rect): Rect {
        val slotSize: Int = (min(bounds.width(), bounds.height()) * RESHAPED_ICON_FRACTION).roundToInt()
        val slotLeft: Int = bounds.left + (bounds.width() - slotSize) / 2
        val slotTop: Int = bounds.top + (bounds.height() - slotSize) / 2
        val fitted: Rect = fittedBounds(
            intrinsicWidth = icon.intrinsicWidth,
            intrinsicHeight = icon.intrinsicHeight,
            sizePx = slotSize
        )
        return Rect(slotLeft + fitted.left, slotTop + fitted.top, slotLeft + fitted.right, slotTop + fitted.bottom)
    }
}
