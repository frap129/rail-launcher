package core.data.testing

import android.content.ComponentName

/** The screen-lock accessibility service ComponentName tests wire into the lock source. */
val TEST_LOCK_SCREEN_SERVICE_COMPONENT: ComponentName =
    ComponentName(RAIL_PACKAGE_NAME, "core.lifecycle.LockScreenAccessibilityService")
