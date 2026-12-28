package core.ui.themes

import android.app.WallpaperColors
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color as AndroidColor
import android.graphics.Paint
import android.provider.Settings
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PixelMap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.toPixelMap
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.platform.WindowInfo
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.SemanticsNodeInteraction
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasNoClickAction
import androidx.compose.ui.test.hasScrollAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.ComposeContentTestRule
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontListFontFamily
import androidx.compose.ui.text.font.ResourceFont
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.DpRect
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.unit.width
import core.data.appearance.AccentColorPalette
import core.data.appearance.DimLevel
import core.data.appearance.FontId
import core.data.appearance.IAppearanceSettingsRepository
import core.data.appearance.IconSize
import core.data.appearance.TextColor
import core.data.appearance.TextSize
import core.data.appearance.ThemeMode
import core.data.fonts.IImportedFontStore
import core.data.launchables.model.Launchable
import core.data.prefs.BatteryVisibility
import core.data.prefs.ClockStyle
import core.data.prefs.DateFormatPreset
import core.data.prefs.HeaderAlignment
import core.data.prefs.HeaderSize
import core.data.prefs.TimeFormat
import core.data.testing.TEST_SDK
import core.data.testing.createImportedFontStoreMock
import core.data.themes.IThemePreviewSource
import core.data.themes.ThemePreviewContent
import core.data.themes.ThemeSnapshot
import core.ui.R
import core.ui.testing.BOUNDS_TOLERANCE_DP
import core.ui.testing.KoinRule
import core.ui.testing.UI_WAIT_TIMEOUT_MILLIS
import core.ui.testing.assertTextColor
import core.ui.testing.createResolvedAppearance
import core.ui.testing.createThrowingAppearanceSettingsRepository
import core.ui.testing.hasPixelCloseTo
import core.ui.testing.hasPixelMatching
import core.ui.testing.isCloseTo
import core.ui.testing.textStyle
import core.ui.theme.LocalResolvedAppearance
import core.ui.theme.ResolvedAppearance
import core.ui.theme.resolveLaunchableIconMetrics
import core.ui.widgets.HeaderFormatter
import io.mockk.every
import io.mockk.mockk
import java.io.File
import kotlin.math.roundToInt
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.emptyFlow
import kotlinx.coroutines.flow.flowOf
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.koin.dsl.module
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

private const val TEST_PREVIEW_DESCRIPTION: String = "Preview of Work"
private const val DARK_PIXEL_MAX_CHANNEL: Float = 0.2f
private const val LIGHT_PIXEL_MIN_CHANNEL: Float = 0.8f
private const val SYSTEM_TIME_24_HOUR: String = "24"
private const val SYSTEM_TIME_12_HOUR: String = "12"
private const val TIME_24_HOUR_TEXT: String = "14:05"
private const val TIME_12_HOUR_TEXT: String = "2:05"
private const val EXPECTED_EXTRA_LARGE_ARTWORK_DP: Float = 66f
private const val EXPECTED_ICON_VERTICAL_OFFSET_DP: Float = 10f
private const val EXPECTED_ROW_HEIGHT_DP: Float = 64f
private const val EXPECTED_ACCENT_COLOR_ARGB: Int = 0xFF3F51B5.toInt()
private const val EXPECTED_130_PERCENT_FONT_SIZE: Float = 20.8f
private const val EXPECTED_130_PERCENT_LINE_HEIGHT: Float = 31.2f
private val EXPECTED_SPACE_GROTESK_RESOURCES: List<Int> = listOf(
    R.font.space_grotesk_regular,
    R.font.space_grotesk_medium,
    R.font.space_grotesk_semibold,
    R.font.space_grotesk_bold,
    R.font.space_grotesk_bold
)
private val EXPECTED_HEADER_END_INSET: Dp = 80.dp
private val EXPECTED_SAMPLE_LABEL_START_INSET: Dp = 96.dp
private val SHORT_PREVIEW_WIDTH: Dp = 320.dp
private val SHORT_PREVIEW_HEIGHT: Dp = 120.dp

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [TEST_SDK])
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class ThemePreviewTest {
    @get:Rule
    val composeRule: ComposeContentTestRule = createComposeRule()

    private val inputSampleApps: List<Launchable> = createThemePreviewSampleApps()
    private val inputSampleApp: Launchable = inputSampleApps[0]
    private val inputSecondSampleApp: Launchable = inputSampleApps[1]

    @get:Rule
    val koinRule: KoinRule = KoinRule(
        listOf(module { single<IAppearanceSettingsRepository> { createThrowingAppearanceSettingsRepository() } })
    )

    @After
    fun resetSystemTimeFormat() {
        setSystemTimeFormat(SYSTEM_TIME_12_HOUR)
    }

    @Test
    fun `draws the Header layout from the snapshot when the live appearance differs`() {
        val inputSnapshot: ThemeSnapshot = ThemeSnapshot(
            clockStyle = ClockStyle.WEEKDAY,
            timeFormat = TimeFormat.H24,
            dateVisible = false,
            batteryVisibility = BatteryVisibility.NEVER
        )
        setPreview(snapshot = inputSnapshot, liveAppearance = createResolvedAppearance(launcherTextColor = Color.Black))

        assertTrue(hasUnmergedText("Tuesday"))
        assertTrue(hasUnmergedText(TIME_24_HOUR_TEXT))
        assertTrue(!hasUnmergedText("80%"))
    }

    @Test
    fun `draws the snapshot date format and sample battery instead of the live ones`() {
        val inputSnapshot: ThemeSnapshot = ThemeSnapshot(
            clockVisible = false,
            dateVisible = true,
            dateFormat = DateFormatPreset.DAY_AND_MONTH,
            batteryVisibility = BatteryVisibility.ALWAYS
        )
        setPreview(snapshot = inputSnapshot)

        assertTrue(hasUnmergedText("October 20"))
        assertTrue(hasUnmergedText("80%"))
        assertTrue(!hasUnmergedText(TIME_24_HOUR_TEXT))
    }

    @Test
    fun `draws the snapshot time format and Show AM-PM`() {
        val inputSnapshot: ThemeSnapshot = ThemeSnapshot(
            clockStyle = ClockStyle.CLASSIC,
            timeFormat = TimeFormat.H12,
            showAmPm = true,
            dateVisible = false
        )
        setPreview(snapshot = inputSnapshot)

        assertTrue(hasUnmergedText(TIME_12_HOUR_TEXT, substring = true))
        assertTrue(hasUnmergedText("PM", substring = true))
    }

    @Test
    fun `hides AM-PM when Show AM-PM is off`() {
        val inputSnapshot: ThemeSnapshot = ThemeSnapshot(
            clockStyle = ClockStyle.CLASSIC,
            timeFormat = TimeFormat.H12,
            showAmPm = false,
            dateVisible = false
        )
        setPreview(snapshot = inputSnapshot)

        assertTrue(hasUnmergedText(TIME_12_HOUR_TEXT, substring = true))
        assertTrue(!hasUnmergedText("PM", substring = true))
    }

    @Test
    fun `follows the device 24-hour setting for the System time format`() {
        setSystemTimeFormat(SYSTEM_TIME_24_HOUR)
        val inputSnapshot: ThemeSnapshot = ThemeSnapshot(
            clockStyle = ClockStyle.CLASSIC,
            timeFormat = TimeFormat.SYSTEM,
            dateVisible = false
        )
        setPreview(snapshot = inputSnapshot)

        assertTrue(hasUnmergedText(TIME_24_HOUR_TEXT))
        assertTrue(!hasUnmergedText(TIME_12_HOUR_TEXT, substring = true))
    }

    @Test
    fun `follows the device 12-hour setting for the System time format`() {
        setSystemTimeFormat(SYSTEM_TIME_12_HOUR)
        val inputSnapshot: ThemeSnapshot = ThemeSnapshot(
            clockStyle = ClockStyle.CLASSIC,
            timeFormat = TimeFormat.SYSTEM,
            dateVisible = false
        )
        setPreview(snapshot = inputSnapshot)

        assertTrue(hasUnmergedText(TIME_12_HOUR_TEXT, substring = true))
        assertTrue(!hasUnmergedText(TIME_24_HOUR_TEXT))
    }

    @Test
    fun `updates the System time format when the device setting changes`() {
        setSystemTimeFormat(SYSTEM_TIME_12_HOUR)
        val inputSnapshotState: MutableState<ThemeSnapshot> = mutableStateOf(
            ThemeSnapshot(clockStyle = ClockStyle.CLASSIC, timeFormat = TimeFormat.SYSTEM, dateVisible = false)
        )
        setDynamicPreview(snapshotState = inputSnapshotState)
        waitForText(TIME_12_HOUR_TEXT)

        setSystemTimeFormat(SYSTEM_TIME_24_HOUR)
        composeRule.runOnIdle {
            inputSnapshotState.value = inputSnapshotState.value.copy(alignment = HeaderAlignment.END)
        }
        waitForText(TIME_24_HOUR_TEXT)

        assertTrue(hasUnmergedText(TIME_24_HOUR_TEXT))
    }

    @Test
    fun `draws the snapshot Header alignment`() {
        val inputSnapshotState: MutableState<ThemeSnapshot> = mutableStateOf(
            ThemeSnapshot(
                clockStyle = ClockStyle.CLASSIC,
                timeFormat = TimeFormat.H24,
                alignment = HeaderAlignment.START,
                dateVisible = false
            )
        )
        setDynamicPreview(snapshotState = inputSnapshotState)
        waitForText(TIME_24_HOUR_TEXT)
        val startTimeRight: Dp = textBounds(TIME_24_HOUR_TEXT).right

        composeRule.runOnIdle {
            inputSnapshotState.value = inputSnapshotState.value.copy(alignment = HeaderAlignment.END)
        }
        composeRule.waitUntil(timeoutMillis = UI_WAIT_TIMEOUT_MILLIS) {
            runCatching { textBounds(TIME_24_HOUR_TEXT).right > startTimeRight }.getOrDefault(false)
        }

        assertTrue(textBounds(TIME_24_HOUR_TEXT).right > startTimeRight)
    }

    @Test
    fun `draws the snapshot Header at the snapshot size`() {
        val inputSnapshotState: MutableState<ThemeSnapshot> = mutableStateOf(
            ThemeSnapshot(clockStyle = ClockStyle.CLASSIC, timeFormat = TimeFormat.H24, headerSize = HeaderSize.SMALL, dateVisible = false)
        )
        setDynamicPreview(snapshotState = inputSnapshotState)
        waitForText(TIME_24_HOUR_TEXT)
        val smallHeight: Dp = textHeight(TIME_24_HOUR_TEXT)

        composeRule.runOnIdle {
            inputSnapshotState.value = inputSnapshotState.value.copy(headerSize = HeaderSize.EXTRA_LARGE)
        }
        composeRule.waitUntil(timeoutMillis = UI_WAIT_TIMEOUT_MILLIS) {
            runCatching { textHeight(TIME_24_HOUR_TEXT) > smallHeight }.getOrDefault(false)
        }

        assertTrue(textHeight(TIME_24_HOUR_TEXT) > smallHeight)
    }

    @Test
    fun `draws the Header and rows at Home's padding for the sample RailSide`() {
        val inputSnapshot: ThemeSnapshot = ThemeSnapshot(
            clockStyle = ClockStyle.CLASSIC,
            timeFormat = TimeFormat.H24,
            alignment = HeaderAlignment.END,
            dateVisible = false
        )
        setPreview(snapshot = inputSnapshot, launchables = listOf(inputSampleApp, inputSecondSampleApp))
        val previewBounds: DpRect = composeRule.onNodeWithContentDescription(TEST_PREVIEW_DESCRIPTION).getUnclippedBoundsInRoot()
        val headerBottom: Dp = textBounds(TIME_24_HOUR_TEXT).bottom
        val firstIconTop: Dp = composeRule
            .onNodeWithContentDescription(inputSampleApp.accessibilityName, useUnmergedTree = true)
            .getUnclippedBoundsInRoot().top

        assertEquals(
            EXPECTED_HEADER_END_INSET.value,
            (previewBounds.right - textBounds(TIME_24_HOUR_TEXT).right).value,
            BOUNDS_TOLERANCE_DP
        )
        assertEquals(
            EXPECTED_SAMPLE_LABEL_START_INSET.value,
            (textBounds(inputSampleApp.name).left - previewBounds.left).value,
            BOUNDS_TOLERANCE_DP
        )
        assertEquals(EXPECTED_ICON_VERTICAL_OFFSET_DP, (firstIconTop - headerBottom).value, BOUNDS_TOLERANCE_DP)
        assertEquals(
            EXPECTED_ROW_HEIGHT_DP,
            (textBounds(inputSecondSampleApp.name).top - textBounds(inputSampleApp.name).top).value,
            BOUNDS_TOLERANCE_DP
        )
    }

    @Test
    fun `keeps the preview content at its natural size and clips overflow on a short height`() {
        val inputSnapshot: ThemeSnapshot = ThemeSnapshot(
            clockStyle = ClockStyle.CLASSIC,
            timeFormat = TimeFormat.H24,
            headerSize = HeaderSize.EXTRA_LARGE,
            textSize = TextSize(130),
            iconSize = IconSize.EXTRA_LARGE
        )
        val inputApps: List<Launchable> = createThemePreviewSampleApps()
        setPreview(
            snapshot = inputSnapshot,
            launchables = inputApps,
            modifier = Modifier.size(width = SHORT_PREVIEW_WIDTH, height = SHORT_PREVIEW_HEIGHT)
        )
        val previewBounds: DpRect = composeRule.onNodeWithContentDescription(TEST_PREVIEW_DESCRIPTION).getUnclippedBoundsInRoot()

        assertEquals(SHORT_PREVIEW_HEIGHT.value, (previewBounds.bottom - previewBounds.top).value, BOUNDS_TOLERANCE_DP)
        assertTrue(textBounds("Delta").bottom > previewBounds.bottom)
        val actualIconBounds: DpRect = composeRule
            .onNodeWithContentDescription(inputApps.first().accessibilityName, useUnmergedTree = true)
            .getUnclippedBoundsInRoot()
        val actualLastIconBounds: DpRect = composeRule
            .onNodeWithContentDescription(inputApps.last().accessibilityName, useUnmergedTree = true)
            .getUnclippedBoundsInRoot()
        assertEquals(EXPECTED_EXTRA_LARGE_ARTWORK_DP, actualIconBounds.width.value, BOUNDS_TOLERANCE_DP)
        assertEquals(EXPECTED_EXTRA_LARGE_ARTWORK_DP, (actualIconBounds.bottom - actualIconBounds.top).value, BOUNDS_TOLERANCE_DP)
        assertEquals(EXPECTED_EXTRA_LARGE_ARTWORK_DP, (actualLastIconBounds.bottom - actualLastIconBounds.top).value, BOUNDS_TOLERANCE_DP)
        composeRule.onAllNodes(hasClickAction(), useUnmergedTree = true).assertCountEquals(0)
        composeRule.onAllNodes(hasScrollAction(), useUnmergedTree = true).assertCountEquals(0)
    }

    @Test
    fun `draws the snapshot appearance instead of the live appearance`() {
        val inputSnapshot: ThemeSnapshot = ThemeSnapshot(
            themeMode = ThemeMode.LIGHT,
            accentColor = AccentColorPalette.indigo,
            textColor = TextColor.BLACK,
            textSize = TextSize(130),
            fontId = FontId.SPACE_GROTESK,
            iconSize = IconSize.EXTRA_LARGE
        )
        var actualAccentColorArgb: Int? = null
        val mockPreviewSource: IThemePreviewSource = object : IThemePreviewSource {
            override fun preview(
                snapshot: ThemeSnapshot,
                accentColorArgb: Int,
                previewFontFiles: Map<FontId, File>
            ): Flow<ThemePreviewContent> {
                actualAccentColorArgb = accentColorArgb
                return flowOf(ThemePreviewContent(snapshot = snapshot, launchables = listOf(inputSampleApp)))
            }
        }
        setPreview(
            snapshot = inputSnapshot,
            liveAppearance = createResolvedAppearance(
                colorScheme = darkColorScheme(primary = Color.Red, surface = Color.Black),
                typography = Typography().copy(
                    titleMedium = TextStyle(fontSize = 40.sp, lineHeight = 48.sp, fontFamily = FontFamily.Monospace)
                ),
                launcherTextColor = Color.White,
                iconMetrics = resolveLaunchableIconMetrics(iconSize = IconSize.SMALL)
            ),
            previewSource = mockPreviewSource
        )

        val previewNode: SemanticsNodeInteraction = composeRule.onNodeWithContentDescription(TEST_PREVIEW_DESCRIPTION)
        val cornerPixel: Color = previewNode.captureToImage().toPixelMap().let { pixels: PixelMap -> pixels[pixels.width - 2, 2] }
        assertTrue(
            cornerPixel.red > LIGHT_PIXEL_MIN_CHANNEL &&
                cornerPixel.green > LIGHT_PIXEL_MIN_CHANNEL &&
                cornerPixel.blue > LIGHT_PIXEL_MIN_CHANNEL
        )
        val labelNode = sampleLabelNode()
        assertTrue(
            labelNode.hasPixelMatching { pixel ->
                pixel.red < DARK_PIXEL_MAX_CHANNEL &&
                    pixel.green < DARK_PIXEL_MAX_CHANNEL &&
                    pixel.blue < DARK_PIXEL_MAX_CHANNEL
            }
        )
        val actualStyle: TextStyle? = labelNode.fetchSemanticsNode().textStyle()
        val expectedStyle: TextStyle = requireNotNull(actualStyle)
        assertEquals(Color.Black, expectedStyle.color)
        assertEquals(EXPECTED_130_PERCENT_FONT_SIZE, expectedStyle.fontSize.value, 0.001f)
        assertEquals(EXPECTED_130_PERCENT_LINE_HEIGHT, expectedStyle.lineHeight.value, 0.001f)
        val actualResourceFontIds: List<Int>? = (expectedStyle.fontFamily as? FontListFontFamily)?.fonts
            ?.filterIsInstance<ResourceFont>()
            ?.map { font -> font.resId }
        assertEquals(EXPECTED_SPACE_GROTESK_RESOURCES, actualResourceFontIds)
        assertEquals(EXPECTED_ACCENT_COLOR_ARGB, actualAccentColorArgb)
        val actualIconBounds: DpRect = composeRule
            .onNodeWithContentDescription(inputSampleApp.accessibilityName, useUnmergedTree = true)
            .getUnclippedBoundsInRoot()
        assertEquals(EXPECTED_EXTRA_LARGE_ARTWORK_DP, actualIconBounds.width.value, BOUNDS_TOLERANCE_DP)
    }

    @Test
    fun `draws the sample Launchables at the snapshot Text size`() {
        val inputSnapshotState: MutableState<ThemeSnapshot> = mutableStateOf(ThemeSnapshot(textSize = TextSize(85)))
        setDynamicPreview(snapshotState = inputSnapshotState)
        waitForText(inputSampleApp.name)
        val smallHeight: Dp = textHeight(inputSampleApp.name)

        composeRule.runOnIdle {
            inputSnapshotState.value = inputSnapshotState.value.copy(textSize = TextSize(130))
        }
        composeRule.waitUntil(timeoutMillis = UI_WAIT_TIMEOUT_MILLIS) {
            runCatching { textHeight(inputSampleApp.name) > smallHeight }.getOrDefault(false)
        }

        assertTrue(textHeight(inputSampleApp.name) > smallHeight)
    }

    @Test
    fun `draws the resolved snapshot and sample Launchables from the preview source`() {
        val requestedSnapshots: MutableList<ThemeSnapshot> = mutableListOf()
        val inputSnapshot: ThemeSnapshot = ThemeSnapshot(
            clockVisible = true,
            dateVisible = true,
            timeFormat = TimeFormat.H24,
            dateFormat = DateFormatPreset.FULL
        )
        val inputResolvedSnapshot: ThemeSnapshot = ThemeSnapshot(
            clockVisible = false,
            dateVisible = true,
            timeFormat = TimeFormat.H24,
            dateFormat = DateFormatPreset.DAY_AND_MONTH
        )
        val mockPreviewSource: IThemePreviewSource = FakeThemePreviewSource { requested ->
            requestedSnapshots += requested
            ThemePreviewContent(snapshot = inputResolvedSnapshot, launchables = listOf(inputSampleApp))
        }
        setPreview(snapshot = inputSnapshot, previewSource = mockPreviewSource)

        assertEquals(listOf(inputSnapshot), requestedSnapshots)
        assertTrue(hasUnmergedText(inputSampleApp.name))
        assertTrue(hasUnmergedText("October 20"))
        assertTrue(!hasUnmergedText(TIME_24_HOUR_TEXT))
    }

    @Test
    fun `draws the wallpaper behind the mock Home with its Dim level applied`() {
        val inputWallpaper: ThemeWallpaperPreview = createWallpaperPreview(bitmap = createBitmap(color = AndroidColor.WHITE))
        val inputSnapshot: ThemeSnapshot = ThemeSnapshot(
            textColor = TextColor.BLACK,
            dimLevel = DimLevel(50),
            clockVisible = false,
            dateVisible = false
        )
        setPreview(
            snapshot = inputSnapshot,
            wallpaperPreview = inputWallpaper,
            launchables = listOf(inputSampleApp)
        )

        val previewNode: SemanticsNodeInteraction = composeRule.onNodeWithContentDescription(TEST_PREVIEW_DESCRIPTION)
        val actualCorner: Color = previewNode.captureToImage().toPixelMap().let { pixels: PixelMap -> pixels[pixels.width - 2, 2] }
        assertTrue(
            actualCorner.red in 0.4f..0.6f &&
                actualCorner.green in 0.4f..0.6f &&
                actualCorner.blue in 0.4f..0.6f
        )
        sampleLabelNode().assertTextColor(expectedColor = Color.Black)
    }

    @Test
    fun `shows only the window-shaped crop in a preview box shorter than the screen`() {
        val inputWindowSize: IntSize = previewWindowSize()
        val inputWallpaper: Bitmap = createBandedWallpaper(
            width = inputWindowSize.width * 2,
            height = inputWindowSize.height
        )

        setWallpaperPreview(
            wallpaperPreview = createWallpaperPreview(bitmap = inputWallpaper),
            windowSize = inputWindowSize,
            modifier = Modifier.size(width = SHORT_PREVIEW_WIDTH, height = SHORT_PREVIEW_HEIGHT)
        )

        val previewNode: SemanticsNodeInteraction = composeRule.onNodeWithContentDescription(TEST_PREVIEW_DESCRIPTION)
        assertTrue(previewNode.hasPixelCloseTo(color = Color.Green))
        assertFalse(previewNode.hasPixelCloseTo(color = Color.Red))
        assertFalse(previewNode.hasPixelCloseTo(color = Color.Blue))
    }

    @Test
    fun `keeps the wallpaper horizontally centred in a preview box narrower than the window`() {
        val inputWindowSize: IntSize = previewWindowSize()
        val inputWallpaper: Bitmap = createBandedWallpaper(width = inputWindowSize.width, height = inputWindowSize.height)

        setWallpaperPreview(
            wallpaperPreview = createWallpaperPreview(bitmap = inputWallpaper),
            windowSize = inputWindowSize,
            modifier = Modifier.size(width = SHORT_PREVIEW_WIDTH / 2, height = SHORT_PREVIEW_HEIGHT)
        )

        val previewNode: SemanticsNodeInteraction = composeRule.onNodeWithContentDescription(TEST_PREVIEW_DESCRIPTION)
        assertTrue(previewNode.hasPixelCloseTo(color = Color.Green))
        assertFalse(previewNode.hasPixelCloseTo(color = Color.Red))
        assertFalse(previewNode.hasPixelCloseTo(color = Color.Blue))
    }

    @Test
    fun `fills a preview box larger than the window with the wallpaper`() {
        setWallpaperPreview(
            wallpaperPreview = createWallpaperPreview(bitmap = createBitmap(color = AndroidColor.RED)),
            windowSize = IntSize(width = 100, height = 100)
        )

        val previewNode: SemanticsNodeInteraction = composeRule.onNodeWithContentDescription(TEST_PREVIEW_DESCRIPTION)
        val actualCorner: Color = previewNode.captureToImage().toPixelMap().let { pixels: PixelMap ->
            pixels[pixels.width - 2, pixels.height - 2]
        }

        assertTrue(actualCorner.isCloseTo(other = Color.Red))
    }

    @Test
    fun `leaves the wallpaper undimmed at no Dim level and uses White Text colour`() {
        val inputWallpaper: ThemeWallpaperPreview = createWallpaperPreview(bitmap = createBitmap(color = AndroidColor.WHITE))
        val inputSnapshot: ThemeSnapshot = createUndimmedWallpaperSnapshot()
        setPreview(
            snapshot = inputSnapshot,
            wallpaperPreview = inputWallpaper,
            launchables = listOf(inputSampleApp)
        )

        val previewNode: SemanticsNodeInteraction = composeRule.onNodeWithContentDescription(TEST_PREVIEW_DESCRIPTION)
        val actualCorner: Color = previewNode.captureToImage().toPixelMap().let { pixels: PixelMap -> pixels[pixels.width - 2, 2] }
        assertTrue(actualCorner.red > LIGHT_PIXEL_MIN_CHANNEL)
        sampleLabelNode().assertTextColor(expectedColor = Color.White)
    }

    @Test
    fun `uses black Automatic Text colour over a light wallpaper`() {
        val inputWallpaper: ThemeWallpaperPreview = createWallpaperPreview(
            bitmap = createBitmap(color = AndroidColor.WHITE),
            wallpaperColorHints = WallpaperColors.HINT_SUPPORTS_DARK_TEXT
        )
        val inputSnapshot: ThemeSnapshot = ThemeSnapshot(
            textColor = TextColor.AUTOMATIC,
            dimLevel = DimLevel(0),
            clockVisible = false,
            dateVisible = false
        )
        setPreview(
            snapshot = inputSnapshot,
            wallpaperPreview = inputWallpaper,
            launchables = listOf(inputSampleApp)
        )

        sampleLabelNode().assertTextColor(expectedColor = Color.Black)
    }

    @Test
    fun `uses white Automatic Text colour over a dark wallpaper`() {
        val inputWallpaper: ThemeWallpaperPreview = createWallpaperPreview(
            bitmap = createBitmap(color = AndroidColor.BLACK),
            wallpaperColorHints = WallpaperColors.HINT_SUPPORTS_DARK_THEME
        )
        val inputSnapshot: ThemeSnapshot = ThemeSnapshot(
            textColor = TextColor.AUTOMATIC,
            dimLevel = DimLevel(0),
            clockVisible = false,
            dateVisible = false
        )
        setPreview(
            snapshot = inputSnapshot,
            wallpaperPreview = inputWallpaper,
            launchables = listOf(inputSampleApp)
        )

        sampleLabelNode().assertTextColor(expectedColor = Color.White)
    }

    @Test
    fun `draws a status bar time in the Text colour until the snapshot hides the status bar`() {
        val inputSnapshotState: MutableState<ThemeSnapshot> = mutableStateOf(
            ThemeSnapshot(textColor = TextColor.WHITE, clockVisible = false, dateVisible = false, hideStatusBar = false)
        )
        setDynamicPreview(snapshotState = inputSnapshotState)
        waitForText(TIME_12_HOUR_TEXT)
        val actualStatusBarTime: SemanticsNodeInteraction = composeRule.onNodeWithText(TIME_12_HOUR_TEXT, useUnmergedTree = true)
        actualStatusBarTime.assertTextColor(expectedColor = Color.White)
        assertTrue(textBounds(TIME_12_HOUR_TEXT).bottom <= textBounds(inputSampleApp.name).top)
        composeRule.onAllNodesWithText(TIME_12_HOUR_TEXT).assertCountEquals(0)

        composeRule.runOnIdle { inputSnapshotState.value = inputSnapshotState.value.copy(hideStatusBar = true) }
        composeRule.waitForIdle()

        assertTrue(hasUnmergedText(inputSampleApp.name))
        assertTrue(!hasUnmergedText(TIME_12_HOUR_TEXT))
    }

    @Test
    fun `describes the preview while it loads as one element`() {
        val mockLoadingPreviewSource: IThemePreviewSource = object : IThemePreviewSource {
            override fun preview(
                snapshot: ThemeSnapshot,
                accentColorArgb: Int,
                previewFontFiles: Map<FontId, File>
            ): Flow<ThemePreviewContent> = emptyFlow()
        }
        composeRule.setContent {
            TestThemePreview(snapshot = ThemeSnapshot(), previewSource = mockLoadingPreviewSource)
        }
        composeRule.waitForIdle()

        val previewNode: SemanticsNodeInteraction = composeRule.onNodeWithContentDescription(TEST_PREVIEW_DESCRIPTION)
        previewNode.assertIsDisplayed().assert(hasNoClickAction())
        composeRule.onAllNodes(hasContentDescription(TEST_PREVIEW_DESCRIPTION), useUnmergedTree = true).assertCountEquals(1)
        composeRule.onAllNodes(hasClickAction(), useUnmergedTree = true).assertCountEquals(0)
        composeRule.onAllNodesWithText(inputSampleApp.name, useUnmergedTree = true).assertCountEquals(0)
    }

    @Test
    fun `is one described semantics element with no clickable descendants`() {
        setPreview(snapshot = ThemeSnapshot())

        val previewNode: SemanticsNodeInteraction = composeRule.onNodeWithContentDescription(TEST_PREVIEW_DESCRIPTION)
        previewNode.assertIsDisplayed().assert(hasNoClickAction())
        composeRule.onAllNodes(hasClickAction()).assertCountEquals(0)
        composeRule.onAllNodes(hasClickAction(), useUnmergedTree = true).assertCountEquals(0)
        composeRule.onAllNodes(hasContentDescription(TEST_PREVIEW_DESCRIPTION), useUnmergedTree = true).assertCountEquals(1)
        composeRule.onAllNodesWithText(inputSampleApp.name).assertCountEquals(0)
    }

    private fun setSystemTimeFormat(value: String) {
        Settings.System.putString(RuntimeEnvironment.getApplication().contentResolver, Settings.System.TIME_12_24, value)
    }

    private fun setDynamicPreview(snapshotState: MutableState<ThemeSnapshot>) {
        val mockPreviewSource: IThemePreviewSource = FakeThemePreviewSource { snapshot ->
            ThemePreviewContent(snapshot = snapshot, launchables = listOf(inputSampleApp))
        }
        composeRule.setContent {
            TestThemePreview(snapshot = snapshotState.value, previewSource = mockPreviewSource)
        }
        waitForPreview()
    }

    private fun waitForText(text: String) {
        composeRule.waitUntil(timeoutMillis = UI_WAIT_TIMEOUT_MILLIS) {
            composeRule.onAllNodesWithText(text, useUnmergedTree = true).fetchSemanticsNodes().isNotEmpty()
        }
    }

    private fun sampleLabelNode() = composeRule.onNode(
        hasText(inputSampleApp.name) and SemanticsMatcher("Is the text fill rather than the outline") { node ->
            node.config.getOrNull(SemanticsProperties.InvisibleToUser) == null
        },
        useUnmergedTree = true
    )

    private fun textBounds(text: String): DpRect =
        composeRule.onAllNodesWithText(text, useUnmergedTree = true).onFirst().getUnclippedBoundsInRoot()

    private fun textHeight(text: String): Dp = textBounds(text).let { bounds -> bounds.bottom - bounds.top }

    private fun setPreview(
        snapshot: ThemeSnapshot,
        launchables: List<Launchable> = listOf(inputSampleApp),
        liveAppearance: ResolvedAppearance = createResolvedAppearance(),
        previewSource: IThemePreviewSource? = null,
        modifier: Modifier = Modifier.fillMaxSize(),
        wallpaperPreview: ThemeWallpaperPreview = ThemeWallpaperPreview.None
    ) {
        val mockSource: IThemePreviewSource = previewSource ?: FakeThemePreviewSource {
            ThemePreviewContent(snapshot = snapshot, launchables = launchables)
        }
        composeRule.setContent {
            TestThemePreview(
                snapshot = snapshot,
                previewSource = mockSource,
                modifier = modifier,
                liveAppearance = liveAppearance,
                wallpaperPreview = wallpaperPreview
            )
        }
        waitForPreview()
    }

    private fun createUndimmedWallpaperSnapshot(): ThemeSnapshot = ThemeSnapshot(
        textColor = TextColor.WHITE,
        dimLevel = DimLevel(0),
        clockVisible = false,
        dateVisible = false
    )

    private fun createWallpaperPreview(bitmap: Bitmap, wallpaperColorHints: Int? = null): ThemeWallpaperPreview =
        ThemeWallpaperPreview.Ready(bitmap = bitmap.asImageBitmap(), wallpaperColorHints = wallpaperColorHints)

    private fun setWallpaperPreview(
        wallpaperPreview: ThemeWallpaperPreview,
        windowSize: IntSize,
        modifier: Modifier = Modifier.fillMaxSize()
    ) {
        val inputSnapshot: ThemeSnapshot = createUndimmedWallpaperSnapshot()
        val mockWindowInfo: WindowInfo = mockk { every { containerSize } returns windowSize }
        val mockPreviewSource: IThemePreviewSource = FakeThemePreviewSource {
            ThemePreviewContent(snapshot = inputSnapshot, launchables = emptyList())
        }
        composeRule.setContent {
            CompositionLocalProvider(LocalWindowInfo provides mockWindowInfo) {
                TestThemePreview(
                    snapshot = inputSnapshot,
                    previewSource = mockPreviewSource,
                    modifier = modifier,
                    wallpaperPreview = wallpaperPreview
                )
            }
        }
        waitForPreview()
    }

    private fun previewWindowSize(): IntSize {
        val inputDensity: Float = RuntimeEnvironment.getApplication().resources.displayMetrics.density
        val inputWindowWidth: Int = (SHORT_PREVIEW_WIDTH.value * inputDensity).roundToInt()
        return IntSize(width = inputWindowWidth, height = inputWindowWidth * 2)
    }

    private fun createBandedWallpaper(width: Int, height: Int): Bitmap = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888).apply {
        val canvas: Canvas = Canvas(this)
        canvas.drawColor(AndroidColor.RED)
        val paint: Paint = Paint()
        paint.color = AndroidColor.GREEN
        canvas.drawRect(width / 8f, 0f, width * 7f / 8f, height / 2f, paint)
        paint.color = AndroidColor.BLUE
        canvas.drawRect(width / 8f, height / 2f, width * 7f / 8f, height.toFloat(), paint)
    }

    private fun createBitmap(color: Int): Bitmap = Bitmap.createBitmap(8, 8, Bitmap.Config.ARGB_8888).apply {
        eraseColor(color)
    }

    private fun waitForPreview() {
        composeRule.waitUntil(timeoutMillis = UI_WAIT_TIMEOUT_MILLIS) {
            composeRule.onAllNodes(hasText("", substring = true), useUnmergedTree = true).fetchSemanticsNodes().isNotEmpty()
        }
    }

    private fun hasUnmergedText(text: String, substring: Boolean = false): Boolean =
        composeRule.onAllNodesWithText(text, substring = substring, useUnmergedTree = true).fetchSemanticsNodes().isNotEmpty()
}

@Composable
private fun TestThemePreview(
    snapshot: ThemeSnapshot,
    previewSource: IThemePreviewSource,
    modifier: Modifier = Modifier.fillMaxSize(),
    liveAppearance: ResolvedAppearance = createResolvedAppearance(),
    wallpaperPreview: ThemeWallpaperPreview = ThemeWallpaperPreview.None
) {
    val headerFormatter: HeaderFormatter = remember { createThemePreviewHeaderFormatter() }
    val importedFontStore: IImportedFontStore = remember { createImportedFontStoreMock() }
    MaterialTheme(colorScheme = liveAppearance.colorScheme, typography = liveAppearance.typography) {
        CompositionLocalProvider(LocalResolvedAppearance provides liveAppearance) {
            ThemePreview(
                snapshot = snapshot,
                contentDescription = TEST_PREVIEW_DESCRIPTION,
                modifier = modifier,
                previewSource = previewSource,
                headerFormatter = headerFormatter,
                importedFontStore = importedFontStore,
                wallpaperPreview = wallpaperPreview
            )
        }
    }
}
