package core.data.configuration

import android.app.Application
import android.content.ComponentCallbacks
import android.content.Context
import android.content.pm.ActivityInfo
import android.content.res.Configuration
import app.cash.turbine.test
import core.data.testing.TEST_SDK
import core.data.testing.nightModeToggled
import core.data.testing.orientationToggled
import io.mockk.CapturingSlot
import io.mockk.every
import io.mockk.mockk
import io.mockk.slot
import io.mockk.verify
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(manifest = Config.NONE, sdk = [TEST_SDK])
class ConfigurationChangesTest {
    @Test
    fun `emits the new configuration when a masked change happens`() = runTest {
        // Arrange
        val inputContext: Application = RuntimeEnvironment.getApplication()
        val inputConfiguration: Configuration = inputContext.resources.configuration
        inputContext.configurationChanges(changeMask = ActivityInfo.CONFIG_UI_MODE).test {
            val inputToggledConfiguration: Configuration = nightModeToggled(configuration = inputConfiguration)
            // Act
            inputContext.onConfigurationChanged(inputToggledConfiguration)
            // Assert
            val actualConfiguration: Configuration = awaitItem()
            assertEquals(inputToggledConfiguration.uiMode, actualConfiguration.uiMode)
            cancelAndIgnoreRemainingEvents()
        }
    }

    @Test
    fun `emits nothing when only an unmasked change happens`() = runTest {
        // Arrange
        val inputContext: Application = RuntimeEnvironment.getApplication()
        val inputConfiguration: Configuration = inputContext.resources.configuration
        inputContext.configurationChanges(changeMask = ActivityInfo.CONFIG_UI_MODE).test {
            // Act
            inputContext.onConfigurationChanged(orientationToggled(configuration = inputConfiguration))
            // Assert
            expectNoEvents()
            cancelAndIgnoreRemainingEvents()
        }
    }

    @Test
    fun `unregisters its callback when the collection stops`() = runTest {
        // Arrange
        val mockContext: Context = mockk(relaxed = true)
        every { mockContext.applicationContext } returns mockContext
        every { mockContext.resources.configuration } returns Configuration()

        // Act
        mockContext.configurationChanges(changeMask = ActivityInfo.CONFIG_UI_MODE).test {
            cancelAndIgnoreRemainingEvents()
        }

        // Assert
        val actualCallbacks: CapturingSlot<ComponentCallbacks> = slot()
        verify(exactly = 1) { mockContext.registerComponentCallbacks(capture(actualCallbacks)) }
        verify(exactly = 1) { mockContext.unregisterComponentCallbacks(actualCallbacks.captured) }
    }
}
