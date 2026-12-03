package core.data.appearance

/**
 * The id of the Font Rail draws its text in: [SYSTEM], a Bundled font's id or an Imported font's id.
 */
data class FontId(val value: String) {
    companion object {
        /** The name stored in the database and its exported schema for [SYSTEM]. */
        const val DEFAULT_NAME: String = "SYSTEM"

        /** The system font, Rail's default Font. */
        val SYSTEM: FontId = FontId(DEFAULT_NAME)

        /** Space Grotesk, a Bundled font. */
        val SPACE_GROTESK: FontId = FontId("SPACE_GROTESK")

        /** Fraunces, a Bundled font. */
        val FRAUNCES: FontId = FontId("FRAUNCES")

        /** Atkinson Hyperlegible, a Bundled font. */
        val ATKINSON_HYPERLEGIBLE: FontId = FontId("ATKINSON_HYPERLEGIBLE")
    }
}
