package core.ui.theme

import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import core.data.appearance.IconSize
import core.ui.layout.minTouchTargetSize

/** The space one Launchable's icon takes in a launcher row: its slot and the padding inside it. */
@Immutable
data class LaunchableIconMetrics(
    /** The square the icon occupies; the row height follows it. */
    val slot: Dp,
    /** The padding between the slot's edge and the artwork, which sets the label spacing. */
    val padding: Dp
) {
    /** The size of the drawn icon inside its slot. */
    val artwork: Dp get() = slot - padding * 2

    /** The distance from the slot's edge to its centre, where a Pop-up anchors. */
    val centerOffset: Dp get() = slot / 2

    /** The size of a glyph inside a badge that fills the slot, half the slot so it follows the Icon size. */
    val badgeGlyph: Dp get() = slot / 2
}

/** The default slot's padding as a share of its size, so the label spacing follows the Icon size. */
private const val PADDING_TO_SLOT: Float = 10f / 64f

/** The square an icon draws in for this [IconSize]; the smallest is the shared minimum touch target. */
private val IconSize.slot: Dp
    get() = when (this) {
        IconSize.SMALL -> minTouchTargetSize
        IconSize.DEFAULT -> 64.dp
        IconSize.LARGE -> 80.dp
        IconSize.EXTRA_LARGE -> 96.dp
    }

/** The launcher row metrics for [iconSize]. */
fun resolveLaunchableIconMetrics(iconSize: IconSize): LaunchableIconMetrics {
    val slot: Dp = iconSize.slot
    return LaunchableIconMetrics(slot = slot, padding = slot * PADDING_TO_SLOT)
}

/** The launcher row metrics at the default Icon size, for Launchable icons outside the launcher surfaces. */
val defaultLaunchableIconMetrics: LaunchableIconMetrics = resolveLaunchableIconMetrics(iconSize = IconSize.DEFAULT)

/** The launcher row metrics AppTheme resolved for the chosen Icon size. */
@Composable
fun launchableIconMetrics(): LaunchableIconMetrics = LocalResolvedAppearance.current.iconMetrics
