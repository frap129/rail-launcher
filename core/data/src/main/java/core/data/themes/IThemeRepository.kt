package core.data.themes

import kotlinx.coroutines.flow.Flow

/** Rail's saved Themes and the live look they apply to. */
interface IThemeRepository {
    /**
     * The saved Themes, with every Theme whose snapshot matches the live look marked current
     * and pinned first; none is current when none matches.
     */
    val themes: Flow<List<Theme>>

    /** Saves the current look under [name] as a new Theme. */
    suspend fun saveTheme(name: String)

    /**
     * Applies [theme]'s settings in one transaction and returns the look it replaced. An Icon
     * pack that is not installed applies with the System pack, and a Font that cannot be drawn
     * applies with the system font.
     */
    suspend fun applyTheme(theme: Theme): ThemeSnapshot

    /** Restores [previousLook], the look [applyTheme] returned before it replaced the live look. */
    suspend fun undoApply(previousLook: ThemeSnapshot)
}
