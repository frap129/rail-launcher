package core.data.fonts

import core.data.appearance.FontId

/** A .ttf or .otf font file the user imported, stored in Rail's private fonts directory under [fontId]. */
data class ImportedFont(val fontId: FontId, val name: String)

/** The name [importedFont] shows, or [fallback] when its file carried no name. */
fun ImportedFont.label(fallback: String): String = name.ifEmpty { fallback }
