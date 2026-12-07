package core.ui

import android.net.Uri
import androidx.compose.runtime.SideEffect
import androidx.compose.ui.test.junit4.ComposeContentTestRule
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.navigation.NavHostController
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import core.data.testing.TEST_BACKUP_URI
import core.data.testing.TEST_SDK
import core.ui.model.data.BACKUP_OPEN_REQUEST_KEY
import core.ui.model.data.LAUNCHER_ROUTE
import core.ui.model.data.ONBOARDING_ROUTE
import core.ui.model.data.SETTINGS_MAIN_ROUTE
import kotlinx.coroutines.channels.BufferOverflow
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.flowOf
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

private const val REQUEST_BUFFER_CAPACITY: Int = 1

@RunWith(RobolectricTestRunner::class)
@Config(manifest = Config.NONE, sdk = [TEST_SDK])
class SendBackupOpenRequestEffectTest {
    @get:Rule
    val composeRule: ComposeContentTestRule = createComposeRule()

    private lateinit var actualNavController: NavHostController

    @Test
    fun `given Home, when an opened Backup file arrives, then Settings shows its preview request`() {
        val inputRequests: MutableSharedFlow<Uri> = createBackupOpenRequests()
        setEffectContent(inputRequests = inputRequests, inputStartDestination = LAUNCHER_ROUTE)

        assertTrue(inputRequests.tryEmit(TEST_BACKUP_URI))
        composeRule.waitForIdle()

        composeRule.runOnIdle {
            assertEquals(SETTINGS_MAIN_ROUTE, actualNavController.currentBackStackEntry?.destination?.route)
            assertEquals(
                TEST_BACKUP_URI,
                actualNavController.currentBackStackEntry?.savedStateHandle?.get<Uri>(BACKUP_OPEN_REQUEST_KEY)
            )
        }
    }

    @Test
    fun `given onboarding, when an opened Backup file arrives, then Settings shows its preview request`() {
        val inputRequests: MutableSharedFlow<Uri> = createBackupOpenRequests()
        setEffectContent(inputRequests = inputRequests, inputStartDestination = ONBOARDING_ROUTE)

        assertTrue(inputRequests.tryEmit(TEST_BACKUP_URI))
        composeRule.waitForIdle()

        composeRule.runOnIdle {
            assertEquals(SETTINGS_MAIN_ROUTE, actualNavController.currentBackStackEntry?.destination?.route)
            assertEquals(
                TEST_BACKUP_URI,
                actualNavController.currentBackStackEntry?.savedStateHandle?.get<Uri>(BACKUP_OPEN_REQUEST_KEY)
            )
        }
    }

    @Test
    fun `given Settings main, when an opened Backup file arrives, then Settings stays the only Screen added`() {
        val inputRequests: MutableSharedFlow<Uri> = createBackupOpenRequests()
        setEffectContent(inputRequests = inputRequests, inputStartDestination = LAUNCHER_ROUTE)
        assertTrue(inputRequests.tryEmit(TEST_BACKUP_URI))
        composeRule.waitForIdle()

        assertTrue(inputRequests.tryEmit(TEST_BACKUP_URI))
        composeRule.waitForIdle()

        composeRule.runOnIdle {
            assertEquals(SETTINGS_MAIN_ROUTE, actualNavController.currentBackStackEntry?.destination?.route)
            assertEquals(LAUNCHER_ROUTE, actualNavController.previousBackStackEntry?.destination?.route)
        }
    }

    @Test
    fun `given a request already waiting at start, when the app shows, then Settings shows its preview request`() {
        setEffectContent(
            inputRequests = flowOf(TEST_BACKUP_URI),
            inputStartDestination = LAUNCHER_ROUTE
        )

        composeRule.runOnIdle {
            assertEquals(SETTINGS_MAIN_ROUTE, actualNavController.currentBackStackEntry?.destination?.route)
            assertEquals(
                TEST_BACKUP_URI,
                actualNavController.currentBackStackEntry?.savedStateHandle?.get<Uri>(BACKUP_OPEN_REQUEST_KEY)
            )
        }
    }

    private fun createBackupOpenRequests(): MutableSharedFlow<Uri> = MutableSharedFlow(
        extraBufferCapacity = REQUEST_BUFFER_CAPACITY,
        onBufferOverflow = BufferOverflow.DROP_OLDEST
    )

    private fun setEffectContent(inputRequests: Flow<Uri>, inputStartDestination: String) {
        composeRule.setContent {
            val navController: NavHostController = rememberNavController()
            SideEffect { actualNavController = navController }
            NavHost(navController = navController, startDestination = inputStartDestination) {
                composable(LAUNCHER_ROUTE) {}
                composable(ONBOARDING_ROUTE) {}
                composable(route = SETTINGS_MAIN_ROUTE) {}
            }
            SendBackupOpenRequestEffect(navController = navController, backupOpenRequests = inputRequests)
        }
        composeRule.waitForIdle()
    }
}
