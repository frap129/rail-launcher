package core.data.testing

import core.data.themes.FIRST_THEME_COPY_NUMBER

/** The suffix the shared [formatDuplicateThemeName] fixture appends before a duplicate copy number. */
const val TEST_DUPLICATE_THEME_SUFFIX: String = " copy"

/** Formats a duplicate Theme name as `sourceName copy`, then `sourceName copy 2`, and so on. */
fun formatDuplicateThemeName(sourceName: String, copyNumber: Int): String = if (copyNumber == FIRST_THEME_COPY_NUMBER) {
    sourceName + TEST_DUPLICATE_THEME_SUFFIX
} else {
    "$sourceName$TEST_DUPLICATE_THEME_SUFFIX $copyNumber"
}
