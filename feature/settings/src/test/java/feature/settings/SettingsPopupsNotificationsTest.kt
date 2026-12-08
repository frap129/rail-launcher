package feature.settings

import android.content.Intent
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertIsOff
import androidx.compose.ui.test.assertIsOn
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isToggleable
import androidx.compose.ui.test.junit4.ComposeContentTestRule
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import core.data.homerole.IHomeRoleSource
import core.data.prefs.IPreferencesRepository
import core.data.prefs.Settings
import core.data.testing.FakeLockScreenSource
import core.data.testing.TEST_LOCK_SCREEN_SERVICE_COMPONENT
import core.data.testing.TEST_SDK
import core.data.testing.createPreferencesRepositoryMock
import core.ui.R as CoreUiR
import core.ui.composables.getString
import core.ui.popups.IPopupSessionImpl
import core.ui.popups.PopupTestBase
import io.mockk.mockk
import io.mockk.verify
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.cancel
import kotlinx.coroutines.test.TestScope
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.shadows.ShadowDialog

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

        composeRule.showSettingsLabel(getString(R.string.show_notifications_in_app_list))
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

    @Test
    fun `given the service disabled, when Double-tap to sleep is turned on, then the disclosure shows before the setting is stored`() {
        val mockPreferencesRepository: IPreferencesRepository =
            setContent(accessGranted = true, lockScreenServiceEnabled = false)

        clickDoubleTapToSleep()

        composeRule.onNodeWithText(getString(CoreUiR.string.allow_screen_lock_title)).assertIsDisplayed()
        verify(exactly = 0) { mockPreferencesRepository.setDoubleTapToSleep(any()) }
    }

    @Test
    fun `given the disclosure shows, when Not now is tapped, then the setting is not stored`() {
        val mockPreferencesRepository: IPreferencesRepository =
            setContent(accessGranted = true, lockScreenServiceEnabled = false)
        clickDoubleTapToSleep()

        composeRule.onNodeWithText(getString(CoreUiR.string.not_now)).performClick()

        composeRule.onNodeWithText(getString(CoreUiR.string.allow_screen_lock_title)).assertDoesNotExist()
        verify(exactly = 0) { mockPreferencesRepository.setDoubleTapToSleep(any()) }
    }

    @Test
    fun `given the disclosure shows, when Back dismisses it, then the setting is not stored`() {
        val mockPreferencesRepository: IPreferencesRepository =
            setContent(accessGranted = true, lockScreenServiceEnabled = false)
        clickDoubleTapToSleep()

        composeRule.runOnIdle { requireNotNull(ShadowDialog.getLatestDialog()).onBackPressed() }
        composeRule.waitForIdle()

        composeRule.onNodeWithText(getString(CoreUiR.string.allow_screen_lock_title)).assertDoesNotExist()
        verify(exactly = 0) { mockPreferencesRepository.setDoubleTapToSleep(any()) }
    }

    @Test
    fun `given the disclosure shows, when Open settings is tapped, then the setting is stored and Rail's accessibility entry is requested`() {
        val mockPreferencesRepository: IPreferencesRepository =
            setContent(accessGranted = true, lockScreenServiceEnabled = false)
        clickDoubleTapToSleep()

        composeRule.onNodeWithText(getString(CoreUiR.string.open_settings)).performClick()

        verify(exactly = 1) { mockPreferencesRepository.setDoubleTapToSleep(true) }
        assertRailAccessibilityEntryRequested()
    }

    @Test
    fun `given the service enabled, when Double-tap to sleep is turned on, then the setting is stored and no disclosure shows`() {
        val mockPreferencesRepository: IPreferencesRepository =
            setContent(accessGranted = true, lockScreenServiceEnabled = true)

        clickDoubleTapToSleep()

        composeRule.onNodeWithText(getString(CoreUiR.string.allow_screen_lock_title)).assertDoesNotExist()
        verify(exactly = 1) { mockPreferencesRepository.setDoubleTapToSleep(true) }
    }

    @Test
    fun `given Double-tap to sleep on with the service disabled, when its row is tapped, then the disclosure shows again without storing`() {
        val mockPreferencesRepository: IPreferencesRepository =
            setContent(accessGranted = true, inputSettings = Settings(doubleTapToSleep = true), lockScreenServiceEnabled = false)

        clickDoubleTapToSleep()

        composeRule.onNodeWithText(getString(CoreUiR.string.allow_screen_lock_title)).assertIsDisplayed()
        verify(exactly = 0) { mockPreferencesRepository.setDoubleTapToSleep(any()) }
    }

    @Test
    fun `given Double-tap to sleep on with the service disabled, when Open settings is tapped in the reopened disclosure, then the setting is stored and Rail's accessibility entry is requested`() {
        val mockPreferencesRepository: IPreferencesRepository =
            setContent(accessGranted = true, inputSettings = Settings(doubleTapToSleep = true), lockScreenServiceEnabled = false)
        clickDoubleTapToSleep()

        composeRule.onNodeWithText(getString(CoreUiR.string.open_settings)).performClick()

        verify(exactly = 1) { mockPreferencesRepository.setDoubleTapToSleep(true) }
        assertRailAccessibilityEntryRequested()
    }

    @Test
    fun `given Double-tap to sleep on with the service disabled, when its switch is tapped, then the setting is stored off`() {
        val mockPreferencesRepository: IPreferencesRepository =
            setContent(accessGranted = true, inputSettings = Settings(doubleTapToSleep = true), lockScreenServiceEnabled = false)

        composeRule
            .onNode(isToggleable() and hasAnyAncestor(hasText(getString(R.string.double_tap_to_sleep))))
            .performClick()

        composeRule.onNodeWithText(getString(CoreUiR.string.allow_screen_lock_title)).assertDoesNotExist()
        verify(exactly = 1) { mockPreferencesRepository.setDoubleTapToSleep(false) }
    }

    @Test
    fun `given Double-tap to sleep on and the service disabled, when Settings shows, then it needs setup`() {
        setContent(accessGranted = true, inputSettings = Settings(doubleTapToSleep = true), lockScreenServiceEnabled = false)

        composeRule.onNode(
            hasText(getString(R.string.double_tap_to_sleep)) and
                hasText(getString(R.string.double_tap_to_sleep_needs_setup))
        ).assertIsDisplayed()
    }

    @Test
    fun `given Double-tap to sleep on and the service enabled, when Settings shows, then it shows its summary`() {
        setContent(accessGranted = true, inputSettings = Settings(doubleTapToSleep = true), lockScreenServiceEnabled = true)

        composeRule.onNode(
            hasText(getString(R.string.double_tap_to_sleep)) and
                hasText(getString(R.string.double_tap_to_sleep_summary))
        ).assertIsDisplayed()
    }

    private fun clickDoubleTapToSleep() {
        composeRule.showSettingsLabel(getString(R.string.double_tap_to_sleep)).performClick()
    }

    private fun assertRailAccessibilityEntryRequested() {
        val actualIntent: Intent? = shadowOf(RuntimeEnvironment.getApplication()).nextStartedActivity
        assertEquals("android.settings.ACCESSIBILITY_DETAILS_SETTINGS", actualIntent?.action)
        assertEquals(
            TEST_LOCK_SCREEN_SERVICE_COMPONENT.flattenToString(),
            actualIntent?.getStringExtra(Intent.EXTRA_COMPONENT_NAME)
        )
    }

    private fun setContent(
        accessGranted: Boolean,
        inputSettings: Settings = Settings(),
        lockScreenServiceEnabled: Boolean = false
    ): IPreferencesRepository {
        val mockSettingsPreferencesRepository: IPreferencesRepository = createPreferencesRepositoryMock(settings = inputSettings)
        val inputPopupSettingsViewModel: PopupSettingsViewModel = createPopupSettingsViewModel(
            scope = testScope.backgroundScope,
            collaborators = testScope.createCollaborators(),
            mockPreferencesRepository = mockSettingsPreferencesRepository,
            accessCheck = { accessGranted },
            mockFolderRepository = mockFolderRepository,
            mockPopupRepository = mockPopupRepository
        )
        val mockLockScreenSource: FakeLockScreenSource = FakeLockScreenSource(isServiceEnabled = lockScreenServiceEnabled)
        val inputSettingsViewModel: SettingsViewModel = createSettingsViewModel(
            mockPreferencesRepository = mockSettingsPreferencesRepository,
            mockLockScreenSource = mockLockScreenSource
        )
        val mockHomeRoleSource: IHomeRoleSource = mockk(relaxed = true)
        val inputPopupSession: IPopupSessionImpl = IPopupSessionImpl()
        composeRule.setContent {
            SettingsPopupsScreen(
                settingsViewModel = inputSettingsViewModel,
                popupSession = inputPopupSession,
                homeRoleSource = mockHomeRoleSource,
                lockScreenSource = mockLockScreenSource,
                viewModel = inputPopupSettingsViewModel
            )
        }
        return mockSettingsPreferencesRepository
    }
}
