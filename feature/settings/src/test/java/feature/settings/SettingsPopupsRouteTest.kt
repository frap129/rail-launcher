package feature.settings

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.ComposeContentTestRule
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.navigation.NavGraphBuilder
import androidx.navigation.NavHostController
import androidx.navigation.compose.composable
import core.data.accessibility.ILockScreenSource
import core.data.homerole.IHomeRoleSource
import core.data.prefs.FloatingButtonSettings
import core.data.testing.FakeLockScreenSource
import core.data.testing.TEST_SDK
import core.ui.R as CoreUiR
import core.ui.composables.getString
import core.ui.popups.IPopupSession
import core.ui.popups.PopupTestBase
import core.ui.testing.KoinRule
import core.util.IRailProcess
import io.mockk.mockk
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.test.TestScope
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.koin.core.context.loadKoinModules
import org.koin.core.module.dsl.viewModel
import org.koin.dsl.module
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

private const val FLOATING_BUTTON_SETTINGS_ROUTE_LITERAL: String = "settings/popups?section=floating_button"
private const val SETTINGS_ROUTE_PATTERN_LITERAL: String = "settings/{screen}?section={section}"

@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [TEST_SDK])
class SettingsPopupsRouteTest : PopupTestBase() {
    @get:Rule
    val composeRule: ComposeContentTestRule = createComposeRule()

    @get:Rule
    val koinRule: KoinRule = KoinRule(listOf(module {}))

    private val testScope: TestScope = TestScope(mainDispatcherRule.dispatcher)

    private lateinit var actualNavController: NavHostController

    @After
    fun tearDown() {
        testScope.cancel()
    }

    @Test
    fun `opens the Gestures and Pop-ups screen at the Floating button rows from its section route`() {
        setPopupsRouteContent(startRoute = FLOATING_BUTTON_SETTINGS_ROUTE_LITERAL)

        composeRule.onNodeWithText(getString(R.string.floating_button_tap_action)).assertIsDisplayed()
        composeRule.onNodeWithText(getString(R.string.floating_button_swipe_up_action)).assertIsDisplayed()
        composeRule.onNodeWithText(getString(CoreUiR.string.search_swipe_up)).assertDoesNotExist()
    }

    @Test
    fun `keeps the plain Gestures and Pop-ups route at the top`() {
        setPopupsRouteContent(startRoute = "settings/popups")

        composeRule.onNodeWithText(getString(R.string.gestures)).assertIsDisplayed()
        composeRule.onNodeWithText(getString(CoreUiR.string.search_swipe_up)).assertIsDisplayed()
    }

    @Test
    fun `opens the Gestures and Pop-ups screen at the top from Rail Settings`() {
        setPopupsRouteContent(startRoute = "settings/main")

        composeRule.showSettingsLabel(getString(R.string.gestures_and_popups)).performClick()
        composeRule.waitForIdle()

        composeRule.onNodeWithText(getString(R.string.gestures)).assertIsDisplayed()
        composeRule.runOnIdle { assertPopupsRoute(section = null) }
    }

    @Test
    fun `returns to Home when Back leaves the Floating button section`() {
        setPopupsRouteContent(
            startRoute = "launcher",
            extraDestinations = { composable("launcher") {} }
        )
        composeRule.runOnIdle {
            actualNavController.navigate(FLOATING_BUTTON_SETTINGS_ROUTE_LITERAL)
        }
        composeRule.waitForIdle()
        composeRule.onNodeWithText(getString(R.string.floating_button_tap_action)).assertIsDisplayed()
        composeRule.runOnIdle { assertPopupsRoute(section = "floating_button") }

        composeRule.onNodeWithContentDescription(getString(CoreUiR.string.back)).performClick()
        composeRule.waitForIdle()

        composeRule.runOnIdle {
            assertEquals("launcher", actualNavController.currentBackStackEntry?.destination?.route)
        }
    }

    private fun assertPopupsRoute(section: String?) {
        val actualEntry = requireNotNull(actualNavController.currentBackStackEntry)
        assertEquals(SETTINGS_ROUTE_PATTERN_LITERAL, actualEntry.destination.route)
        assertEquals("popups", actualEntry.arguments?.getString("screen"))
        assertEquals(section, actualEntry.arguments?.getString("section"))
    }

    private fun setPopupsRouteContent(startRoute: String, extraDestinations: NavGraphBuilder.() -> Unit = {}) {
        val wiring: SettingsPopupsTestWiring = createSettingsPopupsTestWiring(
            testScope = testScope,
            floatingButtonSettingsFlow = MutableStateFlow(FloatingButtonSettings(enabled = true)),
            mockFolderRepository = mockFolderRepository,
            mockPopupRepository = mockPopupRepository,
            collaborators = testScope.createCollaborators()
        )
        val mockHomeRoleSource: IHomeRoleSource = mockk(relaxed = true)
        val inputLockScreenSource: ILockScreenSource = FakeLockScreenSource()
        loadKoinModules(
            module {
                single<IPopupSession> { wiring.popupSession }
                single<IHomeRoleSource> { mockHomeRoleSource }
                single<ILockScreenSource> { inputLockScreenSource }
                viewModel { (_: IPopupSession) -> wiring.popupSettingsViewModel }
            }
        )
        composeRule.setSettingsScreenContent(
            startDestination = startRoute,
            viewModel = wiring.settingsViewModel,
            railProcess = mockk<IRailProcess>(relaxed = true),
            onNavControllerCreated = { navController: NavHostController -> actualNavController = navController },
            extraDestinations = extraDestinations
        )
        composeRule.waitForIdle()
    }
}
