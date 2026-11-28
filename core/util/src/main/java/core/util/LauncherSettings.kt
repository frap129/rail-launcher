package core.util

import android.content.Context
import android.content.Intent
import android.provider.Settings

/** Opens the system screen for choosing the default Home app. */
fun Context.openDefaultHomeSettings() {
    tryStartActivity(Intent(Settings.ACTION_HOME_SETTINGS))
}
