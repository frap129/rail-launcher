package core.ui.layout

import android.content.Context
import android.content.res.Configuration
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import core.util.displaySafeHeightDp
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/** The last safe Home height and Floating button content height reported by the launcher, shared with Settings. */
class HomeHeightState {
    private val current: MutableStateFlow<Int?> = MutableStateFlow(null)
    private val floatingButtonContent: MutableStateFlow<FloatingButtonContentHeight?> = MutableStateFlow(null)

    val heightDp: StateFlow<Int?> = current.asStateFlow()

    val floatingButtonContentHeight: StateFlow<FloatingButtonContentHeight?> = floatingButtonContent.asStateFlow()

    fun setHeight(heightDp: Int) {
        if (heightDp > 0) {
            current.value = heightDp
        }
    }

    fun setFloatingButtonContentHeight(contentHeight: FloatingButtonContentHeight) {
        if (contentHeight.contentHeightDp > 0 && contentHeight.homeHeightDp > 0) {
            floatingButtonContent.value = contentHeight
        }
    }
}

/** The current window's safe height in dp, updating when the configuration changes. */
@Composable
fun rememberDisplaySafeHeightDp(): Int {
    val context: Context = LocalContext.current
    val configuration: Configuration = LocalConfiguration.current
    return remember(context, configuration) { displaySafeHeightDp(context = context) }
}
