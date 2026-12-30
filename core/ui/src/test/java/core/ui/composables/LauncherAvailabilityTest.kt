package core.ui.composables

import core.data.profiles.ProfileKind
import core.data.shortcuts.ShortcutLaunchable
import core.data.testing.TEST_SDK
import core.data.testing.WORK_USER_ID
import core.data.testing.createProfileInfo
import core.data.testing.createShortcut
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [TEST_SDK])
class LauncherAvailabilityTest {
    @Test
    fun `marks a placeholder Shortcut unavailable so it reuses the Paused presentation`() {
        val inputShortcut: ShortcutLaunchable = createShortcut(packageName = "com.example.app")

        assertFalse(inputShortcut.isUnavailable())
        assertTrue(inputShortcut.copy(isPlaceholder = true).isUnavailable())
        assertTrue(inputShortcut.copy(isEnabled = false).isUnavailable())
        assertTrue(
            inputShortcut.copy(
                profileInfo = createProfileInfo(userId = WORK_USER_ID, kind = ProfileKind.Work, isQuiet = true)
            ).isUnavailable()
        )
    }

    @Test
    fun `draws unavailable Launchables at the unavailable alpha`() {
        val inputShortcut: ShortcutLaunchable = createShortcut(packageName = "com.example.app")

        assertEquals(1f, inputShortcut.unavailableAlpha())
        assertEquals(0.5f, inputShortcut.copy(isPlaceholder = true).unavailableAlpha())
        assertEquals(0.5f, inputShortcut.copy(isEnabled = false).unavailableAlpha())
        assertEquals(
            0.5f,
            inputShortcut.copy(
                profileInfo = createProfileInfo(userId = WORK_USER_ID, kind = ProfileKind.Work, isQuiet = true)
            ).unavailableAlpha()
        )
    }
}
