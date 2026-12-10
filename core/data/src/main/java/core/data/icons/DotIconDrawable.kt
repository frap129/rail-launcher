package core.data.icons

import android.graphics.Canvas
import android.graphics.ColorFilter
import android.graphics.Paint
import android.graphics.PixelFormat
import android.graphics.drawable.Drawable
import kotlin.math.min

private const val DOT_DIAMETER_FRACTION: Float = 0.5f

/**
 * A dot in [color], centred in the icon's slot, for the Dots Icon style. Reports [icon]'s
 * intrinsic size (or [ICON_IMAGE_SIZE] when it has none) so the system can badge it.
 */
internal class DotIconDrawable(private val icon: Drawable, color: Int) : Drawable() {
    private val paint: Paint = Paint(Paint.ANTI_ALIAS_FLAG).apply { this.color = color }

    override fun getIntrinsicWidth(): Int = icon.intrinsicWidthOrIconSize()

    override fun getIntrinsicHeight(): Int = icon.intrinsicHeightOrIconSize()

    override fun draw(canvas: Canvas) {
        val radius: Float = min(bounds.width(), bounds.height()) * DOT_DIAMETER_FRACTION / 2f
        canvas.drawCircle(bounds.exactCenterX(), bounds.exactCenterY(), radius, paint)
    }

    override fun setAlpha(alpha: Int) {
        paint.alpha = alpha
    }

    override fun setColorFilter(colorFilter: ColorFilter?) {
        paint.colorFilter = colorFilter
    }

    @Deprecated("Deprecated in Java")
    override fun getOpacity(): Int = PixelFormat.TRANSLUCENT
}
