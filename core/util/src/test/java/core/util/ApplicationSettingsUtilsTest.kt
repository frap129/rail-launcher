package core.util

import android.content.ActivityNotFoundException
import android.content.ComponentName
import android.content.Context
import android.content.pm.LauncherApps
import android.os.Process
import android.os.UserHandle
import core.data.testing.RAIL_PACKAGE_NAME
import core.data.testing.TEST_SDK
import core.data.testing.TimberLogRecorder
import io.mockk.every
import io.mockk.mockk
import io.mockk.verify
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(manifest = Config.NONE, sdk = [TEST_SDK])
class ApplicationSettingsUtilsTest {
    private val inputProfile: UserHandle = Process.myUserHandle()
    private val expectedComponentName: ComponentName = ComponentName(RAIL_PACKAGE_NAME, "")
    private val mockContext: Context = mockk(relaxed = true)
    private val mockLauncherApps: LauncherApps = mockk(relaxed = true)

    @Before
    fun serveLauncherApps() {
        every { mockContext.packageName } returns RAIL_PACKAGE_NAME
        every { mockContext.getSystemService(LauncherApps::class.java) } returns mockLauncherApps
    }

    @Test
    fun `opens Rail App info through LauncherApps for the current user`() {
        mockContext.openApplicationDetailsSettings()
        verify(exactly = 1) {
            mockLauncherApps.startAppDetailsActivity(expectedComponentName, inputProfile, null, null)
        }
        verify(exactly = 0) { mockContext.startActivity(any()) }
    }

    @Test
    fun `logs an unavailable App info activity without crashing`() {
        assertFailureIsLogged(ActivityNotFoundException("App info activity is unavailable"))
    }

    @Test
    fun `logs a refused App info launch without crashing`() {
        assertFailureIsLogged(SecurityException("App info launch is not permitted"))
    }

    private fun assertFailureIsLogged(inputFailure: Exception) {
        every {
            mockLauncherApps.startAppDetailsActivity(expectedComponentName, inputProfile, null, null)
        } throws inputFailure
        val mockLogRecorder: TimberLogRecorder = TimberLogRecorder()
        mockLogRecorder.record { mockContext.openApplicationDetailsSettings() }
        mockLogRecorder.assertLogged("Could not open app info")
    }
}
