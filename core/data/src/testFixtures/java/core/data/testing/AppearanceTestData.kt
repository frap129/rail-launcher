package core.data.testing

import core.data.appearance.AccentColor
import core.data.appearance.AccentColorPalette
import core.data.appearance.FontId
import core.data.fonts.ImportedFont

/** The custom Accent colour the Appearance tests store. */
val TEST_ACCENT_COLOR: AccentColor.Custom = AccentColorPalette.blue

/** The Material You Accent colour the Appearance tests resolve to. */
const val TEST_MATERIAL_YOU_ACCENT_COLOR_ARGB: Int = 0xFF00696D.toInt()

/** The Font id the Imported font tests store. */
val TEST_IMPORTED_FONT_ID: FontId = FontId("6f2b1a4c-8d3e-4f5a-9b7c-0d1e2f3a4b5c_Test Font.ttf")

/** The name the Imported font tests show. */
const val TEST_IMPORTED_FONT_NAME: String = "Test Font"

/** The Imported font the Appearance tests store. */
val TEST_IMPORTED_FONT: ImportedFont = ImportedFont(fontId = TEST_IMPORTED_FONT_ID, name = TEST_IMPORTED_FONT_NAME)
