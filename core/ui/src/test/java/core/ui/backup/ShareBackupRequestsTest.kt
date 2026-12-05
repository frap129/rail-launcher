package core.ui.backup

import android.net.Uri
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.platform.LocalLifecycleOwner
import androidx.compose.ui.test.junit4.ComposeContentTestRule
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleOwner
import core.data.backup.BackupShareRequest
import core.data.testing.TEST_SDK
import core.data.testing.TimberLogRecorder
import core.ui.composables.LifecycleFixture
import core.ui.composables.createLifecycleFixture
import kotlinx.coroutines.flow.MutableSharedFlow
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

private const val INPUT_CONTENT_URI: String = "content://media/external/downloads/1"
private val INPUT_REQUEST: BackupShareRequest = BackupShareRequest(contentUri = Uri.parse(INPUT_CONTENT_URI))

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [TEST_SDK])
class ShareBackupRequestsTest {
    @get:Rule
    val composeRule: ComposeContentTestRule = createComposeRule()

    @Test
    fun `does not deliver a request made while not resumed`() {
        val inputRequests: MutableSharedFlow<BackupShareRequest> = MutableSharedFlow(extraBufferCapacity = 1)
        val inputLifecycle: LifecycleFixture = createLifecycleFixture(state = Lifecycle.State.CREATED)
        val actualRequests: MutableList<BackupShareRequest> = mutableListOf()
        setContent(
            requests = inputRequests,
            lifecycleOwner = inputLifecycle.owner,
            onShare = { request ->
                actualRequests += request
                true
            }
        )

        composeRule.runOnIdle { inputRequests.tryEmit(INPUT_REQUEST) }
        composeRule.waitForIdle()
        composeRule.runOnIdle { inputLifecycle.registry.currentState = Lifecycle.State.RESUMED }
        composeRule.waitForIdle()

        assertTrue(actualRequests.isEmpty())
    }

    @Test
    fun `shares a request made while resumed`() {
        val inputRequests: MutableSharedFlow<BackupShareRequest> = MutableSharedFlow(extraBufferCapacity = 1)
        val inputLifecycle: LifecycleFixture = createLifecycleFixture(state = Lifecycle.State.RESUMED)
        val actualRequests: MutableList<BackupShareRequest> = mutableListOf()
        setContent(
            requests = inputRequests,
            lifecycleOwner = inputLifecycle.owner,
            onShare = { request ->
                actualRequests += request
                true
            }
        )

        composeRule.runOnIdle { inputRequests.tryEmit(INPUT_REQUEST) }
        composeRule.waitForIdle()

        assertEquals(listOf(INPUT_REQUEST), actualRequests)
    }

    @Test
    fun `reports a share sheet that cannot open`() {
        val inputRequests: MutableSharedFlow<BackupShareRequest> = MutableSharedFlow(extraBufferCapacity = 1)
        val inputLifecycle: LifecycleFixture = createLifecycleFixture(state = Lifecycle.State.RESUMED)
        var actualFailures: Int = 0
        setContent(
            requests = inputRequests,
            lifecycleOwner = inputLifecycle.owner,
            onShare = { false },
            onShareFailed = { actualFailures++ }
        )

        composeRule.runOnIdle { inputRequests.tryEmit(INPUT_REQUEST) }
        composeRule.waitForIdle()

        assertEquals(1, actualFailures)
    }

    @Test
    fun `keeps listening after a share fails`() {
        val inputRequests: MutableSharedFlow<BackupShareRequest> = MutableSharedFlow(extraBufferCapacity = 1)
        val inputLifecycle: LifecycleFixture = createLifecycleFixture(state = Lifecycle.State.RESUMED)
        val actualLogRecorder: TimberLogRecorder = TimberLogRecorder()
        var actualAttempts: Int = 0
        var actualFailures: Int = 0
        setContent(
            requests = inputRequests,
            lifecycleOwner = inputLifecycle.owner,
            onShare = {
                actualAttempts++
                if (actualAttempts == 1) throw IllegalStateException("No share target")
                true
            },
            onShareFailed = { actualFailures++ }
        )

        actualLogRecorder.record {
            composeRule.runOnIdle { inputRequests.tryEmit(INPUT_REQUEST) }
            composeRule.waitForIdle()
            composeRule.runOnIdle { inputRequests.tryEmit(INPUT_REQUEST) }
            composeRule.waitForIdle()
        }

        assertEquals(2, actualAttempts)
        assertEquals(1, actualFailures)
        actualLogRecorder.assertLogged("Could not open the system share sheet")
    }

    private fun setContent(
        requests: MutableSharedFlow<BackupShareRequest>,
        lifecycleOwner: LifecycleOwner,
        onShare: (BackupShareRequest) -> Boolean,
        onShareFailed: () -> Unit = {}
    ) {
        composeRule.setContent {
            CompositionLocalProvider(LocalLifecycleOwner provides lifecycleOwner) {
                ShareBackupRequests(
                    requests = requests,
                    onShare = onShare,
                    onShareFailed = onShareFailed
                )
            }
        }
    }
}
