package core.util

import android.content.Context
import android.content.Intent
import android.provider.Settings
import core.data.testing.TEST_SDK
import io.mockk.every
import io.mockk.mockk
import org.junit.Assert.assertEquals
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
}
