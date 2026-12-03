package core.data.fonts

import core.data.appearance.FontId
import java.io.File
import java.io.InputStream
import kotlinx.coroutines.flow.StateFlow

/**
 * Stores the Imported fonts Rail keeps in its private fonts directory under `filesDir`. Android
 * backup and device transfer exclude that directory (ADR 0007), so a restored device re-imports
 * them. Every read and write runs off the main thread.
 */
interface IImportedFontStore {
    /** Every Imported font Rail stores that it can draw, sorted by name, or null until it has read them. */
    val importedFonts: StateFlow<List<ImportedFont>?>

    /** Reads the stored Imported fonts, keeping only the files Rail can draw. */
    suspend fun refresh()

    /** The file of the Imported font [fontId], or null when Rail does not store it. */
    suspend fun fontFile(fontId: FontId): File?

    /** Writes [source] as the file named [fileName], deleting it when it passes [maxBytes]. */
    suspend fun write(fileName: String, source: InputStream, maxBytes: Long): FontWriteResult

    /** Deletes the Imported font [fontId] and its file. */
    suspend fun deleteFont(fontId: FontId)
}

/** The outcome of writing an Imported font file. */
sealed interface FontWriteResult {
    /** The file Rail wrote. */
    data class Written(val file: File) : FontWriteResult

    /** The file is over the per-file size limit. */
    data object TooLarge : FontWriteResult

    /** The name was unsafe or the file could not be written. */
    data object Failed : FontWriteResult
}
