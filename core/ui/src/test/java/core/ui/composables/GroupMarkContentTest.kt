package core.ui.composables

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.AccessibilityAction
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsNode
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.junit4.ComposeContentTestRule
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onAllNodesWithContentDescription
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import core.data.appearance.TextSize
import core.data.launchables.model.LaunchableGroup
import core.data.testing.TEST_SDK
import core.ui.GroupMark
import core.ui.composables.scrollrail.RailMetrics
import core.ui.composables.scrollrail.RailScrubState
import core.ui.composables.scrollrail.SCROLL_RAIL_TEST_TAG
import core.ui.composables.scrollrail.ScrollRail
import core.ui.composables.scrollrail.railScrubInput
import core.ui.composables.scrollrail.rememberRailScrubState
import core.ui.testing.createResolvedAppearance
import core.ui.theme.LocalResolvedAppearance
import core.ui.theme.ResolvedAppearance
import core.ui.theme.withTextSize
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [TEST_SDK])
class GroupMarkContentTest {
    @get:Rule
    val composeRule: ComposeContentTestRule = createComposeRule()

    @Test
    fun `draws the shield in the App List Private Space header`() {
        composeRule.setContent {
            CompositionLocalProvider(LocalResolvedAppearance provides createResolvedAppearance()) {
                LaunchableGroupHeader(group = LaunchableGroup.PrivateSpace.Locked)
            }
        }

        assertPrivateSpaceShield()
    }

    @Test
    fun `draws the shield on the Rail at rest and in the scrub bubble`() {
        composeRule.setContent {
            CompositionLocalProvider(LocalResolvedAppearance provides createResolvedAppearance()) {
                val items: List<GroupMark> = listOf(GroupMark.PrivateSpaceShield)
                val state: RailScrubState = rememberRailScrubState(
                    items = items,
                    onScroll = {},
                    onScrollEnded = {},
                    onWheelScroll = {},
                    onPointerExit = {},
                    railHaptics = true,
                    onDoubleTap = {},
                    isArmed = false
                )
                ScrollRail(
                    state = state,
                    items = items,
                    modifier = Modifier.railScrubInput(state = state)
                )
            }
        }

        assertPrivateSpaceShield()
        composeRule.onNodeWithTag(SCROLL_RAIL_TEST_TAG).performTouchInput { down(center) }
        composeRule.onAllNodesWithContentDescription("Private Space").assertCountEquals(2)
    }

    @Test
    fun `scales the Rail marks and bubble with the Text size`() {
        var actualMetrics: RailMetrics? = null
        val inputTypography: Typography = Typography().withTextSize(TextSize(130))
        composeRule.setContent {
            MaterialTheme(typography = inputTypography) {
                CompositionLocalProvider(
                    LocalResolvedAppearance provides createResolvedAppearance(
                        typography = inputTypography,
                        decorativeTypography = inputTypography
                    )
                ) {
                    val items: List<GroupMark> = listOf(GroupMark.Label("A"))
                    val state: RailScrubState = rememberRailScrubState(
                        items = items,
                        onScroll = {},
                        onScrollEnded = {},
                        onWheelScroll = {},
                        onPointerExit = {},
                        railHaptics = true,
                        onDoubleTap = {},
                        isArmed = false
                    )
                    actualMetrics = state.metrics
                    ScrollRail(state = state, items = items)
                }
            }
        }

        composeRule.runOnIdle {
            val actualRailMetrics: RailMetrics = requireNotNull(actualMetrics)
            assertEquals(20.8f, actualRailMetrics.markTextStyle.fontSize.value, 0.001f)
            assertEquals(36.4f, actualRailMetrics.bubbleTextStyle.fontSize.value, 0.001f)
            assertEquals(26f, actualRailMetrics.markHeight.value, 0.001f)
            assertEquals(54.6f, actualRailMetrics.highlightSize.value, 0.001f)
        }
    }

    /** Pins the rendered style of the Rail's marks and bubble: the decorative family, weights, tight mark line height and the bubble line height at the bubble size. */
    @Test
    fun `draws the Rail marks and bubble in the decorative style with tight marks and a bubble-height bubble line height`() {
        var actualMetrics: RailMetrics? = null
        val inputAppearance: ResolvedAppearance = createResolvedAppearance(
            decorativeTypography = Typography(
                titleMedium = TextStyle(
                    fontSize = 22.sp,
                    fontWeight = FontWeight.Bold,
                    lineHeight = 40.sp,
                    fontFamily = FontFamily.Monospace
                ),
                headlineMedium = TextStyle(
                    fontSize = 44.sp,
                    fontWeight = FontWeight.Black,
                    lineHeight = 60.sp,
                    fontFamily = FontFamily.Monospace
                )
            )
        )
        composeRule.setContent {
            CompositionLocalProvider(LocalResolvedAppearance provides inputAppearance) {
                val items: List<GroupMark> = listOf(GroupMark.Label("A"))
                val state: RailScrubState = rememberRailScrubState(
                    items = items,
                    onScroll = {},
                    onScrollEnded = {},
                    onWheelScroll = {},
                    onPointerExit = {},
                    railHaptics = true,
                    onDoubleTap = {},
                    isArmed = false
                )
                actualMetrics = state.metrics
                ScrollRail(
                    state = state,
                    items = items,
                    modifier = Modifier.railScrubInput(state = state)
                )
            }
        }

        composeRule.runOnIdle {
            val actualRailMetrics: RailMetrics = requireNotNull(actualMetrics)
            assertEquals(22f, actualRailMetrics.markTextStyle.fontSize.value, 0.001f)
            assertEquals(44f, actualRailMetrics.bubbleTextStyle.fontSize.value, 0.001f)
        }

        composeRule.onNodeWithTag(SCROLL_RAIL_TEST_TAG).performTouchInput { down(center) }
        composeRule.waitForIdle()

        val actualStyles: List<TextStyle> = composeRule.onAllNodesWithText("A", useUnmergedTree = true)
            .fetchSemanticsNodes()
            .mapNotNull { node -> node.textStyle() }
        val actualStylesByFontSize: Map<TextUnit, List<TextStyle>> = actualStyles.groupBy { style -> style.fontSize }
        assertEquals(setOf(22.sp, 44.sp), actualStylesByFontSize.keys)
        actualStyles.forEach { actualStyle ->
            assertEquals(FontFamily.Monospace, actualStyle.fontFamily)
        }
        val actualBubbleStyles: List<TextStyle> = actualStylesByFontSize.getValue(44.sp)
        assertEquals(1, actualBubbleStyles.size)
        assertEquals(FontWeight.Black, actualBubbleStyles.single().fontWeight)
        assertEquals(66.sp, actualBubbleStyles.single().lineHeight)
        actualStylesByFontSize.getValue(22.sp).forEach { actualMarkStyle ->
            assertEquals(FontWeight.Bold, actualMarkStyle.fontWeight)
            assertEquals(actualMarkStyle.fontSize, actualMarkStyle.lineHeight)
        }
    }

    @Test
    fun `fits the Rail marks and their text to a height that cannot hold the Text size`() {
        val inputTypography: Typography = Typography().withTextSize(TextSize(130))
        val actualMetrics: RailMetrics = railMetrics(typography = inputTypography, maxRailHeight = 725.dp)

        assertEquals(25f, actualMetrics.markHeight.value, 0.001f)
        assertEquals(20f, actualMetrics.markTextStyle.fontSize.value, 0.001f)
        assertEquals(36.4f, actualMetrics.bubbleTextStyle.fontSize.value, 0.001f)
    }

    @Test
    fun `keeps the Rail marks at the Text size when the height fits them`() {
        val inputTypography: Typography = Typography().withTextSize(TextSize.DEFAULT)
        val actualMetrics: RailMetrics = railMetrics(typography = inputTypography, maxRailHeight = 725.dp)

        assertEquals(20f, actualMetrics.markHeight.value, 0.001f)
        assertEquals(16f, actualMetrics.markTextStyle.fontSize.value, 0.001f)
        assertEquals(28f, actualMetrics.bubbleTextStyle.fontSize.value, 0.001f)
    }

    /** The metrics the Rail measures for [RAIL_MARKS] in a [maxRailHeight] tall Rail drawn in [typography]. */
    private fun railMetrics(typography: Typography, maxRailHeight: Dp): RailMetrics {
        var actualMetrics: RailMetrics? = null
        composeRule.setContent {
            MaterialTheme(typography = typography) {
                CompositionLocalProvider(
                    LocalResolvedAppearance provides createResolvedAppearance(
                        typography = typography,
                        decorativeTypography = typography
                    )
                ) {
                    val actualState: RailScrubState = rememberRailScrubState(
                        items = RAIL_MARKS,
                        onScroll = {},
                        onScrollEnded = {},
                        onWheelScroll = {},
                        onPointerExit = {},
                        railHaptics = true,
                        onDoubleTap = {},
                        isArmed = false,
                        maxRailHeight = maxRailHeight
                    )
                    actualMetrics = actualState.metrics
                    ScrollRail(state = actualState, items = RAIL_MARKS)
                }
            }
        }
        composeRule.waitForIdle()
        return requireNotNull(actualMetrics)
    }

    private fun SemanticsNode.textStyle(): TextStyle? {
        val actualTextLayoutResultAction: AccessibilityAction<(MutableList<TextLayoutResult>) -> Boolean> =
            config.getOrNull(SemanticsActions.GetTextLayoutResult) ?: return null
        val actualTextLayoutResults: MutableList<TextLayoutResult> = mutableListOf()
        actualTextLayoutResultAction.action?.invoke(actualTextLayoutResults)
        return actualTextLayoutResults.firstOrNull()?.layoutInput?.style
    }

    private fun assertPrivateSpaceShield() {
        composeRule.onNodeWithContentDescription("Private Space").assertExists()
        composeRule.onNodeWithText(LaunchableGroup.PrivateSpace.LABEL).assertDoesNotExist()
    }

    private companion object {
        const val RAIL_MARK_COUNT: Int = 29
        val RAIL_MARKS: List<GroupMark> = List(RAIL_MARK_COUNT) { index -> GroupMark.Label(text = index.toString()) }
    }
}
