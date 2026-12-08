package core.ui.composables

import android.content.Intent
import androidx.activity.ComponentActivity
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.AndroidComposeTestRule
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.test.ext.junit.rules.ActivityScenarioRule
import core.data.testing.TEST_LOCK_SCREEN_SERVICE_COMPONENT
import core.data.testing.TEST_SDK
import core.ui.R
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

private enum class DialogEvent { CONFIRMED, DISMISSED }

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [TEST_SDK])
class DoubleTapToSleepDialogTest {
    @get:Rule
    val composeRule: AndroidComposeTestRule<ActivityScenarioRule<ComponentActivity>, ComponentActivity> =
        createAndroidComposeRule()

    @Test
    fun `shows the disclosure, confirms and opens Rail's accessibility entry when confirmed`() {
        val actualEvents: MutableList<DialogEvent> = mutableListOf()
        var actualIntentStartedBeforeConfirm: Boolean = false
        setDialogContent(
            onConfirm = {
                actualIntentStartedBeforeConfirm = shadowOf(composeRule.activity).peekNextStartedActivity() != null
                actualEvents.add(DialogEvent.CONFIRMED)
            },
            onDismiss = { actualEvents.add(DialogEvent.DISMISSED) }
        )
        composeRule.onNodeWithText(getString(R.string.screen_lock_service_description)).assertIsDisplayed()

        composeRule.onNodeWithText(getString(R.string.open_settings)).performClick()

        assertEquals(listOf(DialogEvent.CONFIRMED), actualEvents)
        assertFalse(actualIntentStartedBeforeConfirm)
        val actualIntent: Intent? = shadowOf(composeRule.activity).nextStartedActivity
        assertEquals("android.settings.ACCESSIBILITY_DETAILS_SETTINGS", actualIntent?.action)
        assertEquals(
            TEST_LOCK_SCREEN_SERVICE_COMPONENT.flattenToString(),
            actualIntent?.getStringExtra(Intent.EXTRA_COMPONENT_NAME)
        )
    }

    @Test
    fun `dismisses without confirming or opening settings when the disclosure is dismissed`() {
        val actualEvents: MutableList<DialogEvent> = mutableListOf()
        setDialogContent(
            onConfirm = { actualEvents.add(DialogEvent.CONFIRMED) },
            onDismiss = { actualEvents.add(DialogEvent.DISMISSED) }
        )

        composeRule.onNodeWithText(getString(R.string.not_now)).performClick()

        assertEquals(listOf(DialogEvent.DISMISSED), actualEvents)
        assertNull(shadowOf(composeRule.activity).nextStartedActivity)
    }

    private fun setDialogContent(onConfirm: () -> Unit, onDismiss: () -> Unit) {
        composeRule.setContent {
            DoubleTapToSleepDialog(
                serviceComponent = TEST_LOCK_SCREEN_SERVICE_COMPONENT,
                onConfirm = onConfirm,
                onDismiss = onDismiss
            )
        }
    }
}
