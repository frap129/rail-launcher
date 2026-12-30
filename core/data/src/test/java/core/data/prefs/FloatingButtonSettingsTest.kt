package core.data.prefs

import core.data.apps.model.App
import core.data.folders.Folder
import core.data.launchables.model.RailLaunchable
import core.data.room.Converters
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
    fun `defaults to off with no Tap or Swipe-up action, no chosen corner and no vertical offset`() {
        val actualSettings: FloatingButtonSettings = FloatingButtonSettings()

        assertFalse(actualSettings.enabled)
        assertNull(actualSettings.tapAction)
        assertNull(actualSettings.swipeUpAction)
        assertNull(actualSettings.corner)
        assertEquals(0, actualSettings.verticalOffsetDp)
    }

    @Test
    fun `stores and reads each Floating button corner and ignores an unknown name`() {
        val inputConverters: Converters = Converters()

        for (inputCorner in FloatingButtonCorner.entries) {
            val storedCorner: String? = inputConverters.fromFloatingButtonCornerToString(inputCorner)
            assertEquals(inputCorner, inputConverters.fromStringToFloatingButtonCorner(storedCorner))
        }
        assertNull(inputConverters.fromFloatingButtonCornerToString(null))
        assertNull(inputConverters.fromStringToFloatingButtonCorner(null))
        assertNull(inputConverters.fromStringToFloatingButtonCorner("TOP_LEFT"))
    }

    @Test
    fun `offers Apps, Folders and Shortcuts as action targets`() {
        assertTrue(inputApp.isFloatingButtonActionTarget())
        assertTrue(inputFolder.isFloatingButtonActionTarget())
        assertTrue(inputShortcut.isFloatingButtonActionTarget())
        assertFalse(inputRailLaunchable.isFloatingButtonActionTarget())
    }

    @Test
    fun `stores and reads each action by its slot`() {
        val inputTapAction: TapAction = TapAction.OpenSearch
        val inputSwipeUpAction: TapAction = TapAction.Launchable(key = inputApp.key)

        val actualWithTap: FloatingButtonSettings = FloatingButtonSettings().withAction(
            slot = FloatingButtonActionSlot.Tap,
            action = inputTapAction
        )
        val actualWithBoth: FloatingButtonSettings = actualWithTap.withAction(
            slot = FloatingButtonActionSlot.SwipeUp,
            action = inputSwipeUpAction
        )

        assertEquals(inputTapAction, actualWithBoth.actionFor(slot = FloatingButtonActionSlot.Tap))
        assertEquals(inputSwipeUpAction, actualWithBoth.actionFor(slot = FloatingButtonActionSlot.SwipeUp))
        assertEquals(inputTapAction, actualWithTap.actionFor(slot = FloatingButtonActionSlot.Tap))
        assertNull(actualWithTap.actionFor(slot = FloatingButtonActionSlot.SwipeUp))
        assertNull(actualWithBoth.withAction(slot = FloatingButtonActionSlot.SwipeUp, action = null).swipeUpAction)
    }

    @Test
    fun `clears only the removed action and leaves the other action and the button on`() {
        val inputSettings: FloatingButtonSettings = FloatingButtonSettings(
            enabled = true,
            tapAction = TapAction.Launchable(key = "removed"),
            swipeUpAction = TapAction.Launchable(key = "kept")
        )

        val actualClearedTap: FloatingButtonSettings = inputSettings.withoutActionTargets(keys = setOf("removed"))

        assertEquals(
            FloatingButtonSettings(
                enabled = true,
                tapAction = null,
                swipeUpAction = TapAction.Launchable(key = "kept")
            ),
            actualClearedTap
        )

        val inputSwipedSettings: FloatingButtonSettings = inputSettings.copy(
            tapAction = TapAction.Launchable(key = "kept"),
            swipeUpAction = TapAction.Launchable(key = "removed")
        )
        val actualClearedSwipeUp: FloatingButtonSettings = inputSwipedSettings.withoutActionTargets(keys = setOf("removed"))

        assertEquals(TapAction.Launchable(key = "kept"), actualClearedSwipeUp.tapAction)
        assertNull(actualClearedSwipeUp.swipeUpAction)
        assertTrue(actualClearedSwipeUp.enabled)
    }

    @Test
    fun `clears both actions when both name the removed key`() {
        val inputSettings: FloatingButtonSettings = FloatingButtonSettings(
            enabled = true,
            tapAction = TapAction.Launchable(key = "removed"),
            swipeUpAction = TapAction.Launchable(key = "removed")
        )

        val actualCleared: FloatingButtonSettings = inputSettings.withoutActionTargets(keys = setOf("removed"))

        assertEquals(FloatingButtonSettings(enabled = true), actualCleared)
    }
}
