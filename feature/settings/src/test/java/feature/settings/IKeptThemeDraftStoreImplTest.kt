package feature.settings

import core.data.testing.TEST_SDK
import core.data.testing.TEST_THEME_NAME
import core.ui.model.data.NO_THEME_ID
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(manifest = Config.NONE, sdk = [TEST_SDK])
class IKeptThemeDraftStoreImplTest {
    private val store: IKeptThemeDraftStore = IKeptThemeDraftStoreImpl()
    private val inputNewThemeDraft: ThemeEditorDraft = createThemeEditorDraft()
    private val inputEditDraft: ThemeEditorDraft = createThemeEditorDraft(
        mode = ThemeEditorMode.Edit(themeId = TEST_EDITOR_THEME_ID, name = TEST_THEME_NAME)
    )

    @Test
    fun `a newer draft replaces the older one`() {
        store.keepDraft(draft = inputNewThemeDraft)
        assertEquals(inputNewThemeDraft, store.keptDraft.value)

        store.keepDraft(draft = inputEditDraft)

        assertEquals(inputEditDraft, store.keptDraft.value)
    }

    @Test
    fun `takes only the draft for the requested theme`() {
        store.keepDraft(draft = inputNewThemeDraft)

        assertNull(store.takeDraft(themeId = TEST_EDITOR_THEME_ID))
        assertEquals(inputNewThemeDraft, store.takeDraft(themeId = NO_THEME_ID))

        assertNull(store.keptDraft.value)
    }

    @Test
    fun `discards only the draft for the requested theme`() {
        store.keepDraft(draft = inputNewThemeDraft)

        store.discardDraft(themeId = TEST_EDITOR_THEME_ID)
        assertEquals(inputNewThemeDraft, store.keptDraft.value)
        store.discardDraft(themeId = NO_THEME_ID)

        assertNull(store.keptDraft.value)
    }

    @Test
    fun `releases only an equal draft`() {
        store.keepDraft(draft = inputNewThemeDraft)

        store.releaseDraft(draft = inputEditDraft)
        assertEquals(inputNewThemeDraft, store.keptDraft.value)
        store.releaseDraft(draft = inputNewThemeDraft)

        assertNull(store.keptDraft.value)
    }

    @Test
    fun `refuses a draft of a deleted theme and leaves another kept draft alone`() {
        val inputOtherDraft: ThemeEditorDraft = createThemeEditorDraft()
        store.keepDraft(draft = inputOtherDraft)
        store.discardDeletedTheme(themeId = TEST_EDITOR_THEME_ID)

        store.keepDraft(draft = inputEditDraft)

        assertEquals(inputOtherDraft, store.keptDraft.value)
    }
}
