package core.ui.gestures

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.items
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.click
import androidx.compose.ui.test.doubleClick
import androidx.compose.ui.test.junit4.ComposeContentTestRule
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.longClick
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.unit.dp
import core.data.testing.TEST_SDK
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

private const val ITEM_TEST_TAG: String = "item"
private const val SCROLLABLE_ITEM_COUNT: Int = 100

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [TEST_SDK])
class EmptyAreaGesturesTest {
    @get:Rule
    val composeRule: ComposeContentTestRule = createComposeRule()

    @Test
    fun `runs the double tap of the empty area`() {
        var actualDoubleTapCount: Int = 0
        setEmptyArea(actions = EmptyAreaActions(onDoubleTap = { actualDoubleTapCount++ }))

        composeRule.onNodeWithTag(EMPTY_AREA_TEST_TAG).performTouchInput { doubleClick() }

        assertEquals(1, actualDoubleTapCount)
    }

    @Test
    fun `ignores a single tap of the empty area`() {
        var actualDoubleTapCount: Int = 0
        setEmptyArea(actions = EmptyAreaActions(onDoubleTap = { actualDoubleTapCount++ }))

        composeRule.onNodeWithTag(EMPTY_AREA_TEST_TAG).performTouchInput { click() }

        assertEquals(0, actualDoubleTapCount)
    }

    @Test
    fun `still runs a long press of the empty area`() {
        var actualLongPressCount: Int = 0
        setEmptyArea(actions = EmptyAreaActions(onDoubleTap = {}, onLongPress = { actualLongPressCount++ }))

        composeRule.onNodeWithTag(EMPTY_AREA_TEST_TAG).performTouchInput { longClick() }

        assertEquals(1, actualLongPressCount)
    }

    @Test
    fun `ignores a double tap on an item that takes the touch`() {
        var actualDoubleTapCount: Int = 0
        setEmptyArea(
            actions = EmptyAreaActions(onDoubleTap = { actualDoubleTapCount++ }),
            content = {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .testTag(ITEM_TEST_TAG)
                        .clickable {}
                )
            }
        )

        composeRule.onNodeWithTag(ITEM_TEST_TAG).performTouchInput { doubleClick() }

        assertEquals(0, actualDoubleTapCount)
    }

    @Test
    fun `ignores a double tap when the touch becomes a scroll`() {
        var actualDoubleTapCount: Int = 0
        val inputListState: LazyListState = LazyListState()
        setEmptyArea(
            actions = EmptyAreaActions(onDoubleTap = { actualDoubleTapCount++ }),
            content = {
                LazyColumn(state = inputListState) {
                    items(SCROLLABLE_ITEM_COUNT) {
                        Box(modifier = Modifier.fillMaxWidth().height(48.dp))
                    }
                }
            }
        )

        composeRule.onNodeWithTag(EMPTY_AREA_TEST_TAG).performTouchInput {
            down(center)
            up()
            down(center)
            moveBy(delta = Offset(x = 0f, y = -200f))
            up()
        }

        assertEquals(0, actualDoubleTapCount)
        assertTrue(inputListState.firstVisibleItemIndex > 0 || inputListState.firstVisibleItemScrollOffset > 0)
    }

    @Test
    fun `ignores a double tap while the double tap is disabled`() {
        var actualDoubleTapCount: Int = 0
        setEmptyArea(
            actions = EmptyAreaActions(
                onDoubleTap = { actualDoubleTapCount++ },
                isDoubleTapArmed = false
            )
        )

        composeRule.onNodeWithTag(EMPTY_AREA_TEST_TAG).performTouchInput { doubleClick() }

        assertEquals(0, actualDoubleTapCount)
    }

    @Test
    fun `keeps the double tap while the long press is disabled`() {
        var actualDoubleTapCount: Int = 0
        setEmptyArea(
            actions = EmptyAreaActions(onDoubleTap = { actualDoubleTapCount++ }),
            enabled = false
        )

        composeRule.onNodeWithTag(EMPTY_AREA_TEST_TAG).performTouchInput { doubleClick() }

        assertEquals(1, actualDoubleTapCount)
    }

    @Test
    fun `ignores a double tap on content that claims the touches`() {
        var actualDoubleTapCount: Int = 0
        setEmptyArea(
            actions = EmptyAreaActions(onDoubleTap = { actualDoubleTapCount++ }),
            content = {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .testTag(ITEM_TEST_TAG)
                        .claimsEmptyAreaTouches()
                )
            }
        )

        composeRule.onNodeWithTag(ITEM_TEST_TAG).performTouchInput { doubleClick() }

        assertEquals(0, actualDoubleTapCount)
    }

    @Test
    fun `runs a long press that becomes available`() {
        var inputActions: EmptyAreaActions by mutableStateOf(EmptyAreaActions(onDoubleTap = {}))
        var actualLongPressCount: Int = 0
        setEmptyArea(actions = { inputActions })
        composeRule.waitForIdle()

        composeRule.runOnIdle {
            inputActions = inputActions.copy(onLongPress = { actualLongPressCount++ })
        }
        composeRule.onNodeWithTag(EMPTY_AREA_TEST_TAG).performTouchInput { longClick() }

        assertEquals(1, actualLongPressCount)
    }

    private fun setEmptyArea(actions: EmptyAreaActions, enabled: Boolean = true, content: @Composable BoxScope.() -> Unit = {}) =
        setEmptyArea(
            actions = { actions },
            enabled = enabled,
            content = content
        )

    private fun setEmptyArea(actions: () -> EmptyAreaActions, enabled: Boolean = true, content: @Composable BoxScope.() -> Unit = {}) {
        composeRule.setContent {
            EmptyAreaTestContent(
                actions = actions(),
                modifier = Modifier.fillMaxSize(),
                enabled = enabled,
                content = content
            )
        }
    }
}
