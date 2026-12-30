package core.data.prefs

/** Which of the Floating button's two actions a stored setting or picker names. */
enum class FloatingButtonActionSlot {
    Tap,
    SwipeUp;

    /** Picks the value for this slot from the Tap and Swipe-up values. */
    fun <T> select(tap: T, swipeUp: T): T = when (this) {
        Tap -> tap
        SwipeUp -> swipeUp
    }

    /**
     * Whether this Floating button action is optional: its picker offers None, Home hides it while
     * unset instead of showing a placeholder, and swiping up on an unresolved target opens settings.
     */
    val isOptional: Boolean
        get() = when (this) {
            Tap -> false
            SwipeUp -> true
        }
}
