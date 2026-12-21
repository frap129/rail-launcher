package core.data.testing

import core.data.themes.Theme
import core.data.themes.ThemeSnapshot

/** The Theme name the Theme tests share. */
const val TEST_THEME_NAME: String = "Work"

/** The second Theme name the Theme tests share. */
const val TEST_OTHER_THEME_NAME: String = "Weekend"

/** A Theme for the Theme tests. */
fun createTheme(
    id: Long = 1L,
    name: String = TEST_THEME_NAME,
    snapshot: ThemeSnapshot = ThemeSnapshot(),
    isCurrent: Boolean = true
): Theme = Theme(id = id, name = name, snapshot = snapshot, isCurrent = isCurrent)
