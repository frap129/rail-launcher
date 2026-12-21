package core.data.fonts

import core.data.appearance.FontId
import core.data.appearance.isImportedFont
import java.io.File
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** The Font ids of these Imported fonts. */
internal fun List<ImportedFont>.importedFontIds(): Set<FontId> = mapTo(mutableSetOf()) { font -> font.fontId }

/** The Imported Font ids among [fontIds] that this store can draw right now, read off the main thread. */
internal suspend fun IImportedFontStore.availableImportedFontIds(fontIds: List<FontId>): Set<FontId> = withContext(Dispatchers.IO) {
    fontIds.filter(::isImportedFont).distinct().filterTo(mutableSetOf()) { fontId ->
        val file: File? = fontFile(fontId = fontId)
        file != null && isFontFile(file = file)
    }
}
