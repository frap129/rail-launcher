package feature.settings

import core.data.testing.TEST_SDK
import core.data.testing.TEST_THEME_NAME
import core.data.testing.TEST_WALLPAPER_DRAFT_NAME
import core.data.testing.createThemeWallpaperStoreMock
import core.data.themes.ThemeWallpaper
import core.data.wallpapers.IThemeWallpaperStore
import core.ui.model.data.NO_THEME_ID
import io.mockk.verify
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(manifest = Config.NONE, sdk = [TEST_SDK])
class IKeptThemeDraftStoreImplTest {
    private val mockWallpaperStore: IThemeWallpaperStore = createThemeWallpaperStoreMock()
    private val store: IKeptThemeDraftStore = IKeptThemeDraftStoreImpl(wallpaperStore = mockWallpaperStore)
    private val inputNewThemeDraft: ThemeEditorDraft = createThemeEditorDraft(
        wallpaper = ThemeWallpaper.Draft(fileName = TEST_WALLPAPER_DRAFT_NAME)
    )
    private val inputEditDraft: ThemeEditorDraft = createThemeEditorDraft(
        mode = ThemeEditorMode.Edit(themeId = TEST_EDITOR_THEME_ID, name = TEST_THEME_NAME)
    )

    @Test
    fun `a newer draft replaces the older one and deletes its unsaved wallpaper`() {
        store.keepDraft(draft = inputNewThemeDraft)
        assertEquals(inputNewThemeDraft, store.keptDraft.value)
        assertWallpaperDeletions(expectedCount = 0)

        store.keepDraft(draft = inputEditDraft)

        assertEquals(inputEditDraft, store.keptDraft.value)
        assertWallpaperDeletions(expectedCount = 1)
    }

    @Test
    fun `replacing a draft with one using the same wallpaper keeps the wallpaper`() {
        store.keepDraft(draft = inputNewThemeDraft)

        store.keepDraft(draft = inputEditDraft.copy(wallpaper = inputNewThemeDraft.wallpaper))

        assertWallpaperDeletions(expectedCount = 0)
    }

    @Test
    fun `takes only the draft for the requested theme and keeps its wallpaper`() {
        store.keepDraft(draft = inputNewThemeDraft)

        assertNull(store.takeDraft(themeId = TEST_EDITOR_THEME_ID))
        assertEquals(inputNewThemeDraft, store.takeDraft(themeId = NO_THEME_ID))

        assertNull(store.keptDraft.value)
        assertWallpaperDeletions(expectedCount = 0)
    }

    @Test
    fun `discards only the draft for the requested theme and deletes its wallpaper`() {
        store.keepDraft(draft = inputNewThemeDraft)

        store.discardDraft(themeId = TEST_EDITOR_THEME_ID)
        assertEquals(inputNewThemeDraft, store.keptDraft.value)
        store.discardDraft(themeId = NO_THEME_ID)

        assertNull(store.keptDraft.value)
        assertWallpaperDeletions(expectedCount = 1)
    }

    @Test
    fun `releases only an equal draft and keeps its wallpaper`() {
        store.keepDraft(draft = inputNewThemeDraft)

        store.releaseDraft(draft = inputEditDraft)
        assertEquals(inputNewThemeDraft, store.keptDraft.value)
        store.releaseDraft(draft = inputNewThemeDraft)

        assertNull(store.keptDraft.value)
        assertWallpaperDeletions(expectedCount = 0)
    }

    @Test
    fun `refuses a draft of a deleted theme, deletes its wallpaper and leaves another kept draft alone`() {
        val inputOtherDraft: ThemeEditorDraft = createThemeEditorDraft()
        store.keepDraft(draft = inputOtherDraft)
        store.discardDeletedTheme(themeId = TEST_EDITOR_THEME_ID)

        store.keepDraft(draft = inputEditDraft.copy(wallpaper = ThemeWallpaper.Draft(fileName = TEST_WALLPAPER_DRAFT_NAME)))

        assertEquals(inputOtherDraft, store.keptDraft.value)
        assertWallpaperDeletions(expectedCount = 1)
    }

    private fun assertWallpaperDeletions(expectedCount: Int) =
        verify(exactly = expectedCount) { mockWallpaperStore.deleteDraft(fileName = TEST_WALLPAPER_DRAFT_NAME) }
}
