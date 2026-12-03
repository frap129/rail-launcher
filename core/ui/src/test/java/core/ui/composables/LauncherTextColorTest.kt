package core.ui.composables

import androidx.compose.material3.Typography
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toPixelMap
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.junit4.ComposeContentTestRule
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import core.data.appearance.TextColor
import core.data.testing.TEST_SDK
import core.ui.theme.LocalResolvedAppearance
import core.ui.theme.ProvideLauncherTextColor
import core.ui.theme.ResolvedAppearance
import kotlin.math.abs
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

private val LAUNCHER_TEXT_TEST_COLOR: Color = Color.Magenta
private const val COLOR_TOLERANCE: Float = 0.05f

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

        assertFalse(composeRule.rowHasPixel(LAUNCHER_TEXT_TEST_COLOR))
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

        assertTrue(composeRule.rowHasPixel(LAUNCHER_TEXT_TEST_COLOR))
    }

    private fun setSheetRowContent(content: @Composable () -> Unit) {
        composeRule.setContent {
            RowTestContent(content = content)
        }
    }

    private fun testAppearance(): ResolvedAppearance = ResolvedAppearance(
        colorScheme = lightColorScheme(),
        typography = Typography(),
        decorativeTypography = Typography(),
        textColor = TextColor.WHITE,
        launcherTextColor = LAUNCHER_TEXT_TEST_COLOR
    )

    private fun ComposeContentTestRule.rowHasPixel(color: Color): Boolean {
        val pixels = onNodeWithTag(LAUNCHER_ACTION_ROW_TEST_TAG).captureToImage().toPixelMap()
        for (x in 0 until pixels.width) {
            for (y in 0 until pixels.height) {
                if (pixels[x, y].isCloseTo(color)) {
                    return true
                }
            }
        }
        return false
    }

    private fun Color.isCloseTo(other: Color): Boolean = abs(red - other.red) <= COLOR_TOLERANCE &&
        abs(green - other.green) <= COLOR_TOLERANCE &&
        abs(blue - other.blue) <= COLOR_TOLERANCE
}
