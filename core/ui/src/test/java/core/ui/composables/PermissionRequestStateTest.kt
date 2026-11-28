package core.ui.composables

import android.Manifest
import android.app.Activity
import androidx.activity.ComponentActivity
import androidx.activity.compose.ManagedActivityResultLauncher
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.AndroidComposeTestRule
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.test.ext.junit.rules.ActivityScenarioRule
import core.data.testing.TEST_SDK
import core.ui.R
import core.ui.testing.dispatchPermissionResult
import core.ui.testing.permissionRequestCode
import core.ui.testing.permissionResultIntent
import io.mockk.mockk
import io.mockk.verify
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(manifest = Config.NONE, sdk = [TEST_SDK])
class PermissionRequestStateTest {
    @get:Rule
    val composeRule: AndroidComposeTestRule<ActivityScenarioRule<ComponentActivity>, ComponentActivity> =
        createAndroidComposeRule()

    @Test
    fun `launches each runtime permission`() {
        val inputPermissions: List<Pair<RuntimePermission, String>> = listOf(
            RuntimePermission.Calendar to Manifest.permission.READ_CALENDAR,
            RuntimePermission.Contacts to Manifest.permission.READ_CONTACTS
        )
        inputPermissions.forEach { inputPermissionAndName: Pair<RuntimePermission, String> ->
            val inputPermission: RuntimePermission = inputPermissionAndName.first
            val expectedPermission: String = inputPermissionAndName.second
            val mockLauncher: ManagedActivityResultLauncher<String, Boolean> = mockk(relaxed = true)
            val actualState: PermissionRequestState = PermissionRequestState(
                permission = inputPermission,
                launcher = mockLauncher,
                deniedDialogVisible = mutableStateOf(false)
            )
            actualState.launch()
            verify(exactly = 1) { mockLauncher.launch(expectedPermission) }
        }
    }

    @Test
    fun `launches Calendar and shows and dismisses the requested denial dialog`() {
        val inputPermission: RuntimePermission = RuntimePermission.Calendar
        val actualResults: MutableList<Pair<Boolean, Boolean>> = mutableListOf()
        lateinit var actualState: PermissionRequestState
        setPermissionContent(
            inputPermission = inputPermission,
            actualResults = actualResults,
            inputShowDenied = true,
            onStateCreated = { state: PermissionRequestState -> actualState = state }
        )
        val inputRequestCode: Int = launchPermission(actualState)
        composeRule.dispatchPermissionResult(requestCode = inputRequestCode, resultCode = Activity.RESULT_CANCELED)
        composeRule.onNodeWithText(getString(R.string.calendar_permission_denied_title)).assertIsDisplayed()
        composeRule.onNodeWithText(getString(R.string.calendar_permission_denied_message)).assertIsDisplayed()
        composeRule.runOnIdle { assertEquals(listOf(false to false), actualResults) }
        composeRule.onNodeWithText(getString(R.string.cancel)).performClick()
        composeRule.onNodeWithText(getString(R.string.calendar_permission_denied_title)).assertDoesNotExist()
        composeRule.runOnIdle { actualState.showDenied() }
        composeRule.onNodeWithText(getString(R.string.calendar_permission_denied_title)).assertIsDisplayed()
    }

    @Test
    fun `launches Contacts and leaves the denial dialog hidden unless the callback shows it`() {
        val inputPermission: RuntimePermission = RuntimePermission.Contacts
        val actualResults: MutableList<Pair<Boolean, Boolean>> = mutableListOf()
        lateinit var actualState: PermissionRequestState
        setPermissionContent(
            inputPermission = inputPermission,
            actualResults = actualResults,
            inputShowDenied = false,
            onStateCreated = { state: PermissionRequestState -> actualState = state }
        )
        val inputRequestCode: Int = launchPermission(actualState)
        composeRule.dispatchPermissionResult(
            requestCode = inputRequestCode,
            resultCode = Activity.RESULT_OK,
            resultIntent = permissionResultIntent(granted = true)
        )
        composeRule.onNodeWithText(getString(R.string.search_contacts_permission_title)).assertDoesNotExist()
        composeRule.runOnIdle { assertEquals(listOf(true to false), actualResults) }
    }

    private fun setPermissionContent(
        inputPermission: RuntimePermission,
        actualResults: MutableList<Pair<Boolean, Boolean>>,
        inputShowDenied: Boolean,
        onStateCreated: (PermissionRequestState) -> Unit
    ) {
        composeRule.setContent {
            MaterialTheme {
                val actualState: PermissionRequestState =
                    rememberPermissionRequestState(inputPermission) { granted: Boolean, canAskAgain: Boolean ->
                        actualResults += granted to canAskAgain
                        if (inputShowDenied) {
                            showDenied()
                        }
                    }
                onStateCreated(actualState)
                PermissionDeniedDialog(actualState)
            }
        }
    }

    private fun launchPermission(state: PermissionRequestState): Int {
        composeRule.runOnIdle { state.launch() }
        return composeRule.permissionRequestCode()
    }
}
