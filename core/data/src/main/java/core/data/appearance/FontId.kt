package core.data.appearance

import core.data.fonts.ImportedFont
import core.data.fonts.importedFontIds

/** Every Font id Rail ships a Bundled font for, the canonical set `core:ui` maps to font resources. */
val BUNDLED_FONT_IDS: Set<FontId> = setOf(
    FontId.SPACE_GROTESK,
    FontId.FRAUNCES,
    FontId.ATKINSON_HYPERLEGIBLE
)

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

/** Whether [fontId] names an Imported font: neither the system font nor a Bundled font. */
fun isImportedFont(fontId: FontId): Boolean = fontId != FontId.SYSTEM && fontId !in BUNDLED_FONT_IDS

/** Whether Rail can draw [fontId] while only [importedFontIds] are stored: the system and Bundled fonts always draw. */
fun canDrawFont(fontId: FontId, importedFontIds: Set<FontId>): Boolean = !isImportedFont(fontId = fontId) || fontId in importedFontIds

/** Whether Rail can draw [fontId] while [importedFonts] are stored. */
fun canDrawFont(fontId: FontId, importedFonts: List<ImportedFont>): Boolean =
    canDrawFont(fontId = fontId, importedFontIds = importedFonts.importedFontIds())
