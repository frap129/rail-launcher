package core.ui.composables

import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.test.junit4.ComposeContentTestRule
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import core.data.appearance.TextColor
import core.data.testing.TEST_SDK
import core.ui.testing.createResolvedAppearance
import core.ui.testing.hasPixelCloseTo
import core.ui.theme.LocalResolvedAppearance
import core.ui.theme.ProvideLauncherTextColor
import core.ui.theme.ResolvedAppearance
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

private val LAUNCHER_TEXT_TEST_COLOR: Color = Color.Magenta
private val DIMMED_LAUNCHER_TEXT_TEST_COLOR: Color = Color.Cyan

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [TEST_SDK])
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class LauncherTextColorTest {
    @get:Rule
    val composeRule: ComposeContentTestRule = createComposeRule()

    @Test
    fun `keeps sheet rows on the surface text colour`() {
        setSheetRowContent {
            CompositionLocalProvider(LocalResolvedAppearance provides testAppearance()) {
                LauncherActionRowTestContent()
            }
        }

        assertFalse(composeRule.rowDraws(LAUNCHER_TEXT_TEST_COLOR))
    }

    @Test
    fun `draws launcher text in the provided launcher text colour`() {
        setSheetRowContent {
            CompositionLocalProvider(LocalResolvedAppearance provides testAppearance()) {
                ProvideLauncherTextColor {
                    LauncherActionRowTestContent()
                }
            }
        }

        assertTrue(composeRule.rowDraws(LAUNCHER_TEXT_TEST_COLOR))
    }

    @Test
    fun `draws dimmed launcher text in the dimmed launcher text colour`() {
        setSheetRowContent {
            CompositionLocalProvider(LocalResolvedAppearance provides testAppearance()) {
                ProvideLauncherTextColor(isDimmed = true) {
                    LauncherActionRowTestContent()
                }
            }
        }

        assertTrue(composeRule.rowDraws(DIMMED_LAUNCHER_TEXT_TEST_COLOR))
        assertFalse(composeRule.rowDraws(LAUNCHER_TEXT_TEST_COLOR))
    }

    private fun setSheetRowContent(content: @Composable () -> Unit) {
        composeRule.setContent {
            RowTestContent(content = content)
        }
    }

    private fun testAppearance(): ResolvedAppearance = createResolvedAppearance(
        textColor = TextColor.WHITE,
        launcherTextColor = LAUNCHER_TEXT_TEST_COLOR,
        dimmedLauncherTextColor = DIMMED_LAUNCHER_TEXT_TEST_COLOR
    )

    private fun ComposeContentTestRule.rowDraws(color: Color): Boolean =
        onNodeWithTag(LAUNCHER_ACTION_ROW_TEST_TAG).hasPixelCloseTo(color = color)
}
