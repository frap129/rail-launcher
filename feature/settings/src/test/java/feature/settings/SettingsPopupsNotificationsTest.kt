package feature.settings

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertIsOff
import androidx.compose.ui.test.assertIsOn
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.ComposeContentTestRule
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import core.data.homerole.IHomeRoleSource
import core.data.prefs.IPreferencesRepository
import core.data.prefs.Settings
import core.data.testing.TEST_SDK
import core.data.testing.createPreferencesRepositoryMock
import core.ui.R as CoreUiR
import core.ui.composables.getString
import core.ui.popups.IPopupSessionImpl
import core.ui.popups.PopupTestBase
import io.mockk.mockk
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.cancel
import kotlinx.coroutines.test.TestScope
import org.junit.After
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [TEST_SDK])
class SettingsPopupsNotificationsTest : PopupTestBase() {
    @get:Rule
    val composeRule: ComposeContentTestRule = createComposeRule()

    private val testScope: TestScope = TestScope(mainDispatcherRule.dispatcher)

    @After
    fun tearDown() {
        testScope.cancel()
    }

    @Test
    fun `given no notification access, when Settings shows, then Home Notifications is off despite being stored on`() {
        setContent(accessGranted = false, inputSettings = Settings(homeNotificationsEnabled = true))

        composeRule.showSettingsLabel(getString(R.string.home_notifications)).assertIsOff()
    }

    @Test
    fun `given notification access and Home Notifications stored on, when Settings shows, then the switch is on`() {
        setContent(accessGranted = true, inputSettings = Settings(homeNotificationsEnabled = true))

        composeRule.showSettingsLabel(getString(R.string.home_notifications)).assertIsOn()
    }

    @Test
    fun `given no notification access, when Home Notifications is turned on, then access is requested`() {
        setContent(accessGranted = false, inputSettings = Settings(homeNotificationsEnabled = true))

        composeRule.showSettingsLabel(getString(R.string.home_notifications)).performClick()

        composeRule.onNodeWithText(getString(CoreUiR.string.allow_notification_access_title)).assertIsDisplayed()
    }

    @Test
    fun `given no notification access, when Settings shows, then Show notifications in the App List is disabled`() {
        setContent(accessGranted = false, inputSettings = Settings(homeNotificationsEnabled = true))

        composeRule.showSettingsLabel(getString(R.string.show_notifications_in_app_list)).assertIsNotEnabled()
    }

    @Test
    fun `given Home Notifications off, when Settings shows, then Show notifications in the App List is disabled with its dependency summary`() {
        setContent(accessGranted = true, inputSettings = Settings(homeNotificationsEnabled = false))

        composeRule.onNode(
            hasText(getString(R.string.show_notifications_in_app_list)) and
                hasText(getString(R.string.show_notifications_in_app_list_summary))
        ).assertIsDisplayed().assertIsNotEnabled()
    }

    @Test
    fun `given Home Notifications on, when Settings shows, then Show notifications in the App List is enabled without its dependency summary`() {
        setContent(accessGranted = true, inputSettings = Settings(homeNotificationsEnabled = true))

        composeRule.showSettingsLabel(getString(R.string.show_notifications_in_app_list)).assertIsEnabled()
        composeRule.onNode(
            hasText(getString(R.string.show_notifications_in_app_list)) and
                hasText(getString(R.string.show_notifications_in_app_list_summary))
        ).assertDoesNotExist()
    }

    private fun setContent(accessGranted: Boolean, inputSettings: Settings = Settings()) {
        val mockSettingsPreferencesRepository: IPreferencesRepository = createPreferencesRepositoryMock(settings = inputSettings)
        val inputPopupSettingsViewModel: PopupSettingsViewModel = createPopupSettingsViewModel(
            scope = testScope.backgroundScope,
            collaborators = testScope.createCollaborators(),
            mockPreferencesRepository = mockSettingsPreferencesRepository,
            accessCheck = { accessGranted },
            mockFolderRepository = mockFolderRepository,
            mockPopupRepository = mockPopupRepository
        )
        val inputSettingsViewModel: SettingsViewModel = createSettingsViewModel(
            mockPreferencesRepository = mockSettingsPreferencesRepository
        )
        val mockHomeRoleSource: IHomeRoleSource = mockk(relaxed = true)
        val inputPopupSession: IPopupSessionImpl = IPopupSessionImpl()
        composeRule.setContent {
            SettingsPopupsScreen(
                settingsViewModel = inputSettingsViewModel,
                popupSession = inputPopupSession,
                homeRoleSource = mockHomeRoleSource,
                viewModel = inputPopupSettingsViewModel
            )
        }
    }
}
