package core.data.themes

/**
 * Formats the name of a duplicate Theme: [sourceName] is the Theme's name and [copyNumber] is
 * [FIRST_THEME_COPY_NUMBER] for the first copy and greater after a collision.
 */
typealias ThemeDuplicateNameFormatter = (sourceName: String, copyNumber: Int) -> String

/** The [ThemeDuplicateNameFormatter] copy number of a duplicate Theme's first copy name. */
const val FIRST_THEME_COPY_NUMBER: Int = 1
