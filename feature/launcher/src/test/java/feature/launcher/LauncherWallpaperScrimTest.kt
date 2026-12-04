package feature.launcher

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toPixelMap
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.junit4.ComposeContentTestRule
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onRoot
import core.data.launchables.model.LaunchableGroup
import core.data.testing.TEST_SDK
import core.ui.composables.rowTestBackgroundColor
import core.ui.testing.hasPixelMatching
import core.ui.testing.isCloseTo
import core.ui.testing.testFirstApp
import kotlinx.coroutines.flow.MutableStateFlow
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

private const val INPUT_SCRIM_ALPHA: Float = 0.5f
private val EXPECTED_DIMMED_BACKGROUND: Color = Color(red = 0.5f, green = 0f, blue = 0f)

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [TEST_SDK])
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class LauncherWallpaperScrimTest {
    @get:Rule
    val composeRule: ComposeContentTestRule = createComposeRule()

    @Test
    fun `dims the App List and Search at the resolved alpha and leaves Home undimmed`() {
        val inputUiState: MutableStateFlow<LauncherUiState> = MutableStateFlow(createHomeState(favorites = emptyList()))
        composeRule.setLauncherContent(
            viewModel = createLauncherViewModelMock(inputUiState = inputUiState),
            wallpaperScrimAlpha = INPUT_SCRIM_ALPHA
        )
        composeRule.waitForIdle()
        assertRootBackground(expected = rowTestBackgroundColor)

        composeRule.runOnIdle {
            inputUiState.value = createAppListBrowsingState(
                groups = listOf(LaunchableGroup.InitialGroup(label = "A", items = listOf(testFirstApp)))
            )
        }
        composeRule.waitForIdle()
        assertRootBackground(expected = EXPECTED_DIMMED_BACKGROUND)

        composeRule.runOnIdle { inputUiState.value = createSearchState() }
        composeRule.waitForIdle()
        assertRootBackground(expected = EXPECTED_DIMMED_BACKGROUND)

        composeRule.runOnIdle { inputUiState.value = createHomeState(favorites = emptyList()) }
        composeRule.waitForIdle()
        assertRootBackground(expected = rowTestBackgroundColor)
    }

    @Test
    fun `keeps the Search content undimmed above the Wallpaper scrim`() {
        val inputUiState: MutableStateFlow<LauncherUiState> = MutableStateFlow(createSearchState())
        composeRule.setLauncherContent(
            viewModel = createLauncherViewModelMock(inputUiState = inputUiState),
            wallpaperScrimAlpha = INPUT_SCRIM_ALPHA
        )
        composeRule.waitForIdle()

        assertRootBackground(expected = EXPECTED_DIMMED_BACKGROUND)
        assertTrue(
            composeRule.onNode(hasSetTextAction())
                .hasPixelMatching { pixel -> pixel.red > 0.8f && pixel.green > 0.8f && pixel.blue > 0.8f }
        )
    }

    @Test
    fun `draws no scrim at a none Dim level`() {
        val inputUiState: MutableStateFlow<LauncherUiState> = MutableStateFlow(createAppListBrowsingState())
        composeRule.setLauncherContent(
            viewModel = createLauncherViewModelMock(inputUiState = inputUiState),
            wallpaperScrimAlpha = 0f
        )
        composeRule.waitForIdle()

        assertRootBackground(expected = rowTestBackgroundColor)
    }

    private fun assertRootBackground(expected: Color) {
        val actualBackground: Color = composeRule.onRoot().captureToImage().toPixelMap().let { pixels ->
            pixels[pixels.width - 2, pixels.height - 2]
        }

        assertTrue("Expected $expected but the root drew $actualBackground", actualBackground.isCloseTo(other = expected))
    }
}
