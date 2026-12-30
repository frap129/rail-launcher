package core.data.prefs

import core.data.apps.model.App
import core.data.folders.Folder
import core.data.launchables.model.Launchable
import core.data.launchables.model.RailLaunchable
import core.data.shortcuts.ShortcutLaunchable
import core.data.testing.TEST_SDK
import core.data.testing.createApp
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
class FloatingButtonSettingsTest {
    private val inputApp: App = createApp(name = "Maps", packageName = "com.example.maps")
    private val inputShortcut: ShortcutLaunchable = createShortcut(
        packageName = "com.example.messages",
        longLabel = "New message"
    )
    private val inputFolder: Folder = Folder(folderId = 1L)
    private val inputRailLaunchable: RailLaunchable = createRailLaunchable(name = "Settings")

    @Test
    fun `defaults to off with no Tap action`() {
        val actualSettings: FloatingButtonSettings = FloatingButtonSettings()

        assertFalse(actualSettings.enabled)
        assertNull(actualSettings.tapAction)
    }

    @Test
    fun `offers Apps, Folders and Shortcuts as Tap action targets`() {
        assertTrue(inputApp.isFloatingButtonTapActionTarget())
        assertTrue(inputFolder.isFloatingButtonTapActionTarget())
        assertTrue(inputShortcut.isFloatingButtonTapActionTarget())
        assertFalse(inputRailLaunchable.isFloatingButtonTapActionTarget())
    }

    @Test
    fun `clears only the removed Tap action and leaves the button on`() {
        val inputSettings: FloatingButtonSettings = FloatingButtonSettings(
            enabled = true,
            tapAction = TapAction.Launchable(key = "removed")
        )

        val actualCleared: FloatingButtonSettings = inputSettings.withoutTapTargets(keys = setOf("removed"))

        assertEquals(FloatingButtonSettings(enabled = true, tapAction = null), actualCleared)

        val inputKept: FloatingButtonSettings = FloatingButtonSettings(
            enabled = true,
            tapAction = TapAction.Launchable(key = "kept")
        )
        val actualKept: FloatingButtonSettings = inputKept.withoutTapTargets(keys = setOf("removed"))
        assertEquals(TapAction.Launchable(key = "kept"), actualKept.tapAction)
        assertTrue(actualKept.enabled)
    }
}
