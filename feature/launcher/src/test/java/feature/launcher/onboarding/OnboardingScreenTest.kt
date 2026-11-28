package feature.launcher.onboarding

import androidx.activity.ComponentActivity
import androidx.compose.material3.MaterialTheme
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.assertHasClickAction
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.AndroidComposeTestRule
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.navigation.NavController
import androidx.navigation.NavOptionsBuilder
import androidx.test.ext.junit.rules.ActivityScenarioRule
import core.data.homerole.IHomeRoleSource
import core.data.prefs.IPreferencesRepository
import core.data.testing.TEST_SDK
import core.data.testing.createPreferencesRepositoryMock
import core.ui.R as CoreUiR
import core.ui.composables.getString
import core.ui.model.data.LAUNCHER_ROUTE
import feature.launcher.R
import io.mockk.every
import io.mockk.mockk
import io.mockk.verify
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(manifest = Config.NONE, sdk = [TEST_SDK])
class OnboardingScreenTest {
    @get:Rule
    val composeRule: AndroidComposeTestRule<ActivityScenarioRule<ComponentActivity>, ComponentActivity> =
        createAndroidComposeRule()

    @Test
    fun `given each page, when it loads, then its guidance and labelled controls are visible`() {
        setOnboardingContent()
        OnboardingPage.entries.forEach { inputPage: OnboardingPage ->
            composeRule.onNodeWithText(getString(inputPage.title)).assertIsDisplayed()
            composeRule.onNodeWithText(getString(inputPage.body)).assertIsDisplayed()
            composeRule.onNodeWithText(getString(inputPage.title)).assert(
                SemanticsMatcher.expectValue(SemanticsProperties.Heading, Unit)
            )
            composeRule.onNodeWithText(getString(R.string.onboarding_skip)).assertHasClickAction()
            val expectedActionLabel: String = getString(
                if (inputPage == OnboardingPage.entries.last()) R.string.onboarding_finish else CoreUiR.string.next
            )
            composeRule.onNodeWithText(expectedActionLabel).assertHasClickAction()
            if (inputPage != OnboardingPage.entries.last()) {
                composeRule.onNodeWithText(expectedActionLabel).performClick()
            }
        }
    }

    @Test
    fun `given the first page, when it loads, then TalkBack gets the step progress`() {
        setOnboardingContent()
        val expectedProgress: String = getString(R.string.onboarding_step, 1, OnboardingPage.entries.size)
        composeRule.onNodeWithContentDescription(expectedProgress).assertIsDisplayed()
    }

    @Test
    fun `given the Rail body, when it is read, then its first sentence does not define Rail as the App List`() {
        val actualRailBody: String = getString(R.string.onboarding_rail_body)
        val actualRailIntroduction: String = actualRailBody.substringBefore(".")
        assertFalse(actualRailIntroduction.contains("App List"))
    }

    @Test
    fun `given the Widget Area page, when its title is read, then it names the Widget Area`() {
        val actualWidgetAreaTitle: String = getString(OnboardingPage.WidgetArea.title)
        assertTrue(actualWidgetAreaTitle.contains("Widget Area"))
    }

    @Test
    fun `given the Search and Pop-up bodies, when they are read, then they name Shortcuts`() {
        val actualSearchBody: String = getString(R.string.onboarding_search_body)
        val actualPopUpsBody: String = getString(R.string.onboarding_pop_ups_body)
        assertTrue(actualSearchBody.contains("Shortcuts"))
        assertTrue(actualPopUpsBody.contains("Shortcuts"))
    }

    @Test
    fun `given a later page, when Back is tapped, then the previous page is shown`() {
        setOnboardingContent()
        advanceToPage(OnboardingPage.Search)
        composeRule.onNodeWithText(getString(CoreUiR.string.back)).performClick()
        composeRule.onNodeWithText(getString(OnboardingPage.Favorites.title)).assertIsDisplayed()
    }

    @Test
    fun `given a later page, when system Back is pressed, then the previous page is shown without completing`() {
        val mockHarness: OnboardingScreenHarness = createOnboardingScreenHarness()
        setOnboardingScreen(mockHarness = mockHarness)
        advanceToPage(OnboardingPage.Search)
        composeRule.activity.onBackPressedDispatcher.onBackPressed()
        composeRule.onNodeWithText(getString(OnboardingPage.Favorites.title)).assertIsDisplayed()
        verify(exactly = 0) { mockHarness.mockPreferencesRepository.setOnboardingCompleted(any()) }
        verify(exactly = 0) { mockHarness.mockNavController.popBackStack(any<String>(), any()) }
        verify(exactly = 0) { mockHarness.mockNavController.navigate(any<String>(), any<NavOptionsBuilder.() -> Unit>()) }
    }

    @Test
    fun `given the first page, when it loads, then the Back handler is disabled`() {
        setOnboardingContent()
        val actualHasEnabledBackCallbacks: Boolean = composeRule.activity.onBackPressedDispatcher.hasEnabledCallbacks()
        assertFalse(actualHasEnabledBackCallbacks)
    }

    @Test
    fun `given a later page, when Skip is tapped, then onboarding completes`() {
        var actualCompletions: Int = 0
        setOnboardingContent(onComplete = { actualCompletions++ })
        advanceToPage(OnboardingPage.PopUps)
        composeRule.onNodeWithText(getString(R.string.onboarding_skip)).performClick()
        composeRule.runOnIdle { assertEquals(1, actualCompletions) }
    }

    @Test
    fun `given the first page, when Skip is tapped, then completion is stored and Home is shown`() {
        val mockHarness: OnboardingScreenHarness = createOnboardingScreenHarness()
        setOnboardingScreen(mockHarness = mockHarness)
        composeRule.onNodeWithText(getString(R.string.onboarding_skip)).performClick()
        verify(exactly = 1) { mockHarness.mockPreferencesRepository.setOnboardingCompleted(true) }
        verify(exactly = 1) { mockHarness.mockNavController.popBackStack(LAUNCHER_ROUTE, false) }
    }

    @Test
    fun `given the last page, when Finish setup is tapped, then the Home role is requested and Home is shown`() {
        val mockHarness: OnboardingScreenHarness = createOnboardingScreenHarness()
        val mockHomeRoleSource: IHomeRoleSource = mockk()
        every { mockHomeRoleSource.createHomeRoleRequestIntent() } returns null
        setOnboardingScreen(mockHarness = mockHarness, mockHomeRoleSource = mockHomeRoleSource)
        advanceToPage(OnboardingPage.HomeRole)
        composeRule.onNodeWithText(getString(R.string.onboarding_finish)).performClick()
        verify(exactly = 1) { mockHomeRoleSource.createHomeRoleRequestIntent() }
        verify(exactly = 1) { mockHarness.mockPreferencesRepository.setOnboardingCompleted(true) }
        verify(exactly = 1) { mockHarness.mockNavController.popBackStack(LAUNCHER_ROUTE, false) }
    }

    private fun advanceToPage(inputPage: OnboardingPage) {
        repeat(inputPage.ordinal) { _: Int ->
            composeRule.onNodeWithText(getString(CoreUiR.string.next)).performClick()
        }
    }

    private fun setOnboardingContent(onComplete: () -> Unit = {}, onRequestHomeRole: () -> Unit = {}) {
        composeRule.setContent {
            MaterialTheme {
                OnboardingContent(
                    onComplete = onComplete,
                    onRequestHomeRole = onRequestHomeRole
                )
            }
        }
    }

    private fun setOnboardingScreen(mockHarness: OnboardingScreenHarness, mockHomeRoleSource: IHomeRoleSource = mockk(relaxed = true)) {
        composeRule.setContent {
            MaterialTheme {
                OnboardingScreen(
                    navController = mockHarness.mockNavController,
                    preferencesRepository = mockHarness.mockPreferencesRepository,
                    homeRoleSource = mockHomeRoleSource
                )
            }
        }
    }

    private fun createOnboardingScreenHarness(): OnboardingScreenHarness {
        val mockPreferencesRepository: IPreferencesRepository = createPreferencesRepositoryMock()
        val mockNavController: NavController = mockk(relaxed = true)
        every { mockNavController.currentBackStackEntry } returns null
        every { mockNavController.popBackStack(LAUNCHER_ROUTE, false) } returns true
        return OnboardingScreenHarness(
            mockPreferencesRepository = mockPreferencesRepository,
            mockNavController = mockNavController
        )
    }
}

private data class OnboardingScreenHarness(val mockPreferencesRepository: IPreferencesRepository, val mockNavController: NavController)
