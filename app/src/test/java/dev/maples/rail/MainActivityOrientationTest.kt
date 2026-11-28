package dev.maples.rail

import android.content.pm.ActivityInfo
import android.content.res.Configuration
import android.os.Looper
import androidx.activity.compose.setContent
import androidx.compose.runtime.SideEffect
import androidx.compose.ui.platform.LocalConfiguration
import core.data.prefs.IPreferencesRepository
import core.data.prefs.Settings
import core.data.testing.TEST_SDK
import core.data.testing.TEST_SDK_36
import core.data.testing.createPreferencesRepositoryMock
import core.lifecycle.MainApplication
import kotlinx.coroutines.flow.MutableSharedFlow
import org.junit.Assert.assertEquals
import org.junit.Assert.assertSame
import org.junit.Test
import org.junit.runner.RunWith
import org.koin.core.context.loadKoinModules
import org.koin.core.module.Module
import org.koin.dsl.module
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.android.controller.ActivityController
import org.robolectric.annotation.Config

private const val PHONE_WIDTH_QUALIFIER: String = "sw411dp"
private const val SETTINGS_FLOW_BUFFER_CAPACITY: Int = 1

@RunWith(RobolectricTestRunner::class)
@Config(application = MainApplication::class, sdk = [TEST_SDK])
class MainActivityOrientationTest {
    @Test
    fun `keeps the same Activity instance when the requested orientation changes`() {
        val controller: ActivityController<MainActivity> = Robolectric.buildActivity(MainActivity::class.java).setup()
        val expectedActivity: MainActivity = controller.get()
        var actualComposeOrientation: Int? = null
        expectedActivity.setContent {
            val configuration: Configuration = LocalConfiguration.current
            SideEffect { actualComposeOrientation = configuration.orientation }
        }
        shadowOf(Looper.getMainLooper()).idle()
        expectedActivity.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_LANDSCAPE
        val inputConfiguration: Configuration = Configuration(expectedActivity.resources.configuration).apply {
            orientation = Configuration.ORIENTATION_LANDSCAPE
            screenWidthDp = 800
            screenHeightDp = 400
            smallestScreenWidthDp = 400
            screenLayout = Configuration.SCREENLAYOUT_LONG_NO
        }
        try {
            controller.configurationChange(inputConfiguration)
            shadowOf(Looper.getMainLooper()).idle()

            val actualActivity: MainActivity = controller.get()
            assertSame(expectedActivity, actualActivity)
            assertEquals(Configuration.ORIENTATION_LANDSCAPE, actualActivity.resources.configuration.orientation)
            assertEquals(Configuration.ORIENTATION_LANDSCAPE, actualComposeOrientation)
        } finally {
            controller.destroy()
        }
    }

    @Test
    @Config(sdk = [TEST_SDK_36], qualifiers = PHONE_WIDTH_QUALIFIER)
    fun `restores stored Rotate Home before settings reload after recreation`() {
        RuntimeEnvironment.getApplication()
        val inputSettingsFlow: MutableSharedFlow<Settings> = MutableSharedFlow(extraBufferCapacity = SETTINGS_FLOW_BUFFER_CAPACITY)
        val mockPreferencesRepository: IPreferencesRepository = createPreferencesRepositoryMock(settingsFlow = inputSettingsFlow)
        val mockModule: Module = module {
            single<IPreferencesRepository> { mockPreferencesRepository }
        }
        loadKoinModules(mockModule)
        val controller: ActivityController<MainActivity> = Robolectric.buildActivity(MainActivity::class.java).setup()
        inputSettingsFlow.tryEmit(Settings(rotateHome = true))
        shadowOf(Looper.getMainLooper()).idle()
        val inputActivity: MainActivity = controller.get()
        assertEquals(ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED, inputActivity.requestedOrientation)
        try {
            controller.recreate()

            val actualActivity: MainActivity = controller.get()
            assertEquals(ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED, actualActivity.requestedOrientation)
        } finally {
            shadowOf(Looper.getMainLooper()).idle()
            controller.destroy()
        }
    }
}
