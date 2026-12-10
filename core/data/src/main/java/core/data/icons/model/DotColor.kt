package core.data.icons.model

/** How a dot draws its colour: from the icon it replaces, or from the Accent colour. */
enum class DotColor {
    DOMINANT,
    ACCENT;

    companion object {
        /** The name stored in the database and its exported schema for [DEFAULT]. */
        const val DEFAULT_NAME: String = "DOMINANT"

        /** The colour that keeps every dot the colour of the icon it replaces. */
        val DEFAULT: DotColor = DotColor.valueOf(DEFAULT_NAME)
    }
}
