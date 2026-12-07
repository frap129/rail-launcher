package core.data.shortcuts

import android.os.UserHandle
import core.data.testing.TEST_SDK
import core.data.testing.createUserHandle
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

private const val PACKAGE_NAME: String = "com.example.app"
private const val SHORTCUT_ID: String = "compose/message"

@RunWith(RobolectricTestRunner::class)
@Config(manifest = Config.NONE, sdk = [TEST_SDK])
class ShortcutPlaceholderTest {
    private val inputProfile: UserHandle = createUserHandle(userId = 0)
    private val inputKey: ShortcutKey = ShortcutKey(packageName = PACKAGE_NAME, id = SHORTCUT_ID, profile = inputProfile)
    private val inputProfiles: ShortcutProfiles = ShortcutProfiles(users = setOf(inputProfile), quietProfiles = emptySet())

    @Test
    fun `is a placeholder while marked and its Profile is seen`() {
        val actualIsPlaceholder: Boolean = isShortcutPlaceholder(
            key = inputKey,
            markedKeys = setOf(inputKey.format()),
            profiles = inputProfiles
        )

        assertTrue(actualIsPlaceholder)
    }

    @Test
    fun `is not a placeholder while marked but its Profile is gone`() {
        val actualIsPlaceholder: Boolean = isShortcutPlaceholder(
            key = inputKey,
            markedKeys = setOf(inputKey.format()),
            profiles = ShortcutProfiles(users = emptySet(), quietProfiles = emptySet())
        )

        assertFalse(actualIsPlaceholder)
    }

    @Test
    fun `is a placeholder while unmarked but its Profile is Paused`() {
        val actualIsPlaceholder: Boolean = isShortcutPlaceholder(
            key = inputKey,
            markedKeys = emptySet(),
            profiles = ShortcutProfiles(users = setOf(inputProfile), quietProfiles = setOf(inputProfile))
        )

        assertTrue(actualIsPlaceholder)
    }

    @Test
    fun `is not a placeholder while unmarked and its Profile is not Paused`() {
        val actualIsPlaceholder: Boolean = isShortcutPlaceholder(
            key = inputKey,
            markedKeys = emptySet(),
            profiles = inputProfiles
        )

        assertFalse(actualIsPlaceholder)
    }

    @Test
    fun `is not a placeholder while marked and Paused but its Profile is gone`() {
        val actualIsPlaceholder: Boolean = isShortcutPlaceholder(
            key = inputKey,
            markedKeys = setOf(inputKey.format()),
            profiles = ShortcutProfiles(users = emptySet(), quietProfiles = setOf(inputProfile))
        )

        assertFalse(actualIsPlaceholder)
    }
}
