package core.ui.testing

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.AccessibilityAction
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsNode
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.SemanticsNodeInteraction
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.TextStyle
import org.junit.Assert.assertEquals

/** The TextStyle the node's Text layout resolved, when it exposes GetTextLayoutResult. */
fun SemanticsNode.textStyle(): TextStyle? {
    val action: AccessibilityAction<(MutableList<TextLayoutResult>) -> Boolean> =
        config.getOrNull(SemanticsActions.GetTextLayoutResult) ?: return null
    val results: MutableList<TextLayoutResult> = mutableListOf()
    action.action?.invoke(results)
    return results.firstOrNull()?.layoutInput?.style
}

/** Asserts the node's Text layout resolved to [expectedColor]. */
fun SemanticsNodeInteraction.assertTextColor(expectedColor: Color) {
    assertEquals(expectedColor, fetchSemanticsNode().textStyle()?.color)
}
