package core.ui.widgets

import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.test.click
import androidx.compose.ui.test.doubleClick
import androidx.compose.ui.test.junit4.ComposeContentTestRule
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.longClick
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import core.data.media.MediaCommand
import core.data.prefs.RailSide
import core.data.testing.TEST_SDK
import core.data.testing.createMediaSessionSnapshot
import core.ui.gestures.EMPTY_AREA_TEST_TAG
import core.ui.gestures.EmptyAreaActions
import core.ui.gestures.EmptyAreaTestContent
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

private const val MEDIA_TITLE: String = "Song"
private val SLOT_SPACER_HEIGHT: Dp = 96.dp
private const val EDGE_INSET_PX: Float = 4f
private const val GAP_BEYOND_TITLE_PX: Float = 100f

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [TEST_SDK])
class MediaPlayerTest {
    @get:Rule
    val composeRule: ComposeContentTestRule = createComposeRule()

    @Test
    fun `a double tap on the Media Player never reaches the empty area`() {
        // Arrange
        var actualDoubleTapCount: Int = 0
        var actualOpenCount: Int = 0
        setMediaPlayerInEmptyArea(
            actions = MediaPlayerActions(
                onOpen = { actualOpenCount++ },
                onLongPress = {},
                onCommand = {}
            ),
            emptyAreaActions = EmptyAreaActions(onDoubleTap = { actualDoubleTapCount++ })
        )

        // Act
        composeRule.onNodeWithText(MEDIA_TITLE).performTouchInput { doubleClick() }

        // Assert
        assertEquals(0, actualDoubleTapCount)
        assertEquals(2, actualOpenCount)
    }

    @Test
    fun `a double tap on a non-clickable part of the Media Player never reaches the empty area`() {
        // Arrange
        var actualDoubleTapCount: Int = 0
        setMediaPlayerInEmptyArea(
            actions = MediaPlayerActions(
                onOpen = {},
                onLongPress = {},
                onCommand = {}
            ),
            emptyAreaActions = EmptyAreaActions(onDoubleTap = { actualDoubleTapCount++ })
        )
        composeRule.waitForIdle()
        val inputEmptyAreaBounds: Rect =
            composeRule.onNodeWithTag(EMPTY_AREA_TEST_TAG).fetchSemanticsNode().boundsInRoot
        val inputTitleBounds: Rect =
            composeRule.onNodeWithText(MEDIA_TITLE).fetchSemanticsNode().boundsInRoot
        val inputGapPosition: Offset = Offset(
            x = inputTitleBounds.right - inputEmptyAreaBounds.left + GAP_BEYOND_TITLE_PX,
            y = inputTitleBounds.center.y - inputEmptyAreaBounds.top
        )

        // Act
        composeRule.onNodeWithTag(EMPTY_AREA_TEST_TAG).performTouchInput { doubleClick(position = inputGapPosition) }

        // Assert
        assertEquals(0, actualDoubleTapCount)
    }

    @Test
    fun `a double tap on the spacer above the Media Player never reaches the empty area`() {
        // Arrange
        var actualDoubleTapCount: Int = 0
        setMediaPlayerInEmptyArea(
            actions = MediaPlayerActions(
                onOpen = {},
                onLongPress = {},
                onCommand = {}
            ),
            emptyAreaActions = EmptyAreaActions(onDoubleTap = { actualDoubleTapCount++ }),
            topSpacing = SLOT_SPACER_HEIGHT
        )
        composeRule.waitForIdle()
        val inputEmptyAreaBounds: Rect =
            composeRule.onNodeWithTag(EMPTY_AREA_TEST_TAG).fetchSemanticsNode().boundsInRoot
        val inputSpacerPosition: Offset = Offset(
            x = (inputEmptyAreaBounds.right - inputEmptyAreaBounds.left) / 2f,
            y = EDGE_INSET_PX
        )

        // Act
        composeRule.onNodeWithTag(EMPTY_AREA_TEST_TAG).performTouchInput { doubleClick(position = inputSpacerPosition) }

        // Assert
        assertEquals(0, actualDoubleTapCount)
    }

    @Test
    fun `keeps the Media Player single tap and long press inside the empty area`() {
        // Arrange
        var actualOpenCount: Int = 0
        var actualLongPressCount: Int = 0
        var actualEmptyAreaLongPressCount: Int = 0
        setMediaPlayerInEmptyArea(
            actions = MediaPlayerActions(
                onOpen = { actualOpenCount++ },
                onLongPress = { actualLongPressCount++ },
                onCommand = {}
            ),
            emptyAreaActions = EmptyAreaActions(
                onDoubleTap = {},
                onLongPress = { actualEmptyAreaLongPressCount++ }
            )
        )

        // Act
        composeRule.onNodeWithText(MEDIA_TITLE).performTouchInput { click() }
        composeRule.onNodeWithText(MEDIA_TITLE).performTouchInput { longClick() }

        // Assert
        assertEquals(1, actualOpenCount)
        assertEquals(1, actualLongPressCount)
        assertEquals(0, actualEmptyAreaLongPressCount)
    }

    private fun setMediaPlayerInEmptyArea(
        actions: MediaPlayerActions,
        emptyAreaActions: EmptyAreaActions,
        topSpacing: Dp = 0.dp,
        bottomSpacing: Dp = 0.dp
    ) {
        val inputState: MediaPlayerUiState.Visible = MediaPlayerUiState.Visible(
            session = createMediaSessionSnapshot(
                title = MEDIA_TITLE,
                artist = null,
                actions = setOf(MediaCommand.Pause)
            ),
            showArtwork = false
        )
        val inputUi: WidgetAreaUi = WidgetAreaUi(
            state = WidgetAreaState(
                isLoaded = true,
                layout = WidgetAreaLayout.Uncapped,
                listState = LazyListState()
            ),
            resize = null,
            editDraft = null,
            mediaPlayer = inputState,
            scrollToPlaceId = null,
            actions = widgetAreaActions().copy(
                onMediaPlayerOpen = actions.onOpen,
                onMediaPlayerLongPress = actions.onLongPress,
                onMediaCommand = actions.onCommand
            )
        )
        composeRule.setContent {
            EmptyAreaTestContent(actions = emptyAreaActions, modifier = Modifier.fillMaxWidth()) {
                MediaPlayerSlot(
                    ui = inputUi,
                    topSpacing = topSpacing,
                    bottomSpacing = bottomSpacing,
                    railSide = RailSide.DEFAULT
                )
            }
        }
    }
}
