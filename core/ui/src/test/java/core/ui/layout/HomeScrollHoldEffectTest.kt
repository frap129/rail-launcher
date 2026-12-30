package core.ui.layout

import androidx.compose.foundation.MutatePriority
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.items
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipeDown
import androidx.compose.ui.test.swipeUp
import androidx.compose.ui.unit.DpRect
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import core.data.testing.TEST_SDK
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

private const val ITEM_COUNT: Int = 10
private const val ITEM_HEIGHT_DP: Int = 50
private const val LIST_WIDTH_DP: Int = 200
private const val LIST_HEIGHT_DP: Int = 300
private const val TAIL_START_HEIGHT_DP: Int = 50
private const val TAIL_GROWTH_DP: Int = 100
private const val FITTING_ITEM_COUNT: Int = 4
private const val SEMANTICS_SCROLL_PX: Float = 100f
private const val BOUNDS_TOLERANCE_DP: Float = 1f
private const val LIST_TEST_TAG: String = "holdList"
private const val LAST_ITEM_KEY: String = "tail"
private val ITEM_KEYS: List<String> = List(ITEM_COUNT) { index -> "item-$index" }

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [TEST_SDK])
class HomeScrollHoldEffectTest {
    @get:Rule
    val composeRule = createComposeRule()

    @Test
    fun `holds the end after leaving an editing surface when content grows`() {
        val fixture = setHoldContent()
        fixture.atEndEditedAndLeft()

        growTail(fixture)

        assertAtEnd(fixture.listState.value)
    }

    @Test
    fun `holds the end when the layout grew during editing without a scroll`() {
        val fixture = setHoldContent()

        fixture.atEndEditedAndLeft {
            growTail(fixture)
            assertTrue("Expected the layout to push Home off its end", fixture.listState.value.canScrollForward)
        }

        assertAtEnd(fixture.listState.value)
    }

    @Test
    fun `holds the end when content grows in the same frame editing starts`() {
        val fixture = setHoldContent()
        scrollToEnd(fixture)

        composeRule.runOnIdle {
            fixture.isEditingSurface.value = true
            fixture.tailHeightDp.value += TAIL_GROWTH_DP
        }
        composeRule.waitForIdle()
        assertTrue(fixture.listState.value.canScrollForward)

        leaveEditing(fixture)

        assertAtEnd(fixture.listState.value)
    }

    @Test
    fun `keeps holding after a layout change that arrives after the layout was idle`() {
        val fixture = setHoldContent()
        fixture.atEndEditedAndLeft()
        repeat(3) { composeRule.mainClock.advanceTimeByFrame() }
        composeRule.waitForIdle()

        growTail(fixture)
        repeat(3) { composeRule.mainClock.advanceTimeByFrame() }
        composeRule.waitForIdle()
        assertAtEnd(fixture.listState.value)

        growTail(fixture)
        assertAtEnd(fixture.listState.value)
    }

    @Test
    fun `does not hold when the list is not at its end on entry or leaving`() {
        val fixture = setHoldContent()
        val initialPosition: IntOffset = scrollPosition(fixture)
        assertTrue(fixture.listState.value.canScrollForward)
        enterEditing(fixture)
        leaveEditing(fixture)

        growTail(fixture)

        assertPosition(fixture, expectedPosition = initialPosition)
        assertTrue(fixture.listState.value.canScrollForward)
    }

    @Test
    fun `holds when the list is at its end on leaving but was not on entry`() {
        val fixture = setHoldContent()
        assertTrue(fixture.listState.value.canScrollForward)
        enterEditing(fixture)
        scrollToEndByGesture(fixture)
        assertAtEnd(fixture.listState.value)
        leaveEditing(fixture)

        growTail(fixture)

        assertAtEnd(fixture.listState.value)
    }

    @Test
    fun `does not hold when the user scrolls away while editing`() {
        val fixture = setHoldContent()
        fixture.atEndEditedAndLeft {
            scrollAway(fixture)
            assertTrue(fixture.listState.value.canScrollForward)
        }
        val scrolledPosition: IntOffset = scrollPosition(fixture)

        growTail(fixture)

        assertPosition(fixture, expectedPosition = scrolledPosition)
        assertTrue(fixture.listState.value.canScrollForward)
    }

    @Test
    fun `does not hold when an accessibility scroll leaves the end while editing`() {
        val fixture = setHoldContent()
        fixture.atEndEditedAndLeft {
            scrollAwayWithoutTouch()
            assertTrue(fixture.listState.value.canScrollForward)
        }
        val scrolledPosition: IntOffset = scrollPosition(fixture)

        growTail(fixture)

        assertPosition(fixture, expectedPosition = scrolledPosition)
        assertTrue(fixture.listState.value.canScrollForward)
    }

    @Test
    fun `holds the end when the resize itself scrolls the list`() {
        val fixture = setHoldContent { isResizing.value = true }

        fixture.atEndEditedAndLeft {
            scrollAwayWithoutTouch()
            assertTrue(fixture.listState.value.canScrollForward)
        }

        assertAtEnd(fixture.listState.value)
    }

    @Test
    fun `does not hold when the user drags away while resizing`() {
        val fixture = setHoldContent { isResizing.value = true }

        fixture.atEndEditedAndLeft { scrollAway(fixture) }

        assertTrue(fixture.listState.value.canScrollForward)
    }

    @Test
    fun `leaves a list that fit at its top when it outgrows the viewport while editing`() {
        val fixture = setHoldContent { itemCount.value = FITTING_ITEM_COUNT }
        assertFalse(fixture.listState.value.canScrollForward)

        enterEditing(fixture)
        composeRule.runOnIdle { fixture.itemCount.value = ITEM_COUNT }
        composeRule.waitForIdle()
        leaveEditing(fixture)

        assertPosition(fixture, expectedPosition = IntOffset.Zero)
        assertTrue(fixture.listState.value.canScrollForward)
    }

    @Test
    fun `leaves a list that fit at its top when it outgrows the viewport after leaving`() {
        val fixture = setHoldContent { itemCount.value = FITTING_ITEM_COUNT }
        enterEditing(fixture)
        leaveEditing(fixture)

        composeRule.runOnIdle { fixture.itemCount.value = ITEM_COUNT }
        composeRule.waitForIdle()

        assertPosition(fixture, expectedPosition = IntOffset.Zero)
        assertTrue(fixture.listState.value.canScrollForward)
    }

    @Test
    fun `ends the hold once its time is up`() {
        val fixture = setHoldContent()
        fixture.atEndEditedAndLeft()
        val heldPosition: IntOffset = scrollPosition(fixture)

        composeRule.mainClock.advanceTimeBy(HOME_SCROLL_HOLD_MILLIS)
        growTail(fixture)

        assertPosition(fixture, expectedPosition = heldPosition)
        assertTrue(fixture.listState.value.canScrollForward)
    }

    @Test
    fun `holds when the user drags away and back to the end while editing`() {
        val fixture = setHoldContent()
        fixture.atEndEditedAndLeft {
            scrollAway(fixture)
            scrollToEndByGesture(fixture)
            assertAtEnd(fixture.listState.value)
        }

        growTail(fixture)

        assertAtEnd(fixture.listState.value)
    }

    @Test
    fun `ends the hold when the user scrolls after leaving`() {
        val fixture = setHoldContent()
        fixture.atEndEditedAndLeft()
        scrollAway(fixture)
        val scrolledPosition: IntOffset = scrollPosition(fixture)
        assertTrue(fixture.listState.value.canScrollForward)

        growTail(fixture)

        assertPosition(fixture, expectedPosition = scrolledPosition)
    }

    @Test
    fun `ends the hold on a programmatic scroll to the top after leaving`() {
        val fixture = setHoldContent()
        fixture.atEndEditedAndLeft()
        composeRule.runOnIdle { fixture.listState.value.requestScrollToItem(index = 0) }
        composeRule.waitForIdle()
        val topPosition: IntOffset = scrollPosition(fixture)
        assertTrue(fixture.listState.value.canScrollForward)

        growTail(fixture)

        assertPosition(fixture, expectedPosition = topPosition)
    }

    @Test
    fun `holds the end when a second editing session starts and content grows in the same frame`() {
        val fixture = setHoldContent()
        fixture.atEndEditedAndLeft()

        composeRule.runOnIdle {
            fixture.isEditingSurface.value = true
            fixture.tailHeightDp.value += TAIL_GROWTH_DP
        }
        composeRule.waitForIdle()
        assertTrue(fixture.listState.value.canScrollForward)

        leaveEditing(fixture)

        assertAtEnd(fixture.listState.value)
    }

    @Test
    fun `ends the hold when another editing surface starts`() {
        val fixture = setHoldContent()
        fixture.atEndEditedAndLeft()
        enterEditing(fixture)

        growTail(fixture)

        assertTrue(fixture.listState.value.canScrollForward)
    }

    @Test
    fun `ends the hold when the button is turned off`() {
        val fixture = setHoldContent()
        fixture.atEndEditedAndLeft()
        composeRule.runOnIdle { fixture.isFloatingButtonOn.value = false }
        composeRule.waitForIdle()
        growTail(fixture)
        composeRule.runOnIdle { fixture.isFloatingButtonOn.value = true }
        composeRule.waitForIdle()

        assertTrue(fixture.listState.value.canScrollForward)
    }

    @Test
    fun `leaves Home alone when the button is off`() {
        val fixture = setHoldContent { isFloatingButtonOn.value = false }
        fixture.atEndEditedAndLeft()

        growTail(fixture)

        assertTrue(fixture.listState.value.canScrollForward)
    }

    @Test
    fun `ends the hold when the list state is replaced`() {
        val fixture = setHoldContent()
        fixture.atEndEditedAndLeft()
        composeRule.runOnIdle { fixture.listState.value = LazyListState() }
        composeRule.waitForIdle()
        composeRule.runOnIdle { fixture.listState.value = fixture.originalListState }
        composeRule.waitForIdle()

        growTail(fixture)

        assertTrue(fixture.listState.value.canScrollForward)
    }

    @Test
    fun `ends a cancelled hold but holds again in a later editing session`() {
        val fixture = setHoldContent()
        fixture.atEndEditedAndLeft()
        val releaseUserScroll: CompletableDeferred<Unit> = CompletableDeferred()
        val userScrollStarted: CompletableDeferred<Unit> = CompletableDeferred()
        val scope: CoroutineScope = CoroutineScope(Dispatchers.Main.immediate + Job())
        composeRule.runOnIdle {
            scope.launch {
                fixture.listState.value.scroll(MutatePriority.UserInput) {
                    userScrollStarted.complete(Unit)
                    releaseUserScroll.await()
                }
            }
        }
        composeRule.waitUntil(timeoutMillis = 5000L) { userScrollStarted.isCompleted }
        growTail(fixture)
        composeRule.runOnIdle { releaseUserScroll.complete(Unit) }
        composeRule.waitForIdle()
        assertTrue("Expected the cancelled hold to end", fixture.listState.value.canScrollForward)

        scrollToEnd(fixture)
        fixture.atEndEditedAndLeft()
        growTail(fixture)

        assertAtEnd(fixture.listState.value)
    }

    private fun setHoldContent(configure: HoldFixture.() -> Unit = {}): HoldFixture {
        val fixture = HoldFixture().apply(configure)
        composeRule.setContent {
            HomeScrollHoldEffect(
                listState = fixture.listState.value,
                isFloatingButtonOn = fixture.isFloatingButtonOn.value,
                isEditingSurface = fixture.isEditingSurface.value,
                isResizing = fixture.isResizing.value
            )
            LazyColumn(
                state = fixture.listState.value,
                modifier = Modifier
                    .size(width = LIST_WIDTH_DP.dp, height = LIST_HEIGHT_DP.dp)
                    .testTag(LIST_TEST_TAG)
            ) {
                items(items = ITEM_KEYS.take(fixture.itemCount.value), key = { key -> key }) { key ->
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(ITEM_HEIGHT_DP.dp)
                            .testTag(key)
                    )
                }
                item(key = LAST_ITEM_KEY) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(fixture.tailHeightDp.value.dp)
                            .testTag(LAST_ITEM_KEY)
                    )
                }
            }
        }
        composeRule.waitForIdle()
        return fixture
    }

    private fun HoldFixture.atEndEditedAndLeft(beforeLeave: () -> Unit = {}) {
        scrollToEnd(this)
        enterEditing(this)
        beforeLeave()
        leaveEditing(this)
    }

    private fun scrollToEnd(fixture: HoldFixture) {
        composeRule.runOnIdle {
            fixture.listState.value.requestScrollToItem(index = ITEM_COUNT)
        }
        composeRule.waitForIdle()
    }

    private fun scrollToEndByGesture(fixture: HoldFixture) {
        repeat(10) {
            if (!fixture.listState.value.canScrollForward) {
                return
            }
            composeRule.onNodeWithTag(LIST_TEST_TAG).performTouchInput { swipeUp() }
            composeRule.waitForIdle()
        }
        assertFalse(fixture.listState.value.canScrollForward)
    }

    private fun scrollAway(fixture: HoldFixture) {
        composeRule.onNodeWithTag(LIST_TEST_TAG).performTouchInput { swipeDown() }
        composeRule.waitForIdle()
    }

    private fun scrollAwayWithoutTouch() {
        composeRule.onNodeWithTag(LIST_TEST_TAG).performSemanticsAction(SemanticsActions.ScrollBy) { scrollBy ->
            scrollBy(0f, -SEMANTICS_SCROLL_PX)
        }
        composeRule.waitForIdle()
    }

    private fun enterEditing(fixture: HoldFixture) {
        composeRule.runOnIdle { fixture.isEditingSurface.value = true }
        composeRule.waitForIdle()
    }

    private fun leaveEditing(fixture: HoldFixture) {
        composeRule.runOnIdle { fixture.isEditingSurface.value = false }
        composeRule.waitForIdle()
    }

    private fun growTail(fixture: HoldFixture) {
        composeRule.runOnIdle { fixture.tailHeightDp.value += TAIL_GROWTH_DP }
        composeRule.waitForIdle()
    }

    private fun scrollPosition(fixture: HoldFixture): IntOffset {
        val state: LazyListState = fixture.listState.value
        return IntOffset(x = state.firstVisibleItemIndex, y = state.firstVisibleItemScrollOffset)
    }

    private fun assertPosition(fixture: HoldFixture, expectedPosition: IntOffset) {
        assertEquals(expectedPosition, scrollPosition(fixture))
    }

    private fun assertAtEnd(state: LazyListState) {
        composeRule.waitForIdle()
        assertFalse("Expected the list to be at its end", state.canScrollForward)
        val actualListBounds: DpRect = composeRule.onNodeWithTag(LIST_TEST_TAG).getUnclippedBoundsInRoot()
        val actualLastBounds: DpRect = composeRule.onNodeWithTag(LAST_ITEM_KEY).getUnclippedBoundsInRoot()
        assertEquals(
            actualListBounds.bottom.value.toDouble(),
            actualLastBounds.bottom.value.toDouble(),
            BOUNDS_TOLERANCE_DP.toDouble()
        )
    }
}

private class HoldFixture {
    val originalListState: LazyListState = LazyListState()
    val listState: MutableState<LazyListState> = mutableStateOf(originalListState)
    val isFloatingButtonOn: MutableState<Boolean> = mutableStateOf(true)
    val isEditingSurface: MutableState<Boolean> = mutableStateOf(false)
    val isResizing: MutableState<Boolean> = mutableStateOf(false)
    val itemCount: MutableState<Int> = mutableStateOf(ITEM_COUNT)
    val tailHeightDp: MutableState<Int> = mutableStateOf(TAIL_START_HEIGHT_DP)
}
