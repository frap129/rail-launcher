package core.data.prefs

import core.data.folders.Folder
import core.data.launchables.LaunchableReadiness
import core.data.launchables.LaunchableState
import core.data.launchables.model.Launchable
import core.data.launchables.model.RailLaunchable
import core.data.testing.TEST_SDK
import core.data.testing.createLaunchableState
import core.data.testing.createLoadedLaunchableState
import core.data.testing.createRailLaunchable
import core.data.testing.createShortcut
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(manifest = Config.NONE, sdk = [TEST_SDK])
class TapActionTest {
    private val inputLaunchable: RailLaunchable = createRailLaunchable(name = "Maps", deeplink = "rail://maps")
    private val inputFolder: Folder = Folder(folderId = 1L)
    private val inputState: LaunchableState = createLoadedLaunchableState(
        launchables = listOf(inputLaunchable),
        folders = listOf(inputFolder)
    )

    @Test
    fun `resolves a stored Launchable key to its Launchable`() {
        val inputAction: TapAction = TapAction.Launchable(key = inputLaunchable.key)

        val actualLaunchable: Launchable? = inputAction.resolveLaunchable(state = inputState)

        assertEquals(inputLaunchable, actualLaunchable)
    }

    @Test
    fun `resolves no Launchable for other actions or a missing key`() {
        val inputNullAction: TapAction? = null

        assertNull(TapAction.Nothing.resolveLaunchable(state = inputState))
        assertNull(TapAction.OpenAgenda.resolveLaunchable(state = inputState))
        assertNull(TapAction.OpenSearch.resolveLaunchable(state = inputState))
        assertNull(TapAction.OpenAppList.resolveLaunchable(state = inputState))
        assertNull(inputNullAction.resolveLaunchable(state = inputState))
        assertNull(TapAction.Launchable(key = "rail://uninstalled").resolveLaunchable(state = inputState))
    }

    @Test
    fun `checks a Launchable Tap action against its owner predicate once loaded`() {
        val inputFolderAction: TapAction = TapAction.Launchable(key = inputFolder.key)
        val inputLaunchableAction: TapAction = TapAction.Launchable(key = inputLaunchable.key)
        val inputMissingAction: TapAction = TapAction.Launchable(key = "rail://uninstalled")

        assertFalse(inputFolderAction.isDisplayable(state = inputState, offers = { false }))
        assertTrue(inputFolderAction.isDisplayable(state = inputState, offers = { true }))
        assertTrue(inputLaunchableAction.isDisplayable(state = inputState, offers = { launchable -> launchable == inputLaunchable }))
        assertFalse(inputMissingAction.isDisplayable(state = inputState, offers = { true }))
    }

    @Test
    fun `keeps a Launchable Tap action displayable while Launchables are loading`() {
        val inputLoadingState: LaunchableState = createLaunchableState(groups = emptyList(), readiness = LaunchableReadiness.Loading)
        val inputAction: TapAction = TapAction.Launchable(key = "rail://uninstalled")

        assertTrue(inputAction.isDisplayable(state = inputLoadingState, offers = { false }))
    }

    @Test
    fun `names a Shortcut only when the Tap action is a Shortcut key`() {
        val inputShortcut = createShortcut(packageName = "com.example.messages", longLabel = "New message")

        assertEquals(inputShortcut.key, TapAction.Launchable(key = inputShortcut.key).shortcutKey?.format())
        assertNull(TapAction.Launchable(key = "uninstalled").shortcutKey)
        assertNull(TapAction.OpenSearch.shortcutKey)
        val inputNullAction: TapAction? = null
        assertNull(inputNullAction.shortcutKey)
    }

    @Test
    fun `always displays fixed choices`() {
        val inputEmptyState: LaunchableState = createLoadedLaunchableState(launchables = emptyList())

        assertTrue(TapAction.SystemDefault.isDisplayable(state = inputEmptyState, offers = { false }))
        assertTrue(TapAction.Nothing.isDisplayable(state = inputEmptyState, offers = { false }))
        assertTrue(TapAction.OpenAgenda.isDisplayable(state = inputEmptyState, offers = { false }))
        assertTrue(TapAction.OpenSearch.isDisplayable(state = inputEmptyState, offers = { false }))
        assertTrue(TapAction.OpenAppList.isDisplayable(state = inputEmptyState, offers = { false }))
    }
}
