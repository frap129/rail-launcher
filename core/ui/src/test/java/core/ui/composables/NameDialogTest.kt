package core.ui.composables

import androidx.compose.runtime.MutableState
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertTextContains
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.junit4.ComposeContentTestRule
import androidx.compose.ui.test.junit4.StateRestorationTester
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.performTextInputSelection
import androidx.compose.ui.test.performTextReplacement
import androidx.compose.ui.text.TextRange
import core.data.testing.TEST_OTHER_THEME_NAME
import core.data.testing.TEST_SDK
import core.data.testing.TEST_THEME_NAME
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

private const val INPUT_TYPED_NAME: String = "Evening"
private val INPUT_SELECTION: TextRange = TextRange(start = 1, end = 3)

@OptIn(ExperimentalTestApi::class)
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [TEST_SDK])
class NameDialogTest {
    @get:Rule
    val composeRule: ComposeContentTestRule = createComposeRule()

    private val restorationTester: StateRestorationTester = StateRestorationTester(composeRule)

    @Test
    fun `keeps the typed name and its selection when the Activity is recreated`() {
        setDialogContent(inputNameState = mutableStateOf(TEST_THEME_NAME))
        composeRule.onNode(hasSetTextAction()).performTextReplacement(INPUT_TYPED_NAME)
        composeRule.onNode(hasSetTextAction()).performTextInputSelection(INPUT_SELECTION)

        restorationTester.emulateSavedInstanceStateRestore()

        composeRule.onNode(hasSetTextAction()).assertTextContains(INPUT_TYPED_NAME)
        assertSelection(expectedSelection = INPUT_SELECTION)
    }

    @Test
    fun `prefills and selects a different initial name`() {
        val inputNameState: MutableState<String> = mutableStateOf(TEST_THEME_NAME)
        setDialogContent(inputNameState = inputNameState)
        composeRule.onNode(hasSetTextAction()).performTextReplacement(INPUT_TYPED_NAME)

        composeRule.runOnIdle { inputNameState.value = TEST_OTHER_THEME_NAME }

        composeRule.onNode(hasSetTextAction()).assertTextContains(TEST_OTHER_THEME_NAME)
        assertSelection(expectedSelection = TextRange(start = 0, end = TEST_OTHER_THEME_NAME.length))
    }

    private fun assertSelection(expectedSelection: TextRange) = assertEquals(
        expectedSelection,
        composeRule.onNode(hasSetTextAction()).fetchSemanticsNode().config[SemanticsProperties.TextSelectionRange]
    )

    private fun setDialogContent(inputNameState: MutableState<String>) = restorationTester.setContent {
        NameDialog(initialName = inputNameState.value, title = "Rename", confirmLabel = "Done", onConfirm = {}, onDismiss = {})
    }
}
