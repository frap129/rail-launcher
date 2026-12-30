package core.data.prefs

/** The physical bottom corner a Floating button sits in, independent of the layout direction. */
enum class FloatingButtonCorner {
    BOTTOM_LEFT,
    BOTTOM_RIGHT;

    val isOnLeft: Boolean get() = this == BOTTOM_LEFT
}
