package core.ui.composables

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toPixelMap
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.junit4.ComposeContentTestRule
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onRoot
import core.data.testing.TEST_SDK
import core.ui.testing.isCloseTo
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [TEST_SDK])
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class WallpaperScrimTest {
    @get:Rule
    val composeRule: ComposeContentTestRule = createComposeRule()

    @Test
    fun `dims the wallpaper by the given alpha`() {
        setScrim(alpha = 0.4f)

        assertRootIsColor(expected = Color(0.6f, 0.6f, 0.6f))
    }

    @Test
    fun `leaves the wallpaper undimmed at no Dim level`() {
        setScrim(alpha = 0f)

        assertRootIsColor(expected = Color.White)
    }

    private fun setScrim(alpha: Float) {
        composeRule.setContent {
            Box(modifier = Modifier.fillMaxSize().background(Color.White)) {
                WallpaperScrim(alpha = alpha)
            }
        }
    }

    private fun assertRootIsColor(expected: Color) {
        val actualPixel: Color = composeRule.onRoot().captureToImage().toPixelMap().let { pixels ->
            pixels[pixels.width / 2, pixels.height / 2]
        }

        assertTrue("Expected $expected but the root drew $actualPixel", actualPixel.isCloseTo(other = expected))
    }
}
