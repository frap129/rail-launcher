package core.ui.widgets

import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.click
import androidx.compose.ui.test.doubleClick
import androidx.compose.ui.test.junit4.ComposeContentTestRule
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.longClick
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.performTouchInput
import core.data.prefs.ClockStyle
import core.data.prefs.HeaderSettings
import core.data.testing.TEST_CLOCK_READING_INSTANT
import core.data.testing.TEST_SDK
import core.data.testing.createClockReading
import core.data.testing.createDatePatternSourceMock
import core.ui.gestures.EmptyAreaActions
import core.ui.gestures.EmptyAreaTestContent
import core.ui.gestures.claimsEmptyAreaTouches
import core.ui.testing.createResolvedAppearance
import core.ui.theme.LocalResolvedAppearance
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [TEST_SDK])
class HeaderContentTest {
    @get:Rule
    val composeRule: ComposeContentTestRule = createComposeRule()

    @Test
    fun `shows the weekday while the time is hidden`() {
        val inputModel: HeaderModel = HeaderFormatter(createDatePatternSourceMock()).format(
            id = 1L,
            reading = createClockReading(instant = TEST_CLOCK_READING_INSTANT),
            settings = HeaderSettings(clockStyle = ClockStyle.WEEKDAY, clockVisible = false)
        )

        composeRule.setContent {
            CompositionLocalProvider(LocalResolvedAppearance provides createResolvedAppearance()) {
                HeaderContent(model = inputModel, menuEnabled = false, onTapTarget = {}, onLongPress = {})
            }
        }

        composeRule.onNodeWithContentDescription("Tuesday").assertIsDisplayed()
    }

    @Test
    fun `keeps the Header single tap and long press inside the empty area`() {
        // Arrange
        val actualTapTargets: MutableList<HeaderTapTarget> = mutableListOf()
        var actualLongPressCount: Int = 0
        var actualEmptyAreaLongPressCount: Int = 0
        val inputModel: HeaderModel = createHeaderModel(
            id = 1L,
            timeText = HEADER_TIME_TEXT,
            tapTarget = HeaderTapTarget.SystemAlarms,
            clickLabel = core.ui.R.string.open_battery_usage
        )
        setHeaderInEmptyArea(
            model = inputModel,
            onTapTarget = { target -> actualTapTargets += target },
            onLongPress = { actualLongPressCount++ },
            actions = EmptyAreaActions(
                onDoubleTap = {},
                onLongPress = { actualEmptyAreaLongPressCount++ }
            )
        )

        // Act
        composeRule.onAllNodesWithText(HEADER_TIME_TEXT, useUnmergedTree = true).onFirst().performTouchInput { click() }
        composeRule.onAllNodesWithText(HEADER_TIME_TEXT, useUnmergedTree = true).onFirst().performTouchInput { longClick() }

        // Assert
        assertEquals(listOf(HeaderTapTarget.SystemAlarms), actualTapTargets)
        assertEquals(1, actualLongPressCount)
        assertEquals(0, actualEmptyAreaLongPressCount)
    }

    @Test
    fun `a double tap on the clickable Header time never reaches the empty area`() {
        // Arrange
        val actualTapTargets: MutableList<HeaderTapTarget> = mutableListOf()
        var actualDoubleTapCount: Int = 0
        val inputModel: HeaderModel = createHeaderModel(
            id = 1L,
            timeText = HEADER_TIME_TEXT,
            tapTarget = HeaderTapTarget.SystemAlarms,
            clickLabel = core.ui.R.string.open_battery_usage
        )
        setHeaderInEmptyArea(
            model = inputModel,
            onTapTarget = { target -> actualTapTargets += target },
            actions = EmptyAreaActions(onDoubleTap = { actualDoubleTapCount++ })
        )

        // Act
        composeRule.onAllNodesWithText(HEADER_TIME_TEXT, useUnmergedTree = true).onFirst().performTouchInput { doubleClick() }

        // Assert
        assertEquals(0, actualDoubleTapCount)
        assertEquals(listOf(HeaderTapTarget.SystemAlarms, HeaderTapTarget.SystemAlarms), actualTapTargets)
    }

    @Test
    fun `selects a clock style when its preview is tapped`() {
        // Arrange
        val actualSelectedStyles: MutableList<ClockStyle> = mutableListOf()
        val inputModel: HeaderModel = createHeaderModel(id = 1L, timeText = HEADER_TIME_TEXT)
        composeRule.setContent {
            CompositionLocalProvider(LocalResolvedAppearance provides createResolvedAppearance()) {
                HeaderClockStyleChooser(
                    selected = ClockStyle.BOLD,
                    previews = listOf(inputModel),
                    onSelect = { style -> actualSelectedStyles += style }
                )
            }
        }

        // Act
        composeRule.onAllNodesWithText(HEADER_TIME_TEXT, useUnmergedTree = true).onFirst().performTouchInput { click() }

        // Assert
        assertEquals(listOf(ClockStyle.CLASSIC), actualSelectedStyles)
    }

    private fun setHeaderInEmptyArea(
        model: HeaderModel,
        onTapTarget: (HeaderTapTarget) -> Unit = {},
        onLongPress: () -> Unit = {},
        actions: EmptyAreaActions
    ) {
        composeRule.setContent {
            CompositionLocalProvider(LocalResolvedAppearance provides createResolvedAppearance()) {
                EmptyAreaTestContent(actions = actions, modifier = Modifier.fillMaxWidth()) {
                    HeaderContent(
                        model = model,
                        menuEnabled = true,
                        onTapTarget = onTapTarget,
                        onLongPress = onLongPress,
                        modifier = Modifier.claimsEmptyAreaTouches()
                    )
                }
            }
        }
    }
}
