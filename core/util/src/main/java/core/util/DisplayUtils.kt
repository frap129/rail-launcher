package core.util

import android.content.Context
import android.graphics.Insets
import android.view.WindowInsets
import android.view.WindowManager
import android.view.WindowMetrics
import kotlin.math.roundToInt

fun Int.toPx(context: Context) = (this * context.resources.displayMetrics.density).roundToInt()
fun Int.toDp(context: Context) = this / context.resources.displayMetrics.density
fun screenHeightPx(context: Context) = context.resources.displayMetrics.heightPixels
fun screenHeightDp(context: Context) = screenHeightPx(context).toDp(context)

/** The current window's height in dp inside its system bar insets. */
fun displaySafeHeightDp(context: Context): Int {
    val windowManager: WindowManager = context.getSystemService(WindowManager::class.java)
    val metrics: WindowMetrics = windowManager.currentWindowMetrics
    val insets: Insets = metrics.windowInsets.getInsetsIgnoringVisibility(WindowInsets.Type.systemBars())
    val safeHeightPx: Int = metrics.bounds.height() - insets.top - insets.bottom
    return safeHeightPx.toDp(context).toInt()
}
