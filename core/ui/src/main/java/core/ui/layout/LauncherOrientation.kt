package core.ui.layout

import android.content.pm.ActivityInfo
import android.os.Build

/** Whether Android 16+ ignores orientation requests at Rail's large-screen width. */
fun isRotationForced(smallestScreenWidthDp: Int, sdkInt: Int): Boolean =
    sdkInt >= Build.VERSION_CODES.BAKLAVA && isLargeScreen(widthDp = smallestScreenWidthDp)

/** Resolves the stored Rotate Home choice, defaulting by the screen's smallest width unless Android forces rotation. */
fun resolveRotateHome(rotateHome: Boolean?, smallestScreenWidthDp: Int, sdkInt: Int): Boolean =
    isRotationForced(smallestScreenWidthDp = smallestScreenWidthDp, sdkInt = sdkInt) ||
        (rotateHome ?: isLargeScreen(widthDp = smallestScreenWidthDp))

/**
 * Locks Home to portrait when Rotate Home is off and lets it follow the system's
 * auto-rotate setting when it is on.
 */
fun resolveRequestedOrientation(smallestScreenWidthDp: Int, rotateHome: Boolean?, sdkInt: Int): Int =
    if (resolveRotateHome(rotateHome = rotateHome, smallestScreenWidthDp = smallestScreenWidthDp, sdkInt = sdkInt)) {
        ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED
    } else {
        ActivityInfo.SCREEN_ORIENTATION_PORTRAIT
    }
