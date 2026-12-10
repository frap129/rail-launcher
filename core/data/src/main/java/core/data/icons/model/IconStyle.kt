package core.data.icons.model

/** How an icon draws: the system or Icon pack icon itself, or a coloured dot in its place. */
enum class IconStyle {
    ICONS,
    DOTS;

    companion object {
        /** The name stored in the database and its exported schema for [DEFAULT]. */
        const val DEFAULT_NAME: String = "ICONS"

        /** The style that keeps today's look, with every icon drawn as its source draws it. */
        val DEFAULT: IconStyle = IconStyle.valueOf(DEFAULT_NAME)
    }
}
