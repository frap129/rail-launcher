package core.util

import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.provider.Settings

/** The system's detail page for one accessibility service, which is not a public Settings constant. */
internal const val ACTION_ACCESSIBILITY_DETAILS_SETTINGS: String = "android.settings.ACCESSIBILITY_DETAILS_SETTINGS"

/** Opens the system screen for choosing the default Home app. */
fun Context.openDefaultHomeSettings() {
    tryStartActivity(Intent(Settings.ACTION_HOME_SETTINGS))
}

/** Opens [serviceComponent]'s accessibility entry, falling back to the accessibility settings list. */
fun Context.openAccessibilitySettings(serviceComponent: ComponentName) {
    tryStartActivity(
        intent = Intent(ACTION_ACCESSIBILITY_DETAILS_SETTINGS)
            .putExtra(Intent.EXTRA_COMPONENT_NAME, serviceComponent.flattenToString()),
        fallbackIntent = Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS)
    )
}
