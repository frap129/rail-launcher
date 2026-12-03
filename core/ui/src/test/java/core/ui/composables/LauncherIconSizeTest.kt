package core.ui.composables

import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.junit4.ComposeContentTestRule
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.height
import androidx.compose.ui.unit.width
import compose.icons.FontAwesomeIcons
import compose.icons.fontawesomeicons.Solid
import compose.icons.fontawesomeicons.solid.Lock
import core.data.appearance.IconSize
import core.data.launchables.model.Launchable
import core.data.testing.TEST_SDK
import core.data.testing.createApp
import core.ui.R
import core.ui.testing.createResolvedAppearance
import core.ui.theme.LaunchableIconMetrics
import core.ui.theme.LocalResolvedAppearance
import core.ui.theme.resolveLaunchableIconMetrics
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

private const val BOUNDS_TOLERANCE_DP: Float = 0.5f

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [TEST_SDK])
class LauncherIconSizeTest {
    @get:Rule
    val composeRule: ComposeContentTestRule = createComposeRule()

    private val inputLaunchable: Launchable = createApp(name = "Alpha", packageName = "com.example.alpha")

    @Test
    fun `follows the resolved Icon size on a launcher row live`() {
        val inputMetrics: MutableState<LaunchableIconMetrics> =
            mutableStateOf(LaunchableIconMetrics(slot = 48.dp, padding = 7.5.dp))
        composeRule.setContent {
            RowTestContent {
                CompositionLocalProvider(LocalResolvedAppearance provides createResolvedAppearance(iconMetrics = inputMetrics.value)) {
                    LauncherItemTestContent(item = inputLaunchable, isRowFocusEnabled = false)
                }
            }
        }

        assertLauncherRow(slot = 48.dp, padding = 7.5.dp, artwork = 33.dp)

        inputMetrics.value = LaunchableIconMetrics(slot = 96.dp, padding = 15.dp)
        composeRule.waitForIdle()

        assertLauncherRow(slot = 96.dp, padding = 15.dp, artwork = 66.dp)
    }

    @Test
    fun `aligns a launcher action row with a Launchable row at a non-default Icon size`() {
        val inputMetrics: LaunchableIconMetrics = setContentWithIconSize(iconSize = IconSize.EXTRA_LARGE) {
            LauncherActionRowTestContent()
            LauncherItemTestContent(item = inputLaunchable, isRowFocusEnabled = false)
        }

        val actualActionRowBounds = composeRule.onNodeWithTag(LAUNCHER_ACTION_ROW_TEST_TAG).getUnclippedBoundsInRoot()
        val actualLauncherRowBounds = composeRule.onNodeWithTag(LAUNCHER_ROW_TEST_TAG).getUnclippedBoundsInRoot()

        assertEquals(inputMetrics.slot, actualActionRowBounds.height)
        assertEquals(actualLauncherRowBounds.height, actualActionRowBounds.height)
        assertEquals(labelLeft(inputLaunchable.name), labelLeft(getString(R.string.lock_private_space)))
    }

    @Test
    fun `aligns the Private Space row with a Launchable row at a non-default Icon size`() {
        val inputMetrics: LaunchableIconMetrics = setContentWithIconSize(iconSize = IconSize.EXTRA_LARGE) {
            PrivateSpaceRowTestContent(isLocked = true)
            LauncherItemTestContent(item = inputLaunchable, isRowFocusEnabled = false)
        }

        val actualPrivateSpaceBounds = composeRule.onNodeWithTag(PRIVATE_SPACE_ROW_TEST_TAG).getUnclippedBoundsInRoot()
        val actualLauncherRowBounds = composeRule.onNodeWithTag(LAUNCHER_ROW_TEST_TAG).getUnclippedBoundsInRoot()
        val actualGlyphBounds = composeRule
            .onNodeWithTag(PRIVATE_SPACE_GLYPH_TEST_TAG, useUnmergedTree = true)
            .getUnclippedBoundsInRoot()

        assertEquals(inputMetrics.slot, actualPrivateSpaceBounds.height)
        assertEquals(actualLauncherRowBounds.height, actualPrivateSpaceBounds.height)
        assertEquals(labelLeft(inputLaunchable.name), labelLeft(getString(R.string.private_space)))
        assertEquals(48.dp, actualGlyphBounds.width)
    }

    @Test
    fun `draws the Private Space glyph at 32dp at the default Icon size`() {
        setContentWithIconSize(iconSize = IconSize.DEFAULT) {
            PrivateSpaceRowTestContent(isLocked = true)
        }

        val actualGlyphBounds = composeRule
            .onNodeWithTag(PRIVATE_SPACE_GLYPH_TEST_TAG, useUnmergedTree = true)
            .getUnclippedBoundsInRoot()

        assertEquals(32.dp, actualGlyphBounds.width)
    }

    @Test
    fun `follows a non-default Icon size on a sheet title above a sheet action row`() {
        val inputMetrics: LaunchableIconMetrics = setContentWithIconSize(iconSize = IconSize.EXTRA_LARGE) {
            SheetTitle(launchable = inputLaunchable)
            SheetActionRow(
                imageVector = FontAwesomeIcons.Solid.Lock,
                label = getString(R.string.lock_private_space),
                onClick = {}
            )
        }

        composeRule.assertSheetTitleMatchesFirstRow(
            titleContent = composeRule.onNodeWithTag(SHEET_TITLE_ICON_TEST_TAG, useUnmergedTree = true)
        )
        val actualTitleIconBounds = composeRule
            .onNodeWithTag(SHEET_TITLE_ICON_TEST_TAG, useUnmergedTree = true)
            .getUnclippedBoundsInRoot()

        assertEquals(inputMetrics.artwork, actualTitleIconBounds.width)
        assertEquals(sheetRowContentInset + inputMetrics.slot, labelLeft(inputLaunchable.name))
    }

    private fun assertLauncherRow(slot: Dp, padding: Dp, artwork: Dp) {
        val actualRowBounds = composeRule.onNodeWithTag(LAUNCHER_ROW_TEST_TAG).getUnclippedBoundsInRoot()
        val actualIconBounds = composeRule
            .onNodeWithContentDescription(inputLaunchable.accessibilityName, useUnmergedTree = true)
            .getUnclippedBoundsInRoot()

        assertEquals(slot.value, actualRowBounds.height.value, BOUNDS_TOLERANCE_DP)
        assertEquals(artwork.value, actualIconBounds.width.value, BOUNDS_TOLERANCE_DP)
        assertEquals(padding.value, (actualIconBounds.left - actualRowBounds.left).value, BOUNDS_TOLERANCE_DP)
    }

    private fun labelLeft(label: String): Dp = composeRule
        .onAllNodesWithText(label, useUnmergedTree = true)
        .onFirst()
        .getUnclippedBoundsInRoot()
        .left

    private fun setContentWithIconSize(iconSize: IconSize, content: @Composable () -> Unit): LaunchableIconMetrics {
        val inputMetrics: LaunchableIconMetrics = resolveLaunchableIconMetrics(iconSize = iconSize)
        composeRule.setContent {
            RowTestContent {
                CompositionLocalProvider(LocalResolvedAppearance provides createResolvedAppearance(iconMetrics = inputMetrics)) {
                    content()
                }
            }
        }
        return inputMetrics
    }
}
