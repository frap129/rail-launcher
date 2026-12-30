package feature.settings

import android.content.res.Configuration
import core.ui.layout.FloatingButtonContentHeight
import core.ui.layout.HomeHeightState

/** A [HomeHeightState] reporting Home's height and its [contentHeightDp] in [orientation]. */
fun createHomeHeightState(contentHeightDp: Int, homeHeightDp: Int, orientation: Int = Configuration.ORIENTATION_PORTRAIT): HomeHeightState =
    HomeHeightState().apply {
        setHeight(heightDp = homeHeightDp)
        setFloatingButtonContentHeight(
            contentHeight = FloatingButtonContentHeight(
                contentHeightDp = contentHeightDp,
                homeHeightDp = homeHeightDp,
                orientation = orientation
            )
        )
    }
