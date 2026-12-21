package core.data.themes

import kotlinx.coroutines.flow.Flow

/** Rail's saved Themes and the live look they apply to. */
interface IThemeRepository {
    /**
     * The saved Themes, with every Theme whose snapshot matches the live look marked current
     * and pinned first; none is current when none matches.
     */
    val themes: Flow<List<Theme>>

    /** Saves the current look under [name] as a new Theme, ignoring a blank name. */
    suspend fun saveTheme(name: String)

    /** Renames [theme] to [name], ignoring a blank name and leaving the live look unchanged. */
    suspend fun renameTheme(theme: Theme, name: String)

    /**
     * Saves an independent copy of [theme]'s snapshot under a name no saved Theme uses, formatted
     * by [formatDuplicateName] and shortened to the name limit by shortening the source name,
     * leaving the live look unchanged.
     */
    suspend fun duplicateTheme(theme: Theme, formatDuplicateName: ThemeDuplicateNameFormatter)

    /** Deletes [theme] and leaves the live look unchanged, even when [theme] is current. */
    suspend fun deleteTheme(theme: Theme)

    /**
     * Applies [theme]'s settings in one transaction and returns the look it replaced. An Icon
     * pack that is not installed applies with the System pack, and a Font that cannot be drawn
     * applies with the system font.
     */
    suspend fun applyTheme(theme: Theme): ThemeSnapshot

    /** Restores [previousLook], the look [applyTheme] returned before it replaced the live look. */
    suspend fun undoApply(previousLook: ThemeSnapshot)
}
