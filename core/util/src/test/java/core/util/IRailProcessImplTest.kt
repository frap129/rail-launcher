package core.util

import android.content.Context
import android.content.Intent
import android.os.Process
import com.jakewharton.processphoenix.ProcessPhoenix
import core.data.testing.RAIL_PACKAGE_NAME
import core.data.testing.TEST_SDK
import io.mockk.Runs
import io.mockk.every
import io.mockk.just
import io.mockk.mockk
import io.mockk.mockkStatic
import io.mockk.unmockkStatic
import io.mockk.verify
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(manifest = Config.NONE, sdk = [TEST_SDK])
class IRailProcessImplTest {
    private val mockContext: Context = mockk(relaxed = true)

    @Before
    fun setUp() {
        every { mockContext.packageName } returns RAIL_PACKAGE_NAME
    }

    @Test
    fun `restarts Rail through HOME in the phoenix rebirth path`() {
        val actualIntents: MutableList<Intent> = mutableListOf()
        mockkStatic(ProcessPhoenix::class)
        mockkStatic(Process::class)
        try {
            every { ProcessPhoenix.triggerRebirth(mockContext, any<Intent>()) } answers
                { actualIntents += secondArg<Array<Intent>>().single() }
            every { Process.killProcess(any()) } just Runs
            val inputRailProcess: IRailProcess = IRailProcessImpl(mockContext)
            inputRailProcess.restartToHome()
            verify(exactly = 1) { ProcessPhoenix.triggerRebirth(mockContext, any<Intent>()) }
            verify(exactly = 0) { Process.killProcess(any()) }
        } finally {
            unmockkStatic(Process::class)
            unmockkStatic(ProcessPhoenix::class)
        }
        val actualIntent: Intent = actualIntents.single()
        assertEquals(Intent.ACTION_MAIN, actualIntent.action)
        assertTrue(actualIntent.hasCategory(Intent.CATEGORY_HOME))
        assertEquals(RAIL_PACKAGE_NAME, actualIntent.`package`)
        assertEquals(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK, actualIntent.flags)
    }

    @Test
    fun `reports whether Rail is in the restart helper process`() {
        mockkStatic(ProcessPhoenix::class)
        try {
            every { ProcessPhoenix.isPhoenixProcess(mockContext) } returnsMany listOf(true, false)
            val inputRailProcess: IRailProcess = IRailProcessImpl(mockContext)
            val actualRestartHelperProcess: Boolean = inputRailProcess.isRestartHelperProcess()
            val actualMainProcess: Boolean = inputRailProcess.isRestartHelperProcess()
            assertTrue(actualRestartHelperProcess)
            assertFalse(actualMainProcess)
        } finally {
            unmockkStatic(ProcessPhoenix::class)
        }
    }
}
