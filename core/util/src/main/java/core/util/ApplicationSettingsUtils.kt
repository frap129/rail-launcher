package core.util

import android.content.ComponentName
import android.content.Context
import android.content.pm.LauncherApps
import android.os.Process
import android.os.UserHandle
import timber.log.Timber

/** Opens the app details of [packageName] in [profile], which may be a work profile. */
fun Context.openApplicationDetailsSettings(packageName: String, profile: UserHandle) {
    openApplicationDetailsSettings(componentName = ComponentName(packageName, ""), profile = profile)
}

/** Opens the app details of [componentName] in [profile], which may be a work profile. */
fun Context.openApplicationDetailsSettings(componentName: ComponentName, profile: UserHandle) {
    val launcherApps: LauncherApps = getSystemService(LauncherApps::class.java)
    runCatching {
        launcherApps.startAppDetailsActivity(componentName, profile, null, null)
    }.onFailure { exception ->
        Timber.w("Could not open app info for %s: %s", profile, exception.logTypeName())
    }
}

/** Opens Rail's own app details. */
fun Context.openApplicationDetailsSettings() {
    openApplicationDetailsSettings(packageName = packageName, profile = Process.myUserHandle())
}
