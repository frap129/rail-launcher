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

/** The stored base name of the Imported font [fontId], sanitized from its file name or empty when it has none. */
internal fun importedFontBaseName(fontId: FontId): String =
    ImportedFontFileName.sanitize(baseName = ImportedFontFileName.displayName(fileName = fontId.value))

/** The display name of the Imported font [fontId], falling back to its stored id when its base name is empty. */
internal fun importedFontDisplayName(fontId: FontId): String = importedFontBaseName(fontId = fontId).ifEmpty { fontId.value }
