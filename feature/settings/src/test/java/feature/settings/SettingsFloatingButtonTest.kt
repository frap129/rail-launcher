package feature.settings

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsOff
import androidx.compose.ui.test.assertIsOn
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.ComposeContentTestRule
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import core.data.launchables.model.LaunchableGroup
import core.data.prefs.FloatingButtonSettings
import core.data.prefs.TapAction
import core.data.testing.TEST_SDK
import core.ui.R as CoreUiR
import core.ui.composables.getString
import core.ui.popups.PopupTestBase
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.cancel
import kotlinx.coroutines.test.TestScope
import org.junit.After
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [TEST_SDK])
class SettingsFloatingButtonTest : PopupTestBase() {
    @get:Rule
    val composeRule: ComposeContentTestRule = createComposeRule()

    private val testScope: TestScope = TestScope(mainDispatcherRule.dispatcher)

    @After
    fun tearDown() {
        testScope.cancel()
    }

    @Test
    fun `turning the Floating button on in Gestures shows its Tap action row`() {
        composeRule.setSettingsPopupsContent(
            testScope = testScope,
            floatingButtonSettings = FloatingButtonSettings(enabled = false),
            mockFolderRepository = mockFolderRepository,
            mockPopupRepository = mockPopupRepository,
            collaborators = testScope.createCollaborators()
        )

        composeRule.showSettingsLabel(getString(R.string.floating_button)).assertIsOff()
        composeRule.onNodeWithText(getString(R.string.floating_button_tap_action)).assertDoesNotExist()

        composeRule.showSettingsLabel(getString(R.string.floating_button)).performClick()

        composeRule.waitUntil {
            composeRule.onAllNodes(hasText(getString(R.string.floating_button_tap_action))).fetchSemanticsNodes().isNotEmpty()
        }
        composeRule.showSettingsLabel(getString(R.string.floating_button)).assertIsOn()
        composeRule.onNodeWithText(getString(R.string.floating_button_tap_action)).assertIsDisplayed()
        composeRule.onNodeWithText(getString(R.string.none)).assertIsDisplayed()
    }

    @Test
    fun `picks an App or Standalone shortcut for the Floating button Tap action`() {
        setLaunchableGroups(
            groups = listOf(
                LaunchableGroup.InitialGroup(label = "E", items = listOf(inputApp, inputShortcut)),
                LaunchableGroup.Builtin(items = listOf(inputRailLaunchable))
            )
        )
        composeRule.setSettingsPopupsContent(
            testScope = testScope,
            floatingButtonSettings = FloatingButtonSettings(
                enabled = true,
                tapAction = TapAction.Launchable(key = inputApp.key)
            ),
            mockFolderRepository = mockFolderRepository,
            mockPopupRepository = mockPopupRepository,
            mockLaunchableRepository = mockLaunchableRepository,
            collaborators = testScope.createCollaborators()
        )

        composeRule.showSettingsLabel(getString(R.string.floating_button_tap_action))
        composeRule.onNode(hasText(getString(R.string.floating_button_tap_action)) and hasClickAction()).performClick()

        composeRule.waitUntil {
            composeRule.onAllNodes(hasText(inputShortcut.name)).fetchSemanticsNodes().isNotEmpty()
        }
        composeRule.onAllNodesWithText(inputApp.name).onFirst().assertIsDisplayed()
        composeRule.onNodeWithText(inputShortcut.name).assertIsDisplayed()
        composeRule.onNodeWithText(inputRailLaunchable.name).assertDoesNotExist()
        composeRule.onNodeWithText(inputFolder.name).assertDoesNotExist()

        composeRule.onNodeWithText(inputShortcut.name).performClick()

        composeRule.waitUntil {
            composeRule.onAllNodesWithText(inputApp.name).fetchSemanticsNodes().isEmpty()
        }
        composeRule.onNodeWithText(inputShortcut.name).assertIsDisplayed()
    }

    @Test
    fun `lists the Floating button fixed choices above its Launchables and saves the chosen one`() {
        setLaunchableGroups(groups = listOf(LaunchableGroup.InitialGroup(label = "E", items = listOf(inputApp))))
        composeRule.setSettingsPopupsContent(
            testScope = testScope,
            floatingButtonSettings = FloatingButtonSettings(enabled = true),
            mockFolderRepository = mockFolderRepository,
            mockPopupRepository = mockPopupRepository,
            mockLaunchableRepository = mockLaunchableRepository,
            collaborators = testScope.createCollaborators()
        )
        composeRule.showSettingsLabel(getString(R.string.floating_button_tap_action))
        composeRule.onNode(hasText(getString(R.string.floating_button_tap_action)) and hasClickAction()).performClick()

        composeRule.waitUntil {
            composeRule.onAllNodes(hasText(inputApp.name)).fetchSemanticsNodes().isNotEmpty()
        }
        val actualSearchTop = composeRule.onNodeWithText(getString(CoreUiR.string.open_search))
            .assertIsDisplayed().getUnclippedBoundsInRoot().top
        val actualAppListTop = composeRule.onNodeWithText(getString(CoreUiR.string.open_app_list))
            .assertIsDisplayed().getUnclippedBoundsInRoot().top
        val actualAgendaTop = composeRule.onNodeWithText(getString(CoreUiR.string.open_agenda))
            .assertIsDisplayed().getUnclippedBoundsInRoot().top
        val actualLaunchableTop = composeRule.onNodeWithText(inputApp.name)
            .assertIsDisplayed().getUnclippedBoundsInRoot().top
        assertTrue(actualSearchTop < actualAppListTop)
        assertTrue(actualAppListTop < actualAgendaTop)
        assertTrue(actualAgendaTop < actualLaunchableTop)

        composeRule.onNodeWithText(getString(CoreUiR.string.open_search)).performClick()

        composeRule.waitUntil {
            composeRule.onAllNodesWithText(inputApp.name).fetchSemanticsNodes().isEmpty()
        }
        composeRule.onNodeWithText(getString(CoreUiR.string.open_search)).assertIsDisplayed()
        composeRule.onNodeWithText(getString(R.string.none)).assertDoesNotExist()
    }
}
