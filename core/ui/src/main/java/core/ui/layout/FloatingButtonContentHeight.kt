package core.ui.layout

/**
 * The Home content height the Floating button clamps against, in dp, the Home height it was
 * measured on and the display orientation of that measurement.
 */
data class FloatingButtonContentHeight(val contentHeightDp: Int, val homeHeightDp: Int, val orientation: Int)
