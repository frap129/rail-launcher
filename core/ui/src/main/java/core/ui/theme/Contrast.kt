package core.ui.theme

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance

private const val WCAG_CONTRAST_OFFSET: Float = 0.05f
private const val DARK_SURFACE_LUMINANCE_THRESHOLD: Float = 0.5f

/** The WCAG 2 contrast ratio between this colour and [other], from 1 to 21. */
fun Color.contrastRatio(other: Color): Float {
    val firstLuminance: Float = luminance()
    val secondLuminance: Float = other.luminance()
    val lighter: Float = maxOf(firstLuminance, secondLuminance)
    val darker: Float = minOf(firstLuminance, secondLuminance)
    return (lighter + WCAG_CONTRAST_OFFSET) / (darker + WCAG_CONTRAST_OFFSET)
}

/** Whether this surface is dark enough for light content to read better on it. */
fun Color.isDarkSurface(): Boolean = luminance() < DARK_SURFACE_LUMINANCE_THRESHOLD
