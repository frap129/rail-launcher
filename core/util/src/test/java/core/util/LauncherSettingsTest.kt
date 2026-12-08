package core.util

import android.content.Context
import android.content.Intent
import android.provider.Settings
import core.data.testing.TEST_LOCK_SCREEN_SERVICE_COMPONENT
import core.data.testing.TEST_SDK
import core.data.testing.failActivityStarts
import io.mockk.every
import io.mockk.mockk
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(manifest = Config.NONE, sdk = [TEST_SDK])
class LauncherSettingsTest {
    private val mockContext: Context = mockk(relaxed = true)

    @Test
    fun `opens the system Default Home settings`() {
        val actualIntents: MutableList<Intent> = mutableListOf()
        every { mockContext.startActivity(any()) } answers { actualIntents += firstArg<Intent>() }
        mockContext.openDefaultHomeSettings()
        assertEquals(Settings.ACTION_HOME_SETTINGS, actualIntents.single().action)
    }

    @Test
    fun `pins the accessibility details action`() {
        // Arrange
        val actualAction: String = ACTION_ACCESSIBILITY_DETAILS_SETTINGS

        // Act
        val expectedAction: String = "android.settings.ACCESSIBILITY_DETAILS_SETTINGS"

        // Assert
        assertEquals(expectedAction, actualAction)
    }

    @Test
    fun `opens the accessibility details for the service`() {
        // Arrange
        val actualIntents: MutableList<Intent> = mutableListOf()
        every { mockContext.startActivity(any()) } answers { actualIntents += firstArg<Intent>() }

        // Act
        mockContext.openAccessibilitySettings(serviceComponent = TEST_LOCK_SCREEN_SERVICE_COMPONENT)

        // Assert
        assertEquals(ACTION_ACCESSIBILITY_DETAILS_SETTINGS, actualIntents.single().action)
        assertEquals(
            TEST_LOCK_SCREEN_SERVICE_COMPONENT.flattenToString(),
            actualIntents.single().getStringExtra(Intent.EXTRA_COMPONENT_NAME)
        )
    }

    @Test
    fun `falls back to the accessibility list when the details cannot open`() {
        // Arrange
        val expectedActions: List<String> = listOf(
            ACTION_ACCESSIBILITY_DETAILS_SETTINGS,
            Settings.ACTION_ACCESSIBILITY_SETTINGS
        )
        val actualStartedActions: MutableList<String> = mutableListOf()
        mockContext.failActivityStarts(
            shouldFail = { inputIntent: Intent -> inputIntent.action == ACTION_ACCESSIBILITY_DETAILS_SETTINGS },
            onStart = { inputIntent: Intent -> actualStartedActions.add(inputIntent.action.orEmpty()) }
        )

        // Act
        mockContext.openAccessibilitySettings(serviceComponent = TEST_LOCK_SCREEN_SERVICE_COMPONENT)

        // Assert
        assertEquals(expectedActions, actualStartedActions)
    }

    @Test
    fun `reports that the fallback opened when the activity cannot open`() {
        // Arrange
        val inputIntent: Intent = Intent("input.action.SCREEN")
        val fallbackIntent: Intent = Intent("input.action.FALLBACK")
        mockContext.failActivityStarts(shouldFail = { inputStartedIntent: Intent -> inputStartedIntent.action == inputIntent.action })

        // Act
        val actualOpened: Boolean = mockContext.tryStartActivity(intent = inputIntent, fallbackIntent = fallbackIntent)

        // Assert
        assertTrue(actualOpened)
    }

    @Test
    fun `reports that no activity opened when there is no fallback`() {
        // Arrange
        val inputIntent: Intent = Intent("input.action.SCREEN")
        mockContext.failActivityStarts()

        // Act
        val actualOpened: Boolean = mockContext.tryStartActivity(intent = inputIntent)

        // Assert
        assertFalse(actualOpened)
    }
}
