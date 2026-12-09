package core.data.icons

import android.graphics.Color
import android.graphics.Path
import android.graphics.Rect
import android.graphics.RectF
import android.graphics.drawable.AdaptiveIconDrawable
import android.graphics.drawable.ColorDrawable
import core.data.icons.model.IconShape
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.pow
import kotlin.math.sign
import kotlin.math.sin

private const val ROUNDED_SQUARE_CORNER_RADIUS_FRACTION: Float = 0.15f
private const val SQUIRCLE_SEGMENTS: Int = 128

/** The exponent of the squircle's superellipse: |x/a|^4 + |y/b|^4 = 1. */
private const val SQUIRCLE_EXPONENT_POWER: Float = 0.5f

/** Sets this Path to the outline [iconShape] draws [bounds] in; the system default is the system adaptive icon mask. */
internal fun Path.setIconShapeMask(bounds: Rect, iconShape: IconShape) {
    reset()
    val frame: RectF = RectF(bounds)
    when (iconShape) {
        IconShape.SYSTEM_DEFAULT -> {
            val adaptiveIcon: AdaptiveIconDrawable = AdaptiveIconDrawable(
                ColorDrawable(Color.TRANSPARENT),
                ColorDrawable(Color.TRANSPARENT)
            ).apply { this.bounds = bounds }
            set(adaptiveIcon.iconMask)
        }

        IconShape.CIRCLE -> addOval(frame, Path.Direction.CW)

        IconShape.SQUIRCLE -> addSuperellipse(frame = frame)

        IconShape.ROUNDED_SQUARE -> addRoundRect(
            frame,
            frame.width() * ROUNDED_SQUARE_CORNER_RADIUS_FRACTION,
            frame.height() * ROUNDED_SQUARE_CORNER_RADIUS_FRACTION,
            Path.Direction.CW
        )

        IconShape.SQUARE -> addRect(frame, Path.Direction.CW)
    }
}

/** Adds a superellipse filling [frame]: flatter sides and fuller corners than a rounded rectangle. */
private fun Path.addSuperellipse(frame: RectF) {
    val centerX: Float = frame.centerX()
    val centerY: Float = frame.centerY()
    val radiusX: Float = frame.width() / 2f
    val radiusY: Float = frame.height() / 2f
    for (segmentIndex: Int in 0 until SQUIRCLE_SEGMENTS) {
        val angleRadians: Double = 2.0 * PI * segmentIndex / SQUIRCLE_SEGMENTS
        val pointX: Float = centerX + radiusX * signedPower(trigValue = cos(angleRadians))
        val pointY: Float = centerY + radiusY * signedPower(trigValue = sin(angleRadians))
        if (segmentIndex == 0) {
            moveTo(pointX, pointY)
        } else {
            lineTo(pointX, pointY)
        }
    }
    close()
}

/** [trigValue] raised to the squircle exponent power, keeping its sign. */
private fun signedPower(trigValue: Double): Float = (sign(trigValue) * abs(trigValue).pow(SQUIRCLE_EXPONENT_POWER.toDouble())).toFloat()
