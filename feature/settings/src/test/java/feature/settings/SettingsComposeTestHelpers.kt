package feature.settings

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
import core.ui.R as CoreUiR
import core.ui.composables.getString
import core.ui.testing.UI_WAIT_TIMEOUT_MILLIS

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
