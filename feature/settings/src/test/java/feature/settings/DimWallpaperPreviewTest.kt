package feature.settings

import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toPixelMap
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.junit4.ComposeContentTestRule
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import core.data.appearance.DimLevel
import core.data.testing.TEST_SDK
import core.ui.R as CoreUiR
import core.ui.composables.getString
import core.ui.settings.DIM_WALLPAPER_PREVIEW_TEST_TAG
import core.ui.settings.DimWallpaperPreview
import core.ui.testing.createResolvedAppearance
import core.ui.testing.hasPixelMatching
import core.ui.theme.LocalResolvedAppearance
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

private const val ALPHA_TOLERANCE: Float = 0.02f

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [TEST_SDK])
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class DimWallpaperPreviewTest {
    @get:Rule
    val composeRule: ComposeContentTestRule = createComposeRule()

    @Test
    fun `shows the scrim over the Settings surface at the Dim level and keeps the label`() {
        val inputDimLevel: MutableState<DimLevel> = mutableStateOf(DimLevel.DEFAULT)
        composeRule.setContent {
            CompositionLocalProvider(LocalResolvedAppearance provides createResolvedAppearance(launcherTextColor = Color.Black)) {
                SettingsBackground {
                    DimWallpaperPreview(dimLevel = inputDimLevel.value, modifier = Modifier.fillMaxSize())
                }
            }
        }
        composeRule.waitForIdle()
        composeRule.onNodeWithText(getString(CoreUiR.string.dim_wallpaper_preview)).assertDoesNotExist()
        val actualUndimmed: Color = rootPixel()
        assertLabelIsDrawn()

        composeRule.runOnIdle { inputDimLevel.value = DimLevel(60) }
        composeRule.waitForIdle()
        val actualDimmed: Color = rootPixel()

        assertEquals(0f, actualUndimmed.alpha, ALPHA_TOLERANCE)
        assertEquals(0.6f, actualDimmed.alpha, ALPHA_TOLERANCE)
        assertEquals(0f, actualDimmed.red, ALPHA_TOLERANCE)
        assertEquals(0f, actualDimmed.green, ALPHA_TOLERANCE)
        assertEquals(0f, actualDimmed.blue, ALPHA_TOLERANCE)
        assertLabelIsDrawn()
    }

    private fun assertLabelIsDrawn() {
        assertTrue(
            composeRule.onNodeWithTag(DIM_WALLPAPER_PREVIEW_TEST_TAG)
                .hasPixelMatching { pixel -> pixel.alpha == 1f && pixel.red < 0.5f && pixel.green < 0.5f }
        )
    }

    private fun rootPixel(): Color = composeRule.onRoot().captureToImage().toPixelMap().let { pixels ->
        pixels[pixels.width - 8, pixels.height / 4]
    }
}
