package core.ui.widgets

import android.content.Context
import android.view.MotionEvent
import android.view.View
import androidx.activity.ComponentActivity
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.doubleClick
import androidx.compose.ui.test.junit4.AndroidComposeTestRule
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performTouchInput
import androidx.test.ext.junit.rules.ActivityScenarioRule
import core.data.testing.TEST_SDK
import core.ui.gestures.EMPTY_AREA_TEST_TAG
import core.ui.gestures.EmptyAreaActions
import core.ui.gestures.EmptyAreaTestContent
import io.mockk.every
import io.mockk.mockk
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

private const val WIDGET_ID: Long = 1L

/** A hosted view that takes no touch, like a static App Widget. */
private class RecordingView(context: Context) : View(context) {
    val handledActions: MutableList<Int> = mutableListOf()

    override fun onTouchEvent(event: MotionEvent): Boolean {
        handledActions += event.actionMasked
        return false
    }
}

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [TEST_SDK])
class AppWidgetContentTest {
    @get:Rule
    val composeRule: AndroidComposeTestRule<ActivityScenarioRule<ComponentActivity>, ComponentActivity> =
        createAndroidComposeRule()

    @Test
    fun `a double tap on a non-interactive App Widget never reaches the empty area`() {
        var actualDoubleTapCount: Int = 0
        val inputHostView: RailAppWidgetHostView = RailAppWidgetHostView(composeRule.activity)
        val inputView: RecordingView = RecordingView(composeRule.activity)
        inputHostView.addView(inputView)
        val mockCache: IAppWidgetViewCache = mockk(relaxed = true) {
            every { getOrCreate(any()) } returns inputHostView
            every { takeForAttach(any()) } returns inputHostView
        }
        composeRule.setContent {
            EmptyAreaTestContent(
                actions = EmptyAreaActions(onDoubleTap = { actualDoubleTapCount++ }),
                modifier = Modifier.fillMaxSize()
            ) {
                AppWidgetContent(
                    widget = createAppWidgetModel(id = WIDGET_ID),
                    heightDp = null,
                    onLongPress = {},
                    onUnpause = {},
                    onBind = {},
                    modifier = Modifier.fillMaxSize(),
                    cache = mockCache
                )
            }
        }

        composeRule.onNodeWithTag(EMPTY_AREA_TEST_TAG).performTouchInput { doubleClick() }

        assertEquals(0, actualDoubleTapCount)
        assertTrue(inputView.handledActions.isNotEmpty())
    }
}
