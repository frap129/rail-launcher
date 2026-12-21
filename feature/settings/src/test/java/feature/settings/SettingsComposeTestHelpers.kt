package feature.settings

import androidx.compose.runtime.SideEffect
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.SemanticsNodeInteraction
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasScrollToNodeAction
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isDialog
import androidx.compose.ui.test.junit4.ComposeContentTestRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.performTextInput
import androidx.navigation.NavHostController
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import core.ui.R as CoreUiR
import core.ui.composables.getString
import core.ui.testing.UI_WAIT_TIMEOUT_MILLIS
import core.util.IRailProcess

/** Scrolls the Settings list to [label] and asserts it is shown. */
fun ComposeContentTestRule.showSettingsLabel(label: String): SemanticsNodeInteraction {
    onNode(hasScrollToNodeAction()).performScrollToNode(hasText(label))
    return onNodeWithText(label).assertIsDisplayed()
}

/** Types [name] into the open Save theme dialog and saves it. */
fun ComposeContentTestRule.enterThemeName(name: String) {
    onNode(hasSetTextAction()).performTextInput(name)
    onNode(hasText(getString(CoreUiR.string.save)) and hasAnyAncestor(isDialog())).performClick()
}

/** Asserts this node announces its changes politely to accessibility services. */
fun SemanticsNodeInteraction.assertPoliteLiveRegion(): SemanticsNodeInteraction =
    assert(SemanticsMatcher.expectValue(SemanticsProperties.LiveRegion, LiveRegionMode.Polite))

/** Waits until a node with [description] is composed and shown. */
fun ComposeContentTestRule.waitForContentDescription(description: String) {
    waitUntil(timeoutMillis = UI_WAIT_TIMEOUT_MILLIS) {
        onAllNodes(hasContentDescription(description)).fetchSemanticsNodes().isNotEmpty()
    }
}

/** Sets the Settings NavHost at [startDestination], reporting its created [NavHostController]. */
fun ComposeContentTestRule.setSettingsScreenContent(
    startDestination: String,
    viewModel: SettingsViewModel,
    railProcess: IRailProcess,
    onNavControllerCreated: (NavHostController) -> Unit
) {
    setContent {
        val navController: NavHostController = rememberNavController()
        SideEffect { onNavControllerCreated(navController) }
        NavHost(navController = navController, startDestination = startDestination) {
            composable(
                route = settingsDestination.route,
                arguments = settingsDestination.arguments
            ) { backStackEntry ->
                SettingsScreen(
                    navController = navController,
                    backStackEntry = backStackEntry,
                    viewModel = viewModel,
                    railProcess = railProcess
                )
            }
        }
    }
}
