package core.data.icons

import android.graphics.Canvas
import android.graphics.ColorFilter
import android.graphics.Path
import android.graphics.PixelFormat
import android.graphics.Rect
import android.graphics.drawable.AdaptiveIconDrawable
import android.graphics.drawable.Drawable
import core.data.icons.model.IconShape

/** This drawable's intrinsic width, or [ICON_IMAGE_SIZE] when it has none, as an adaptive icon's layers may. */
internal fun Drawable.intrinsicWidthOrIconSize(): Int {
    val wrappedWidth: Int = intrinsicWidth
    return if (wrappedWidth > 0) wrappedWidth else ICON_IMAGE_SIZE
}

/** This drawable's intrinsic height, or [ICON_IMAGE_SIZE] when it has none, as an adaptive icon's layers may. */
internal fun Drawable.intrinsicHeightOrIconSize(): Int {
    val wrappedHeight: Int = intrinsicHeight
    return if (wrappedHeight > 0) wrappedHeight else ICON_IMAGE_SIZE
}

/**
 * Draws [icon] clipped to [iconShape], reporting [icon]'s intrinsic size (or [ICON_IMAGE_SIZE] when
 * it has none, as an adaptive icon's layers may) so the system can badge it.
 * An adaptive icon in a chosen shape draws its own background and foreground layers, inset as
 * [AdaptiveIconDrawable] insets them, clipped to the shape: the adaptive drawable has already
 * masked itself to the system shape, so drawing it whole could never fill a larger shape.
 */
internal class ShapeMaskedDrawable(private val icon: Drawable, private val iconShape: IconShape) : Drawable() {
    private val mask: Path = Path()
    private val adaptiveIcon: AdaptiveIconDrawable? = icon as? AdaptiveIconDrawable
    private val drawsAdaptiveLayers: Boolean = adaptiveIcon != null && iconShape != IconShape.SYSTEM_DEFAULT
    private val adaptiveLayers: List<Drawable> = if (drawsAdaptiveLayers) adaptiveIcon?.layers.orEmpty() else emptyList()

    override fun getIntrinsicWidth(): Int = icon.intrinsicWidthOrIconSize()

    override fun getIntrinsicHeight(): Int = icon.intrinsicHeightOrIconSize()

    override fun onBoundsChange(bounds: Rect) {
        super.onBoundsChange(bounds)
        mask.setIconShapeMask(bounds = bounds, iconShape = iconShape)
        if (drawsAdaptiveLayers) {
            val layerBounds: Rect = adaptiveLayerBounds(bounds = bounds)
            adaptiveLayers.forEach { adaptiveLayer: Drawable -> adaptiveLayer.bounds = layerBounds }
        } else {
            icon.bounds = bounds
        }
    }

    override fun draw(canvas: Canvas) {
        val checkpoint: Int = canvas.save()
        canvas.clipPath(mask)
        if (drawsAdaptiveLayers) {
            adaptiveLayers.forEach { adaptiveLayer: Drawable -> adaptiveLayer.draw(canvas) }
        } else {
            icon.draw(canvas)
        }
        canvas.restoreToCount(checkpoint)
    }

    override fun setAlpha(alpha: Int) {
        if (drawsAdaptiveLayers) {
            // An adaptive icon applies its alpha to the masked composite, not its layers, so drawn layers take it here.
            adaptiveLayers.forEach { adaptiveLayer: Drawable -> adaptiveLayer.alpha = alpha }
        } else {
            icon.alpha = alpha
        }
    }

    override fun setColorFilter(colorFilter: ColorFilter?) {
        if (drawsAdaptiveLayers) {
            // As with alpha, drawn layers take the filter the adaptive composite would have applied.
            adaptiveLayers.forEach { adaptiveLayer: Drawable -> adaptiveLayer.colorFilter = colorFilter }
        } else {
            icon.colorFilter = colorFilter
        }
    }

    @Deprecated("Deprecated in Java")
    override fun getOpacity(): Int = PixelFormat.TRANSLUCENT
}

/** This adaptive icon's background and foreground layers, in drawing order. */
internal val AdaptiveIconDrawable.layers: List<Drawable> get() = listOfNotNull(background, foreground)

/**
 * The bounds an adaptive icon's layers draw in for [bounds]: centred, wider on every side by the
 * extra inset [AdaptiveIconDrawable] gives its layers.
 */
internal fun adaptiveLayerBounds(bounds: Rect): Rect {
    val halfLayerFraction: Float = 0.5f + AdaptiveIconDrawable.getExtraInsetFraction()
    val halfLayerWidth: Int = (bounds.width() * halfLayerFraction).toInt()
    val halfLayerHeight: Int = (bounds.height() * halfLayerFraction).toInt()
    return Rect(
        bounds.centerX() - halfLayerWidth,
        bounds.centerY() - halfLayerHeight,
        bounds.centerX() + halfLayerWidth,
        bounds.centerY() + halfLayerHeight
    )
}
