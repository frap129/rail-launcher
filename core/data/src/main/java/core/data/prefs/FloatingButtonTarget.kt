package core.data.prefs

import core.data.launchables.model.Launchable

/** What a Floating button action resolves to right now. */
sealed interface FloatingButtonTarget {
    /** The stored action is not a Launchable: a fixed choice or unset, which its owner handles. */
    data object NotLaunchable : FloatingButtonTarget

    /** The action is waiting for Home readiness or its Shortcut's first classification. */
    data object Loading : FloatingButtonTarget

    /** The action resolves to [launchable]. */
    data class LaunchableTarget(val launchable: Launchable) : FloatingButtonTarget

    /** The Launchable action is gone, unresolved, Kept by a Locked Profile or not offered, so the action cannot run. */
    data object Placeholder : FloatingButtonTarget
}

/** The stored Floating button settings paired with the targets of their Tap and Swipe-up actions. */
data class FloatingButtonResolution(
    val settings: FloatingButtonSettings,
    val tapTarget: FloatingButtonTarget,
    val swipeUpTarget: FloatingButtonTarget
)

/** The resolved target of [slot]'s action in this resolution. */
fun FloatingButtonResolution.targetFor(slot: FloatingButtonActionSlot): FloatingButtonTarget =
    slot.select(tap = tapTarget, swipeUp = swipeUpTarget)
