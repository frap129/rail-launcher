package core.data.icons.model

/** How an icon draws its outline: the system default, or one shape every icon follows. */
enum class IconShape {
    SYSTEM_DEFAULT,
    CIRCLE,
    SQUIRCLE,
    ROUNDED_SQUARE,
    SQUARE;

    companion object {
        /** The name stored in the database and its exported schema for [DEFAULT]. */
        const val DEFAULT_NAME: String = "SYSTEM_DEFAULT"

        /** The shape that keeps today's look, with every icon drawn as its source draws it. */
        val DEFAULT: IconShape = IconShape.valueOf(DEFAULT_NAME)
    }
}
