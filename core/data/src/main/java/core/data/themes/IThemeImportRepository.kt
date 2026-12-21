package core.data.themes

import android.net.Uri

/**
 * Reads and validates a `.rlt` Theme file, previews what it holds and imports it into My
 * themes and the Imported fonts without trusting any part of the file.
 */
interface IThemeImportRepository {
    /**
     * Spools [uri]'s file into private storage, validates every entry and reports what it holds
     * or why Rail refuses it, changing nothing. A [ThemeImportPreviewResult.Ready] keeps the
     * file's staged fonts for the preview and import until [discardPreviewedTheme] or an import.
     */
    suspend fun previewTheme(uri: Uri): ThemeImportPreviewResult

    /**
     * Stores the previewed Theme and its fonts and, when [apply] is set, applies it and returns
     * the look it replaced. Rolls back every font and Theme row it wrote when any step fails and
     * releases the staging.
     */
    suspend fun importPreviewedTheme(apply: Boolean): ThemeImportCommitResult

    /** Releases the previewed Theme's staging, storing nothing. */
    fun discardPreviewedTheme()
}
