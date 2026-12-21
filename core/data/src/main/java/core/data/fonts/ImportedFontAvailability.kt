package core.data.fonts

import core.data.appearance.FontId

/** The Font ids of these Imported fonts. */
internal fun List<ImportedFont>.importedFontIds(): Set<FontId> = mapTo(mutableSetOf()) { font -> font.fontId }
