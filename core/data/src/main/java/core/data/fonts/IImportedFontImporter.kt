package core.data.fonts

import android.net.Uri

/**
 * Imports a font file the user picked from the system file picker as an Imported font. Rail keeps
 * one Imported font under 50 MiB; Android backup and device transfer exclude Imported fonts
 * (ADR 0007), so a restored device asks the user to import them again.
 */
interface IImportedFontImporter {
    /** Copies [uri]'s .ttf or .otf file into Rail's private fonts directory. */
    suspend fun importFont(uri: Uri): FontImportResult
}

/** The outcome of importing a font file. */
sealed interface FontImportResult {
    /** The Imported font Rail stored. */
    data class Success(val importedFont: ImportedFont) : FontImportResult

    /** The picked file is not a .ttf or .otf file that loads as a font. */
    data object NotAFont : FontImportResult

    /** The file is over the per-file size limit. */
    data object TooLarge : FontImportResult
}
