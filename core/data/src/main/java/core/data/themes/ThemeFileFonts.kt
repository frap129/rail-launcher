package core.data.themes

import core.data.appearance.FontId
import core.data.appearance.isImportedFont
import core.data.fonts.ImportedFontFileName

/** The Imported fonts [this] snapshot uses: the primary font, then the decorative font while Two-font mode is on, each once. */
internal fun ThemeSnapshot.usedImportedFontIds(): List<FontId> = buildList {
    if (isImportedFont(fontId = fontId)) add(fontId)
    val decorative: FontId? = decorativeFontId?.takeIf { fontIdValue -> twoFontMode && isImportedFont(fontId = fontIdValue) }
    if (decorative != null && decorative != fontId) add(decorative)
}

/** The display name of the Imported font [fontId], falling back to its stored id when the file name carries none. */
internal fun importedFontDisplayName(fontId: FontId): String =
    ImportedFontFileName.displayName(fileName = fontId.value).ifEmpty { fontId.value }
