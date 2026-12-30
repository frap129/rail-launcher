package core.data.testing

import core.data.prefs.FloatingButtonActionSlot
import core.data.prefs.FloatingButtonSettings
import core.data.prefs.TapAction

/** The Floating button's fixed choices. */
val TEST_FLOATING_BUTTON_FIXED_CHOICES: List<TapAction> = listOf(
    TapAction.OpenSearch,
    TapAction.OpenAppList,
    TapAction.OpenAgenda
)

/** Floating button settings with the button on and its Tap action naming [key]. */
fun createEnabledFloatingButtonSettings(key: String): FloatingButtonSettings =
    FloatingButtonSettings(enabled = true, tapAction = TapAction.Launchable(key = key))

/** Each Floating button action with the other action beside it. */
val TEST_FLOATING_BUTTON_ACTION_SLOT_PAIRS: List<Pair<FloatingButtonActionSlot, FloatingButtonActionSlot>> = listOf(
    FloatingButtonActionSlot.Tap to FloatingButtonActionSlot.SwipeUp,
    FloatingButtonActionSlot.SwipeUp to FloatingButtonActionSlot.Tap
)
