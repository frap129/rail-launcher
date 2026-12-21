package feature.settings

import core.data.themes.ThemeWallpaper
import core.data.wallpapers.IThemeWallpaperStore
import core.data.wallpapers.deleteUnsavedWallpaper
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.getAndUpdate

/** Holds the Kept Theme draft in memory, deleting an abandoned draft's wallpaper through [wallpaperStore]. */
class IKeptThemeDraftStoreImpl(private val wallpaperStore: IThemeWallpaperStore) : IKeptThemeDraftStore {
    private val keptDraftStore: MutableStateFlow<ThemeEditorDraft?> = MutableStateFlow(null)

    /** Theme ids are never reused, because their table numbers them with AUTOINCREMENT. */
    private val deletedThemeIds: MutableSet<Long> = mutableSetOf()

    override val keptDraft: StateFlow<ThemeEditorDraft?> = keptDraftStore.asStateFlow()

    override fun keepDraft(draft: ThemeEditorDraft) {
        if (draft.themeId in deletedThemeIds) {
            wallpaperStore.deleteUnsavedWallpaper(wallpaper = draft.wallpaper)
            return
        }
        val olderWallpaper: ThemeWallpaper? = keptDraftStore.getAndUpdate { draft }?.wallpaper
        if (olderWallpaper != draft.wallpaper) wallpaperStore.deleteUnsavedWallpaper(wallpaper = olderWallpaper)
    }

    override fun takeDraft(themeId: Long): ThemeEditorDraft? {
        val draft: ThemeEditorDraft = keptDraftStore.value?.takeIf { kept: ThemeEditorDraft -> kept.themeId == themeId } ?: return null
        return draft.takeIf { keptDraftStore.compareAndSet(expect = draft, update = null) }
    }

    override fun releaseDraft(draft: ThemeEditorDraft) {
        keptDraftStore.compareAndSet(expect = draft, update = null)
    }

    override fun discardDraft(themeId: Long) {
        wallpaperStore.deleteUnsavedWallpaper(wallpaper = takeDraft(themeId = themeId)?.wallpaper)
    }

    override fun discardDeletedTheme(themeId: Long) {
        deletedThemeIds += themeId
        discardDraft(themeId = themeId)
    }
}
