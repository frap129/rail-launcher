package feature.settings

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/** Holds the Kept Theme draft in memory. */
class IKeptThemeDraftStoreImpl : IKeptThemeDraftStore {
    private val keptDraftStore: MutableStateFlow<ThemeEditorDraft?> = MutableStateFlow(null)

    /** Theme ids are never reused, because their table numbers them with AUTOINCREMENT. */
    private val deletedThemeIds: MutableSet<Long> = mutableSetOf()

    override val keptDraft: StateFlow<ThemeEditorDraft?> = keptDraftStore.asStateFlow()

    override fun keepDraft(draft: ThemeEditorDraft) {
        if (draft.themeId in deletedThemeIds) return
        keptDraftStore.value = draft
    }

    override fun takeDraft(themeId: Long): ThemeEditorDraft? {
        val draft: ThemeEditorDraft = keptDraftStore.value?.takeIf { kept: ThemeEditorDraft -> kept.themeId == themeId } ?: return null
        return draft.takeIf { keptDraftStore.compareAndSet(expect = draft, update = null) }
    }

    override fun releaseDraft(draft: ThemeEditorDraft) {
        keptDraftStore.compareAndSet(expect = draft, update = null)
    }

    override fun discardDraft(themeId: Long) {
        takeDraft(themeId = themeId)
    }

    override fun discardDeletedTheme(themeId: Long) {
        deletedThemeIds += themeId
        discardDraft(themeId = themeId)
    }
}
