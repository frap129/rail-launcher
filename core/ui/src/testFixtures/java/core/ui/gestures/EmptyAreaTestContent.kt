package core.ui.gestures

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag

/** The test tag [EmptyAreaTestContent] carries, for tests that touch the empty area itself. */
const val EMPTY_AREA_TEST_TAG: String = "emptyArea"

/** Composes [content] inside an empty area with [actions], sized by [modifier]. */
@Composable
fun EmptyAreaTestContent(
    actions: EmptyAreaActions,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    content: @Composable BoxScope.() -> Unit
) {
    Box(
        modifier = modifier
            .testTag(EMPTY_AREA_TEST_TAG)
            .emptyAreaGestures(actions = actions, enabled = enabled),
        content = content
    )
}
