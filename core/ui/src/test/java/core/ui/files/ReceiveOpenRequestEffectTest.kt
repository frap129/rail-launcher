package core.ui.files

import android.net.Uri
import androidx.compose.runtime.remember
import androidx.compose.ui.test.junit4.ComposeContentTestRule
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.lifecycle.SavedStateHandle
import core.data.testing.TEST_BACKUP_URI
import core.data.testing.TEST_SDK
import core.ui.model.data.BACKUP_OPEN_REQUEST_KEY
import core.ui.model.data.createBackupOpenRequest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [TEST_SDK])
class ReceiveOpenRequestEffectTest {
    @get:Rule
    val composeRule: ComposeContentTestRule = createComposeRule()

    @Test
    fun `given an opened Backup file, when Settings shows, then its preview is requested once`() {
        val inputSavedStateHandle: SavedStateHandle = SavedStateHandle(mapOf(BACKUP_OPEN_REQUEST_KEY to TEST_BACKUP_URI))
        val actualPreviewUris: MutableList<Uri> = mutableListOf()

        composeRule.setContent {
            val request = remember(inputSavedStateHandle) {
                createBackupOpenRequest(savedStateHandle = inputSavedStateHandle)
            }
            ReceiveOpenRequestEffect(
                request = request,
                failureMessage = "Could not open the Backup preview",
                onRequest = { backupUri: Uri -> actualPreviewUris += backupUri }
            )
        }
        composeRule.waitForIdle()

        composeRule.runOnIdle {
            assertEquals(listOf(TEST_BACKUP_URI), actualPreviewUris)
            assertNull(inputSavedStateHandle.get<Uri>(BACKUP_OPEN_REQUEST_KEY))
        }
    }

    @Test
    fun `given no opened Backup file, when Settings shows, then no preview is requested`() {
        val inputSavedStateHandle: SavedStateHandle = SavedStateHandle()
        val actualPreviewUris: MutableList<Uri> = mutableListOf()

        composeRule.setContent {
            val request = remember(inputSavedStateHandle) {
                createBackupOpenRequest(savedStateHandle = inputSavedStateHandle)
            }
            ReceiveOpenRequestEffect(
                request = request,
                failureMessage = "Could not open the Backup preview",
                onRequest = { backupUri: Uri -> actualPreviewUris += backupUri }
            )
        }
        composeRule.waitForIdle()

        composeRule.runOnIdle { assertEquals(emptyList<Uri>(), actualPreviewUris) }
    }
}
