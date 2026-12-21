package core.data.themes

import kotlinx.coroutines.flow.Flow

/** Rail's bundled ready-made Themes and whether each matches the live look. */
interface IReadyMadeThemeRepository {
    /**
     * Every readable bundled ready-made Theme, marked current when its resolved snapshot matches
     * the live look; a broken manifest is logged with Timber and skipped.
     */
    val themes: Flow<List<ReadyMadeTheme>>
}
