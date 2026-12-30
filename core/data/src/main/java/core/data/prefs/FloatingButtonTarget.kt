package core.data.prefs

import core.data.launchables.model.Launchable

/** What a Floating button Tap action resolves to right now. */
sealed interface FloatingButtonTarget {
    /** The stored Tap action is not a Launchable: a fixed choice or unset, which its owner handles. */
    data object NotLaunchable : FloatingButtonTarget

    /** The Tap action is waiting for Home readiness or its Shortcut's first classification. */
    data object Loading : FloatingButtonTarget

    /** The action resolves to [launchable]. */
    data class LaunchableTarget(val launchable: Launchable) : FloatingButtonTarget

    /** The Launchable action is gone, unresolved, Kept by a Locked Profile or not offered, so the button shows a placeholder. */
    data object Placeholder : FloatingButtonTarget
}

/** The stored Floating button settings paired with the target of their Tap action. */
data class FloatingButtonResolution(val settings: FloatingButtonSettings, val target: FloatingButtonTarget)
