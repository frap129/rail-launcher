package feature.settings

import core.data.themes.ThemeSnapshot
import core.data.themes.ThemeWallpaper
import core.ui.model.data.NO_THEME_ID
import kotlinx.coroutines.flow.StateFlow

/** What a Theme editor holds unsaved: the [draft] and [wallpaper] it changed and the baseline it started from. */
data class ThemeEditorDraft(
    val mode: ThemeEditorMode,
    val draft: ThemeSnapshot,
    val baseline: ThemeSnapshot,
    val wallpaper: ThemeWallpaper?,
    val baselineWallpaper: ThemeWallpaper?
) {
    /** The saved Theme this draft edits, or [NO_THEME_ID] for a new Theme. */
    val themeId: Long get() = (mode as? ThemeEditorMode.Edit)?.themeId ?: NO_THEME_ID

    /** Whether the draft differs from the snapshot or wallpaper the editor started from. */
    val isDirty: Boolean get() = draft != baseline || wallpaper != baselineWallpaper
}

/**
 * Holds at most one Kept Theme draft: the unsaved draft of a Theme editor that closed without the
 * user saving or discarding it, such as on a Home press. It lives only in memory, so the draft is
 * lost when Rail's process ends, including the restart after a committed Restore.
 */
interface IKeptThemeDraftStore {
    /** The Kept Theme draft, or null while there is none. */
    val keptDraft: StateFlow<ThemeEditorDraft?>

    /** Keeps [draft], unless its Theme was deleted, in place of any older one, whose unsaved wallpaper file is deleted. */
    fun keepDraft(draft: ThemeEditorDraft)

    /** Takes the draft for [themeId] out of the store to resume it, or returns null when none is kept for it. */
    fun takeDraft(themeId: Long): ThemeEditorDraft?

    /** Drops [draft] without deleting its wallpaper file, because an editor already restored the same draft. */
    fun releaseDraft(draft: ThemeEditorDraft)

    /** Deletes the draft kept for [themeId] and its unsaved wallpaper file, if there is one. */
    fun discardDraft(themeId: Long)

    /**
     * Discards the draft kept for the deleted Theme [themeId] and refuses any later one, which an
     * editor still open on that Theme would otherwise leave, deleting its unsaved wallpaper file.
     */
    fun discardDeletedTheme(themeId: Long)
}
