package core.util

import android.content.Context
import android.content.pm.PackageInfo
import android.content.pm.PackageManager
import timber.log.Timber

internal const val PACKAGE_INFO_FLAGS: Int = 0

/** Reads this package's version code, returning and logging 0 when it is unavailable. */
fun Context.readAppVersionCode(): Long = packageInfoOrNull(unavailableMessage = "Could not read Rail's version code")?.longVersionCode ?: 0L

/** Reads this package's version name, returning and logging [fallback] when it is unavailable. */
fun Context.readAppVersionName(fallback: String): String {
    val versionName: String? = packageInfoOrNull(unavailableMessage = "Could not read Rail's version name")?.versionName
    if (versionName.isNullOrBlank()) {
        Timber.w("Rail's package has no version name")
        return fallback
    }
    return versionName
}

private fun Context.packageInfoOrNull(unavailableMessage: String): PackageInfo? = try {
    packageManager.getPackageInfo(packageName, PACKAGE_INFO_FLAGS)
} catch (exception: PackageManager.NameNotFoundException) {
    Timber.w("%s: %s", unavailableMessage, exception.logTypeName())
    null
}
