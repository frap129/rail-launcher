package core.data.themes

import kotlinx.coroutines.flow.Flow

/** Rail's saved Themes and the live look they apply to. */
interface IThemeRepository {
    /**
     * The saved Themes, with every Theme whose snapshot matches the live look marked current
     * and pinned first; none is current when none matches.
     */
    val themes: Flow<List<Theme>>

    /** The snapshot of the live look, read without writing anything. */
    suspend fun currentLook(): ThemeSnapshot

    /** Saves the current look under [name] as a new Theme, ignoring a blank name. */
    suspend fun saveTheme(name: String)

    /** Saves [snapshot] under [name] as a new Theme, ignoring a blank name and leaving the live look unchanged. */
    suspend fun saveTheme(name: String, snapshot: ThemeSnapshot)

    /**
     * Saves an Imported Theme named [name] with [snapshot] and, when [apply] is set, applies it in
     * the same transaction, reporting whether it was saved with or without applying or the name
     * was blank. Leaves the live look unchanged when [apply] is false.
     */
    suspend fun importTheme(name: String, snapshot: ThemeSnapshot, apply: Boolean): ThemeImportSaveResult

    /**
     * Replaces the snapshot of the Theme with [themeId], keeping its name and id and leaving the
     * live look unchanged. Returns false when no Theme has [themeId].
     */
    suspend fun updateTheme(themeId: Long, snapshot: ThemeSnapshot): Boolean

    /** Renames [theme] to [name], ignoring a blank name and leaving the live look unchanged. */
    suspend fun renameTheme(theme: Theme, name: String)

    /**
     * Saves an independent copy of [theme]'s snapshot under a name no saved Theme uses, formatted
     * by [formatDuplicateName] and shortened to the name limit by shortening the source name,
     * leaving the live look unchanged.
     */
    suspend fun duplicateTheme(theme: Theme, formatDuplicateName: ThemeDuplicateNameFormatter)

    /**
     * Saves an independent copy of the read-only [theme]'s snapshot as a new saved Theme under a
     * name no saved Theme uses, formatted by [formatDuplicateName] from [sourceName] and
     * shortened to the name limit by shortening [sourceName], leaving the live look unchanged.
     * Returns the new saved Theme's id, or null when no name could be formed.
     */
    suspend fun duplicateTheme(theme: ReadyMadeTheme, sourceName: String, formatDuplicateName: ThemeDuplicateNameFormatter): Long?

    /** Deletes [theme] and leaves the live look unchanged, even when [theme] is current. */
    suspend fun deleteTheme(theme: Theme)

    /**
     * Applies [snapshot]'s settings in one transaction and returns the look it replaced. An Icon
     * pack that is not installed applies with the System pack, and a Font that cannot be drawn
     * applies with the system font.
     */
    suspend fun applyTheme(snapshot: ThemeSnapshot): ThemeSnapshot

    /** Restores [previousLook], the look [applyTheme] returned before it replaced the live look. */
    suspend fun undoApply(previousLook: ThemeSnapshot)
}
