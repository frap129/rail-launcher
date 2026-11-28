package core.ui.homerole

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import androidx.activity.compose.LocalActivityResultRegistryOwner
import androidx.activity.result.ActivityResultRegistry
import androidx.activity.result.ActivityResultRegistryOwner
import androidx.activity.result.contract.ActivityResultContract
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.test.junit4.ComposeContentTestRule
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.core.app.ActivityOptionsCompat
import core.data.homerole.IHomeRoleSource
import core.data.testing.TEST_SDK
import core.data.testing.TimberLogRecorder
import io.mockk.every
import io.mockk.mockk
import io.mockk.verify
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(manifest = Config.NONE, sdk = [TEST_SDK])
class HomeRoleRequestTest {
    @get:Rule
    val composeRule: ComposeContentTestRule = createComposeRule()

    private val mockContext: Context = mockk(relaxed = true)
    private val mockHomeRoleSource: IHomeRoleSource = mockk()
    private val mockActivityResultRegistry: RecordingActivityResultRegistry = RecordingActivityResultRegistry()
    private val mockActivityResultRegistryOwner: ActivityResultRegistryOwner = mockk {
        every { activityResultRegistry } returns mockActivityResultRegistry
    }
    private lateinit var actualRequestHomeRole: () -> Unit

    @Test
    fun `given a Home role request Intent, when the shared action runs, then the registry receives it`() {
        val inputIntent: Intent = stubHomeRoleRequestIntent()
        setHomeRoleRequest()

        composeRule.runOnIdle { actualRequestHomeRole() }

        assertRequestDispatched(inputIntent)
        verify(exactly = 1) { mockHomeRoleSource.createHomeRoleRequestIntent() }
    }

    @Test
    fun `given no Home role request Intent, when the shared action runs, then it logs and starts nothing`() {
        every { mockHomeRoleSource.createHomeRoleRequestIntent() } returns null
        setHomeRoleRequest()

        val actualLogRecorder: TimberLogRecorder = recordRequestLog()

        actualLogRecorder.assertLogged("The system offers no Home role request Intent")
        assertTrue(mockActivityResultRegistry.actualDispatchedIntents.isEmpty())
        verifyContextStartIsNeverUsed()
    }

    @Test
    fun `given the registry rejects the Home role request, when the shared action runs, then it logs without crashing`() {
        val inputIntent: Intent = stubHomeRoleRequestIntent()
        val inputException: ActivityNotFoundException = ActivityNotFoundException("No Home role dialog")
        mockActivityResultRegistry.inputLaunchFailure = inputException
        setHomeRoleRequest()

        val actualLogRecorder: TimberLogRecorder = recordRequestLog()

        actualLogRecorder.assertLogged("Could not open the target: ActivityNotFoundException")
        assertRequestDispatched(inputIntent)
    }

    private fun assertRequestDispatched(inputIntent: Intent) {
        assertSame(inputIntent, mockActivityResultRegistry.actualDispatchedIntents.single())
        verifyContextStartIsNeverUsed()
    }

    private fun recordRequestLog(): TimberLogRecorder {
        val actualLogRecorder: TimberLogRecorder = TimberLogRecorder()
        actualLogRecorder.record {
            composeRule.runOnIdle { actualRequestHomeRole() }
        }
        return actualLogRecorder
    }

    private fun verifyContextStartIsNeverUsed() {
        verify(exactly = 0) { mockContext.startActivity(any()) }
    }

    private fun stubHomeRoleRequestIntent(): Intent {
        val inputIntent: Intent = Intent(Intent.ACTION_VIEW)
        every { mockHomeRoleSource.createHomeRoleRequestIntent() } returns inputIntent
        return inputIntent
    }

    private fun setHomeRoleRequest() {
        composeRule.setContent {
            CompositionLocalProvider(
                LocalActivityResultRegistryOwner provides mockActivityResultRegistryOwner,
                LocalContext provides mockContext
            ) {
                actualRequestHomeRole = rememberHomeRoleRequest(mockHomeRoleSource)
            }
        }
    }
}

private class RecordingActivityResultRegistry : ActivityResultRegistry() {
    val actualDispatchedIntents: MutableList<Intent> = mutableListOf()
    var inputLaunchFailure: ActivityNotFoundException? = null

    override fun <I, O> onLaunch(requestCode: Int, contract: ActivityResultContract<I, O>, input: I, options: ActivityOptionsCompat?) {
        actualDispatchedIntents += input as Intent
        inputLaunchFailure?.let { exception -> throw exception }
    }
}
