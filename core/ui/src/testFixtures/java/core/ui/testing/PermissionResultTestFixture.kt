package core.ui.testing

import android.content.Intent
import android.content.pm.PackageManager
import androidx.activity.ComponentActivity
import androidx.compose.ui.test.junit4.AndroidComposeTestRule
import org.robolectric.Shadows.shadowOf

/** The result extra used by AndroidX's runtime-permission contract. */
const val PERMISSION_GRANT_RESULTS_EXTRA: String =
    "androidx.activity.result.contract.extra.PERMISSION_GRANT_RESULTS"

/** Builds the permission result [Intent] expected by AndroidX's runtime-permission contract. */
fun permissionResultIntent(granted: Boolean): Intent = Intent().putExtra(
    PERMISSION_GRANT_RESULTS_EXTRA,
    intArrayOf(if (granted) PackageManager.PERMISSION_GRANTED else PackageManager.PERMISSION_DENIED)
)

/** Returns the request code of the Activity result waiting for this test's dispatch. */
fun AndroidComposeTestRule<*, ComponentActivity>.permissionRequestCode(): Int {
    val mockActivity: ComponentActivity = activity
    return checkNotNull(shadowOf(mockActivity).nextStartedActivityForResult).requestCode
}

/** Dispatches a runtime-permission result to the waiting request, or to [requestCode] when supplied. */
fun AndroidComposeTestRule<*, ComponentActivity>.dispatchPermissionResult(
    resultCode: Int,
    requestCode: Int? = null,
    resultIntent: Intent? = null
) {
    val mockActivity: ComponentActivity = activity
    val inputRequestCode: Int = requestCode ?: permissionRequestCode()
    runOnIdle {
        mockActivity.activityResultRegistry.dispatchResult(inputRequestCode, resultCode, resultIntent)
    }
}
