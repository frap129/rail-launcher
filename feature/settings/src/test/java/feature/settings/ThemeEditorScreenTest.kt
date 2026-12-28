package feature.settings

import androidx.activity.ComponentActivity
import androidx.activity.OnBackPressedCallback
import androidx.annotation.StringRes
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isDialog
import androidx.compose.ui.test.junit4.AndroidComposeTestRule
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithContentDescription
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.height
import androidx.test.ext.junit.rules.ActivityScenarioRule
import core.data.appearance.AccentColor
import core.data.appearance.DimLevel
import core.data.appearance.FontId
import core.data.appearance.IconSize
import core.data.appearance.TextColor
import core.data.appearance.TextSize
import core.data.appearance.ThemeMode
import core.data.fonts.IImportedFontStore
import core.data.icons.model.DotColor
import core.data.icons.model.IconPack
import core.data.icons.model.IconShape
import core.data.icons.model.IconStyle
import core.data.prefs.BatteryVisibility
import core.data.prefs.ClockStyle
import core.data.prefs.DateFormatPreset
import core.data.prefs.HeaderAlignment
import core.data.prefs.HeaderSize
import core.data.prefs.TimeFormat
import core.data.testing.MainDispatcherRule
import core.data.testing.TEST_ICON_PACK_PACKAGE
import core.data.testing.TEST_IMPORTED_FONT
import core.data.testing.TEST_SDK
import core.data.testing.TEST_THEME_NAME
import core.data.testing.TEST_WALLPAPER_DRAFT_NAME
import core.data.testing.createCustomIconPack
import core.data.testing.createImportedFontStoreMock
import core.data.testing.createThemeWallpaperStoreMock
import core.data.testing.createWallpaperImageFile
import core.data.themes.IThemeRepository
import core.data.themes.Theme
import core.data.themes.ThemeSnapshot
import core.data.themes.ThemeWallpaper
import core.data.themes.ThemeWallpaperChange
import core.data.wallpapers.IThemeWallpaperStore
import core.data.wallpapers.WallpaperImportFailure
import core.data.wallpapers.WallpaperImportResult
import core.ui.R as CoreUiR
import core.ui.composables.getString
import core.ui.testing.ActivityResultRegistryContent
import core.ui.testing.KoinRule
import core.ui.testing.RecordingActivityResultRegistry
import core.ui.testing.UI_WAIT_TIMEOUT_MILLIS
import core.ui.testing.assertTextColor
import core.ui.testing.createResolvedAppearance
import core.ui.testing.hasPixelCloseTo
import core.ui.theme.LocalResolvedAppearance
import io.mockk.Runs
import io.mockk.coEvery
import io.mockk.coVerify
import io.mockk.just
import io.mockk.verify
import java.io.File
import java.io.IOException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.flow.MutableStateFlow
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [TEST_SDK])
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class ThemeEditorScreenTest {
    @get:Rule
    val mainDispatcherRule: MainDispatcherRule = MainDispatcherRule()

    @get:Rule
    val composeRule: AndroidComposeTestRule<ActivityScenarioRule<ComponentActivity>, ComponentActivity> =
        createAndroidComposeRule()

    private val requestedPreviewSnapshots: MutableList<ThemeSnapshot> = mutableListOf()
    private lateinit var currentViewModel: ThemeEditorViewModel

    @get:Rule
    val koinRule: KoinRule = KoinRule(
        listOf(
            createThemePreviewKoinModule(onPreviewRequested = { snapshot: ThemeSnapshot ->
                requestedPreviewSnapshots += snapshot
            })
        )
    )

    @Test
    fun `preview receives the updated draft when a control changes`() {
        val mockThemeRepository: IThemeRepository = createThemeEditorRepositoryMock()
        val viewModel: ThemeEditorViewModel = createThemeEditorViewModel(mockThemeRepository = mockThemeRepository)
        setEditorContent(viewModel = viewModel, title = getString(R.string.create_theme))
        assertEquals(TEST_EDITOR_CURRENT_LOOK, requestedPreviewSnapshots.last())

        showEditorLabel(CoreUiR.string.theme_mode)
        composeRule.onNode(
            hasText(getString(CoreUiR.string.theme_mode)) and hasText(getString(CoreUiR.string.theme_mode_dark))
        ).performClick()
        composeRule.onNode(hasText(getString(CoreUiR.string.theme_mode_light)) and hasAnyAncestor(isDialog())).performClick()
        composeRule.waitUntil(timeoutMillis = UI_WAIT_TIMEOUT_MILLIS) {
            requestedPreviewSnapshots.lastOrNull() == TEST_EDITOR_CURRENT_LOOK.copy(themeMode = ThemeMode.LIGHT)
        }

        assertEquals(TEST_EDITOR_CURRENT_LOOK.copy(themeMode = ThemeMode.LIGHT), requestedPreviewSnapshots.last())
        composeRule.onNodeWithContentDescription(getString(CoreUiR.string.preview_of, getString(R.string.create_theme))).assertIsDisplayed()
    }

    @Test
    fun `header back asks before discarding changed draft and Cancel keeps editing`() {
        var actualClosed: Int = 0
        val viewModel: ThemeEditorViewModel = createThemeEditorViewModel()
        setEditorContent(
            viewModel = viewModel,
            title = getString(R.string.create_theme),
            onClose = { actualClosed++ }
        )
        showEditorLabel(CoreUiR.string.hide_status_bar).performClick()
        composeRule.runOnIdle { assertTrue(viewModel.uiState.value?.isDirty == true) }

        composeRule.onNodeWithContentDescription(getString(CoreUiR.string.back)).performClick()
        composeRule.onNodeWithText(getString(R.string.discard_theme_changes_title)).assertIsDisplayed()
        composeRule.onNodeWithText(getString(CoreUiR.string.cancel)).performClick()
        composeRule.onNodeWithText(getString(R.string.discard_theme_changes_title)).assertDoesNotExist()
        composeRule.runOnIdle { assertEquals(0, actualClosed) }

        composeRule.onNodeWithContentDescription(getString(CoreUiR.string.back)).performClick()
        composeRule.onNodeWithText(getString(R.string.discard)).performClick()
        composeRule.runOnIdle { assertEquals(1, actualClosed) }
    }

    @Test
    fun `system back asks before discarding changed draft`() {
        var actualClosed: Int = 0
        val viewModel: ThemeEditorViewModel = createThemeEditorViewModel()
        setEditorContent(
            viewModel = viewModel,
            title = getString(R.string.create_theme),
            onClose = { actualClosed++ }
        )
        showEditorLabel(CoreUiR.string.hide_status_bar).performClick()

        composeRule.runOnIdle { composeRule.activity.onBackPressedDispatcher.onBackPressed() }
        composeRule.waitForIdle()

        composeRule.onNodeWithText(getString(R.string.discard_theme_changes_title)).assertIsDisplayed()
        composeRule.onNodeWithText(getString(R.string.discard)).performClick()
        composeRule.runOnIdle { assertEquals(1, actualClosed) }
    }

    @Test
    fun `leaving an unchanged draft closes without asking`() {
        var actualClosed: Int = 0
        val viewModel: ThemeEditorViewModel = createThemeEditorViewModel()
        setEditorContent(
            viewModel = viewModel,
            title = getString(R.string.create_theme),
            onClose = { actualClosed++ }
        )

        composeRule.onNodeWithContentDescription(getString(CoreUiR.string.back)).performClick()

        composeRule.onNodeWithText(getString(R.string.discard_theme_changes_title)).assertDoesNotExist()
        composeRule.runOnIdle { assertEquals(1, actualClosed) }
    }

    @Test
    fun `leaving after changing the draft and changing it back closes without asking`() {
        var actualClosed: Int = 0
        val viewModel: ThemeEditorViewModel = createThemeEditorViewModel()
        setEditorContent(
            viewModel = viewModel,
            title = getString(R.string.create_theme),
            onClose = { actualClosed++ }
        )
        val hideStatusBar: String = getString(CoreUiR.string.hide_status_bar)
        showEditorLabel(CoreUiR.string.hide_status_bar).performClick()
        composeRule.onNodeWithText(hideStatusBar).performClick()
        composeRule.runOnIdle { assertEquals(false, viewModel.uiState.value?.isDirty) }

        composeRule.onNodeWithContentDescription(getString(CoreUiR.string.back)).performClick()

        composeRule.onNodeWithText(getString(R.string.discard_theme_changes_title)).assertDoesNotExist()
        composeRule.runOnIdle { assertEquals(1, actualClosed) }
    }

    @Test
    fun `system back on an unchanged draft is left to the handler behind the editor`() {
        var actualClosed: Int = 0
        var actualFallbackPresses: Int = 0
        val inputFallbackCallback = object : OnBackPressedCallback(true) {
            override fun handleOnBackPressed() {
                actualFallbackPresses++
            }
        }
        val viewModel: ThemeEditorViewModel = createThemeEditorViewModel()
        composeRule.runOnIdle { composeRule.activity.onBackPressedDispatcher.addCallback(inputFallbackCallback) }
        setEditorContent(
            viewModel = viewModel,
            title = getString(R.string.create_theme),
            onClose = { actualClosed++ }
        )

        composeRule.runOnIdle { composeRule.activity.onBackPressedDispatcher.onBackPressed() }
        composeRule.waitForIdle()

        composeRule.onNodeWithText(getString(R.string.discard_theme_changes_title)).assertDoesNotExist()
        composeRule.runOnIdle {
            assertEquals(0, actualClosed)
            assertEquals(1, actualFallbackPresses)
        }
    }

    @Test
    fun `asks for a name and saves a new theme`() {
        var actualClosed: Int = 0
        val mockThemeRepository: IThemeRepository = createThemeEditorRepositoryMock()
        val viewModel: ThemeEditorViewModel = createThemeEditorViewModel(mockThemeRepository = mockThemeRepository)
        setEditorContent(
            viewModel = viewModel,
            title = getString(R.string.create_theme),
            onClose = { actualClosed++ }
        )
        composeRule.runOnIdle { viewModel.setThemeMode(ThemeMode.LIGHT) }
        val expectedSnapshot: ThemeSnapshot = TEST_EDITOR_CURRENT_LOOK.copy(themeMode = ThemeMode.LIGHT)

        composeRule.onNodeWithText(getString(CoreUiR.string.save)).performClick()
        composeRule.onNodeWithText(getString(CoreUiR.string.save_theme_title)).assertIsDisplayed()
        composeRule.enterThemeName(name = TEST_NEW_THEME_NAME)
        composeRule.waitUntil(timeoutMillis = UI_WAIT_TIMEOUT_MILLIS) { actualClosed == 1 }

        coVerify(exactly = 1) {
            mockThemeRepository.saveTheme(name = TEST_NEW_THEME_NAME, snapshot = expectedSnapshot, wallpaperSource = null)
        }
    }

    @Test
    fun `edits a saved theme and saves it with its id`() {
        var actualClosed: Int = 0
        val inputTheme: Theme = createEditedTheme()
        val mockThemeRepository: IThemeRepository = createThemeEditorRepositoryMock(themes = listOf(inputTheme))
        val viewModel: ThemeEditorViewModel = createThemeEditorViewModel(
            mockThemeRepository = mockThemeRepository,
            savedStateHandle = createThemeEditorSavedStateHandle()
        )
        setEditorContent(
            viewModel = viewModel,
            title = TEST_THEME_NAME,
            onClose = { actualClosed++ }
        )
        composeRule.runOnIdle { viewModel.setTextSize(TextSize(120)) }
        val expectedSnapshot: ThemeSnapshot = TEST_EDITOR_SAVED_SNAPSHOT.copy(textSize = TextSize(120))

        composeRule.onNodeWithText(getString(CoreUiR.string.save)).performClick()
        composeRule.waitUntil(timeoutMillis = UI_WAIT_TIMEOUT_MILLIS) { actualClosed == 1 }

        composeRule.onNodeWithText(getString(CoreUiR.string.save_theme_title)).assertDoesNotExist()
        coVerify(exactly = 1) {
            mockThemeRepository.updateTheme(
                themeId = TEST_EDITOR_THEME_ID,
                snapshot = expectedSnapshot,
                wallpaper = ThemeWallpaperChange.Keep
            )
        }
    }

    @Test
    @Config(sdk = [TEST_SDK], qualifiers = "w320dp-h480dp")
    fun `keeps the preview visible while scrolling controls on a short screen at large text sizes`() {
        val viewModel: ThemeEditorViewModel = createThemeEditorViewModel(
            mockThemeRepository = createThemeEditorRepositoryMock(
                currentLook = ThemeSnapshot(
                    themeMode = ThemeMode.DARK,
                    textSize = TextSize(130),
                    headerSize = HeaderSize.EXTRA_LARGE,
                    iconSize = IconSize.EXTRA_LARGE
                )
            )
        )
        setEditorContent(
            viewModel = viewModel,
            title = getString(R.string.create_theme),
            fontScale = 2f
        )
        val previewDescription: String = getString(CoreUiR.string.preview_of, getString(R.string.create_theme))
        val previewNode = composeRule.onNodeWithContentDescription(previewDescription)
        previewNode.assertIsDisplayed()
        val previewHeightBefore: Float = previewNode.getUnclippedBoundsInRoot().height.value
        assertTrue(previewHeightBefore > 0f)

        showEditorLabel(CoreUiR.string.size)

        previewNode.assertIsDisplayed()
        assertTrue(previewNode.getUnclippedBoundsInRoot().height.value > 0f)
        composeRule.onNodeWithContentDescription(getString(CoreUiR.string.back)).assertIsDisplayed()
        composeRule.onNodeWithText(getString(CoreUiR.string.save)).assertIsDisplayed()
    }

    @Test
    fun `appearance controls change the matching draft fields`() {
        val viewModel: ThemeEditorViewModel = createThemeEditorViewModel()
        setEditorContent(viewModel = viewModel, title = getString(R.string.create_theme))

        showEditorLabel(CoreUiR.string.theme_mode).performClick()
        composeRule.onNode(hasText(getString(CoreUiR.string.theme_mode_light)) and hasAnyAncestor(isDialog())).performClick()
        assertDraft { draft -> draft.themeMode == ThemeMode.LIGHT }

        showEditorLabel(CoreUiR.string.accent_colour).performClick()
        composeRule.onNodeWithContentDescription(getString(CoreUiR.string.accent_colour_blue)).performClick()
        assertDraft { draft -> draft.accentColor == AccentColor.Custom(argb = 0xFF2196F3.toInt()) }

        showEditorLabel(CoreUiR.string.text_colour_black).performClick()
        assertDraft { draft -> draft.textColor == TextColor.BLACK }

        showEditorLabel(CoreUiR.string.text_size)
        composeRule.onNodeWithContentDescription(getString(CoreUiR.string.text_size))
            .performSemanticsAction(SemanticsActions.SetProgress) { setProgress -> setProgress(120f) }
        assertDraft { draft -> draft.textSize == TextSize(120) }

        showEditorLabel(CoreUiR.string.icon_size).performClick()
        composeRule.onNode(hasText(getString(CoreUiR.string.size_large)) and hasAnyAncestor(isDialog())).performClick()
        assertDraft { draft -> draft.iconSize == IconSize.LARGE }

        showEditorLabel(CoreUiR.string.hide_status_bar).performClick()
        assertDraft { draft -> draft.hideStatusBar }

        showEditorLabel(CoreUiR.string.dim_wallpaper)
        composeRule.onNodeWithContentDescription(getString(CoreUiR.string.dim_wallpaper))
            .performSemanticsAction(SemanticsActions.SetProgress) { setProgress -> setProgress(45f) }
        assertDraft { draft -> draft.dimLevel == DimLevel(45) }

        showEditorLabel(CoreUiR.string.font).performClick()
        composeRule.onNode(hasText(getString(CoreUiR.string.font_fraunces)) and hasAnyAncestor(isDialog())).performClick()
        assertDraft { draft -> draft.fontId == FontId.FRAUNCES }

        showEditorLabel(CoreUiR.string.two_font_mode).performClick()
        assertDraft { draft -> draft.twoFontMode }
        showEditorLabel(CoreUiR.string.decorative_font).performClick()
        composeRule.onNode(hasText(getString(CoreUiR.string.font_fraunces)) and hasAnyAncestor(isDialog())).performClick()
        assertDraft { draft -> draft.decorativeFontId == FontId.FRAUNCES }
    }

    @Test
    fun `icon controls change the matching draft fields`() {
        val viewModel: ThemeEditorViewModel = createThemeEditorViewModel()
        setEditorContent(viewModel = viewModel, title = getString(R.string.create_theme))

        showEditorLabel(CoreUiR.string.icon_pack).performClick()
        composeRule.onNodeWithText(createCustomIconPack().name).performClick()
        assertDraft { draft -> draft.iconPack == TEST_ICON_PACK_PACKAGE }

        showEditorLabel(CoreUiR.string.icon_style).performClick()
        composeRule.onNode(hasText(getString(CoreUiR.string.icon_style_dots)) and hasAnyAncestor(isDialog())).performClick()
        assertDraft { draft -> draft.iconStyle == IconStyle.DOTS }

        showEditorLabel(CoreUiR.string.dot_color).performClick()
        composeRule.onNode(hasText(getString(CoreUiR.string.dot_color_accent)) and hasAnyAncestor(isDialog())).performClick()
        assertDraft { draft -> draft.dotColor == DotColor.ACCENT }

        showEditorLabel(CoreUiR.string.icon_style).performClick()
        composeRule.onNode(hasText(getString(CoreUiR.string.icon_style_icons)) and hasAnyAncestor(isDialog())).performClick()
        assertDraft { draft -> draft.iconStyle == IconStyle.ICONS }

        showEditorLabel(CoreUiR.string.icon_shape).performClick()
        composeRule.onNode(hasText(getString(CoreUiR.string.icon_shape_squircle)) and hasAnyAncestor(isDialog())).performClick()
        assertDraft { draft -> draft.iconShape == IconShape.SQUIRCLE }

        showEditorLabel(CoreUiR.string.reshape_old_icons).performClick()
        assertDraft { draft -> !draft.reshapeOldIcons }

        showEditorLabel(CoreUiR.string.auto_fill).performClick()
        assertDraft { draft -> draft.autoFill }
    }

    @Test
    fun `header controls change the matching draft fields`() {
        val viewModel: ThemeEditorViewModel = createThemeEditorViewModel()
        setEditorContent(viewModel = viewModel, title = getString(R.string.create_theme))

        showEditorLabel(CoreUiR.string.battery).performClick()
        composeRule.onNode(hasText(getString(CoreUiR.string.battery_always)) and hasAnyAncestor(isDialog())).performClick()
        assertDraft { draft -> draft.batteryVisibility == BatteryVisibility.ALWAYS }

        showEditorLabel(CoreUiR.string.widget_clock).performClick()
        assertDraft { draft -> !draft.clockVisible }
        showEditorLabel(CoreUiR.string.widget_date).performClick()
        assertDraft { draft -> !draft.dateVisible }

        showEditorLabel(CoreUiR.string.clock_style_title).performClick()
        composeRule.onNodeWithText(getString(CoreUiR.string.clock_style_bold)).performClick()
        assertDraft { draft -> draft.clockStyle == ClockStyle.BOLD }

        showEditorLabel(CoreUiR.string.show_am_pm).performClick()
        assertDraft { draft -> draft.showAmPm }

        showEditorLabel(CoreUiR.string.time_format).performClick()
        composeRule.onNode(hasText(getString(CoreUiR.string.time_format_24_hour)) and hasAnyAncestor(isDialog())).performClick()
        assertDraft { draft -> draft.timeFormat == TimeFormat.H24 }

        showEditorLabel(CoreUiR.string.date_format).performClick()
        composeRule.onNode(hasText("October 20") and hasAnyAncestor(isDialog())).performClick()
        assertDraft { draft -> draft.dateFormat == DateFormatPreset.DAY_AND_MONTH }

        showEditorLabel(CoreUiR.string.align_center).performClick()
        assertDraft { draft -> draft.alignment == HeaderAlignment.CENTER }

        showEditorLabel(CoreUiR.string.size).performClick()
        composeRule.onNode(hasText(getString(CoreUiR.string.size_large)) and hasAnyAncestor(isDialog())).performClick()
        assertDraft { draft -> draft.headerSize == HeaderSize.LARGE }
    }

    @Test
    fun `disables hiding the clock when it is the last visible Header part`() {
        val viewModel: ThemeEditorViewModel = createThemeEditorViewModel(
            mockThemeRepository = createThemeEditorRepositoryMock(
                currentLook = ThemeSnapshot(clockVisible = true, dateVisible = false)
            )
        )
        setEditorContent(viewModel = viewModel, title = getString(R.string.create_theme))

        showEditorLabel(CoreUiR.string.widget_clock)
        composeRule.onNode(
            hasText(getString(CoreUiR.string.widget_clock)) and
                hasText(getString(R.string.theme_editor_header_last_part_supporting_text))
        )
            .assertIsDisplayed()
            .assertIsNotEnabled()
        composeRule.onNodeWithText(getString(CoreUiR.string.header_last_part_supporting_text)).assertDoesNotExist()
    }

    @Test
    fun `disables Show AM-PM under 24-hour time`() {
        val viewModel: ThemeEditorViewModel = createThemeEditorViewModel(
            mockThemeRepository = createThemeEditorRepositoryMock(
                currentLook = ThemeSnapshot(timeFormat = TimeFormat.H24)
            )
        )
        setEditorContent(viewModel = viewModel, title = getString(R.string.create_theme))

        showEditorLabel(CoreUiR.string.show_am_pm)
        composeRule.onNode(
            hasText(getString(CoreUiR.string.show_am_pm)) and
                hasText(getString(CoreUiR.string.only_in_12_hour))
        )
            .assertIsDisplayed()
            .assertIsNotEnabled()
    }

    @Test
    fun `does not show the Imported fonts row when an Imported font exists`() {
        val mockImportedFontStore: IImportedFontStore = createImportedFontStoreMock(
            storedFonts = MutableStateFlow(listOf(TEST_IMPORTED_FONT))
        )
        val viewModel: ThemeEditorViewModel = createThemeEditorViewModel(mockImportedFontStore = mockImportedFontStore)
        setEditorContent(viewModel = viewModel, title = getString(R.string.create_theme))
        composeRule.waitUntil(timeoutMillis = UI_WAIT_TIMEOUT_MILLIS) {
            composeRule.runCatching { viewModel.uiState.value?.fonts?.importedFonts == listOf(TEST_IMPORTED_FONT) }.getOrDefault(false)
        }

        showEditorLabel(CoreUiR.string.two_font_mode)
        composeRule.onNodeWithText(getString(CoreUiR.string.two_font_mode)).assertIsDisplayed()
        composeRule.onNodeWithText(getString(CoreUiR.string.imported_fonts)).assertDoesNotExist()
    }

    @Test
    fun `shows an unavailable Icon pack message when the stored Icon pack is not installed`() {
        val inputTheme: Theme = createEditedTheme()
        val viewModel: ThemeEditorViewModel = createThemeEditorViewModel(
            mockThemeRepository = createThemeEditorRepositoryMock(themes = listOf(inputTheme)),
            mockIconRepository = createThemeEditorIconRepositoryMock(
                iconPacks = MutableStateFlow(setOf(IconPack.SystemIconPack)),
                installedIconPacks = setOf(IconPack.SystemIconPack)
            ),
            savedStateHandle = createThemeEditorSavedStateHandle()
        )
        setEditorContent(viewModel = viewModel, title = TEST_THEME_NAME)
        composeRule.waitUntil(timeoutMillis = UI_WAIT_TIMEOUT_MILLIS) {
            composeRule.runCatching { viewModel.uiState.value?.isIconPackUnavailable == true }.getOrDefault(false)
        }

        showEditorLabel(CoreUiR.string.icon_pack_unavailable)
        composeRule.onNodeWithText(getString(CoreUiR.string.icon_pack_unavailable)).assertIsDisplayed()
    }

    @Test
    fun `does not show an unavailable Icon pack message for an installed Icon pack`() {
        val inputTheme: Theme = createEditedTheme()
        val viewModel: ThemeEditorViewModel = createThemeEditorViewModel(
            mockThemeRepository = createThemeEditorRepositoryMock(themes = listOf(inputTheme)),
            savedStateHandle = createThemeEditorSavedStateHandle()
        )
        setEditorContent(viewModel = viewModel, title = TEST_THEME_NAME)
        composeRule.waitUntil(timeoutMillis = UI_WAIT_TIMEOUT_MILLIS) {
            composeRule.runCatching { viewModel.uiState.value?.isIconPackUnavailable == false }.getOrDefault(false)
        }

        showEditorLabel(CoreUiR.string.icon_pack)
        composeRule.onNodeWithText(getString(CoreUiR.string.icon_pack_unavailable)).assertDoesNotExist()
    }

    @Test
    fun `adds, replaces and removes the wallpaper through the system photo picker`() {
        val mockActivityResultRegistry: RecordingActivityResultRegistry = RecordingActivityResultRegistry()
        val inputWallpaperFile: File = createWallpaperImageFile(
            directory = RuntimeEnvironment.getApplication().cacheDir,
            width = 32,
            height = 32
        )
        val inputSecondDraft: String = "44444444-4444-4444-8444-444444444444.jpg"
        val mockWallpaperStore: IThemeWallpaperStore = createThemeWallpaperStoreMock(file = { inputWallpaperFile })
        val viewModel: ThemeEditorViewModel = createThemeEditorViewModel(mockWallpaperStore = mockWallpaperStore)
        setEditorContent(
            viewModel = viewModel,
            title = getString(R.string.create_theme),
            mockActivityResultRegistry = mockActivityResultRegistry,
            wallpaperStore = mockWallpaperStore
        )
        showEditorLabel(R.string.add_wallpaper).performClick()
        composeRule.runOnIdle { mockActivityResultRegistry.deliverResult(TEST_WALLPAPER_URI) }
        composeRule.waitUntil(timeoutMillis = UI_WAIT_TIMEOUT_MILLIS) {
            viewModel.uiState.value?.wallpaper == ThemeWallpaper.Draft(fileName = TEST_WALLPAPER_DRAFT_NAME)
        }
        showEditorLabel(R.string.replace_wallpaper).assertIsDisplayed()
        coEvery { mockWallpaperStore.importPickedImage(any()) } returns
            WallpaperImportResult.Imported(fileName = inputSecondDraft)
        showEditorLabel(R.string.replace_wallpaper).performClick()
        composeRule.runOnIdle { mockActivityResultRegistry.deliverResult(TEST_WALLPAPER_URI) }
        composeRule.waitUntil(timeoutMillis = UI_WAIT_TIMEOUT_MILLIS) {
            viewModel.uiState.value?.wallpaper == ThemeWallpaper.Draft(fileName = inputSecondDraft)
        }
        verify(exactly = 1) { mockWallpaperStore.deleteDraft(fileName = TEST_WALLPAPER_DRAFT_NAME) }
        showEditorLabel(R.string.remove_wallpaper).performClick()
        composeRule.waitUntil(timeoutMillis = UI_WAIT_TIMEOUT_MILLIS) {
            viewModel.uiState.value?.wallpaper == null
        }
        composeRule.runOnIdle { assertTrue(viewModel.uiState.value?.isDirty == false) }
        showEditorLabel(R.string.add_wallpaper).assertIsDisplayed()
        composeRule.onNodeWithText(getString(R.string.replace_wallpaper)).assertDoesNotExist()
    }

    @Test
    fun `shows a clear message when a picked wallpaper is refused`() =
        assertWallpaperFailureShown(failure = WallpaperImportFailure.TOO_LARGE, messageResource = R.string.wallpaper_import_too_large)

    @Test
    fun `does not blame the image when a picked wallpaper cannot be saved`() =
        assertWallpaperFailureShown(failure = WallpaperImportFailure.SAVE_FAILED, messageResource = R.string.wallpaper_import_save_failed)

    private fun assertWallpaperFailureShown(failure: WallpaperImportFailure, @StringRes messageResource: Int) {
        val mockActivityResultRegistry: RecordingActivityResultRegistry = RecordingActivityResultRegistry()
        val mockWallpaperStore: IThemeWallpaperStore = createThemeWallpaperStoreMock(
            importResult = WallpaperImportResult.Rejected(failure = failure)
        )
        val viewModel: ThemeEditorViewModel = createThemeEditorViewModel(mockWallpaperStore = mockWallpaperStore)
        setEditorContent(
            viewModel = viewModel,
            title = getString(R.string.create_theme),
            mockActivityResultRegistry = mockActivityResultRegistry,
            wallpaperStore = mockWallpaperStore
        )
        showEditorLabel(R.string.add_wallpaper).performClick()
        composeRule.runOnIdle { mockActivityResultRegistry.deliverResult(TEST_WALLPAPER_URI) }
        composeRule.waitUntil(timeoutMillis = UI_WAIT_TIMEOUT_MILLIS) {
            composeRule.onAllNodesWithText(getString(messageResource))
                .fetchSemanticsNodes().isNotEmpty()
        }
        composeRule.onNodeWithText(getString(messageResource)).assertIsDisplayed()
        composeRule.runOnIdle { assertNull(viewModel.uiState.value?.wallpaper) }
    }

    @Test
    fun `discarding the draft deletes its picked wallpaper file`() {
        var actualClosed: Int = 0
        val mockActivityResultRegistry: RecordingActivityResultRegistry = RecordingActivityResultRegistry()
        val mockWallpaperStore: IThemeWallpaperStore = createThemeWallpaperStoreMock(file = { File("draft.jpg") })
        val viewModel: ThemeEditorViewModel = createThemeEditorViewModel(mockWallpaperStore = mockWallpaperStore)
        setEditorContent(
            viewModel = viewModel,
            title = getString(R.string.create_theme),
            onClose = { actualClosed++ },
            mockActivityResultRegistry = mockActivityResultRegistry,
            wallpaperStore = mockWallpaperStore
        )
        showEditorLabel(R.string.add_wallpaper).performClick()
        composeRule.runOnIdle { mockActivityResultRegistry.deliverResult(TEST_WALLPAPER_URI) }
        composeRule.waitUntil(timeoutMillis = UI_WAIT_TIMEOUT_MILLIS) {
            viewModel.uiState.value?.wallpaper == ThemeWallpaper.Draft(fileName = TEST_WALLPAPER_DRAFT_NAME)
        }
        composeRule.onNodeWithContentDescription(getString(CoreUiR.string.back)).performClick()
        composeRule.onNodeWithText(getString(R.string.discard)).performClick()
        composeRule.runOnIdle { assertEquals(1, actualClosed) }
        verify(exactly = 1) { mockWallpaperStore.deleteDraft(fileName = TEST_WALLPAPER_DRAFT_NAME) }
    }

    @Test
    fun `disables saving and wallpaper actions and keeps the editor open while a save runs`() {
        var actualClosed: Int = 0
        val inputDraftFile: File = File("draft.jpg")
        val inputSaveGate: CompletableDeferred<Unit> = CompletableDeferred()
        val mockThemeRepository: IThemeRepository = createThemeEditorRepositoryMock()
        coEvery { mockThemeRepository.saveTheme(any(), any(), any()) } coAnswers { inputSaveGate.await() }
        val mockWallpaperStore: IThemeWallpaperStore = createThemeWallpaperStoreMock(file = { inputDraftFile })
        val viewModel: ThemeEditorViewModel = createThemeEditorViewModel(
            mockThemeRepository = mockThemeRepository,
            mockWallpaperStore = mockWallpaperStore
        )
        setEditorContent(
            viewModel = viewModel,
            title = getString(R.string.create_theme),
            onClose = { actualClosed++ },
            wallpaperStore = mockWallpaperStore
        )
        composeRule.runOnIdle { viewModel.importWallpaper(uri = TEST_WALLPAPER_URI) }
        composeRule.waitUntil(timeoutMillis = UI_WAIT_TIMEOUT_MILLIS) {
            viewModel.uiState.value?.wallpaper == ThemeWallpaper.Draft(fileName = TEST_WALLPAPER_DRAFT_NAME)
        }
        saveNewTheme()

        composeRule.onNodeWithText(getString(CoreUiR.string.save)).assertIsNotEnabled()
        showEditorLabel(R.string.remove_wallpaper)
        composeRule.onNodeWithText(getString(R.string.remove_wallpaper)).assertIsNotEnabled()
        composeRule.onNodeWithText(getString(R.string.replace_wallpaper)).assertIsNotEnabled()
        composeRule.onNodeWithContentDescription(getString(CoreUiR.string.back)).performClick()
        composeRule.onNodeWithText(getString(R.string.discard_theme_changes_title)).assertDoesNotExist()
        composeRule.runOnIdle { assertEquals(0, actualClosed) }
        inputSaveGate.complete(Unit)
        composeRule.waitUntil(timeoutMillis = UI_WAIT_TIMEOUT_MILLIS) { actualClosed == 1 }
    }

    @Test
    fun `shows a message when saving fails on a missing draft wallpaper and lets the user remove it and save`() {
        var actualClosed: Int = 0
        val mockThemeRepository: IThemeRepository = createThemeEditorRepositoryMock()
        coEvery { mockThemeRepository.saveTheme(any(), any(), any()) } just Runs
        val mockWallpaperStore: IThemeWallpaperStore = createThemeWallpaperStoreMock(file = { null })
        val viewModel: ThemeEditorViewModel = createThemeEditorViewModel(
            mockThemeRepository = mockThemeRepository,
            mockWallpaperStore = mockWallpaperStore
        )
        setEditorContent(
            viewModel = viewModel,
            title = getString(R.string.create_theme),
            onClose = { actualClosed++ },
            wallpaperStore = mockWallpaperStore
        )
        composeRule.runOnIdle { viewModel.importWallpaper(uri = TEST_WALLPAPER_URI) }
        composeRule.waitUntil(timeoutMillis = UI_WAIT_TIMEOUT_MILLIS) {
            viewModel.uiState.value?.wallpaper == ThemeWallpaper.Draft(fileName = TEST_WALLPAPER_DRAFT_NAME)
        }
        saveNewTheme()
        composeRule.waitUntil(timeoutMillis = UI_WAIT_TIMEOUT_MILLIS) {
            composeRule.onAllNodesWithText(getString(R.string.theme_editor_save_failed_wallpaper))
                .fetchSemanticsNodes().isNotEmpty()
        }
        composeRule.onNodeWithText(getString(R.string.theme_editor_save_failed_wallpaper)).assertIsDisplayed()
        composeRule.onNodeWithText(getString(R.string.theme_save_failed)).assertDoesNotExist()
        composeRule.runOnIdle {
            assertEquals(0, actualClosed)
            assertEquals(ThemeWallpaper.Draft(fileName = TEST_WALLPAPER_DRAFT_NAME), viewModel.uiState.value?.wallpaper)
        }
        showEditorLabel(R.string.remove_wallpaper).performClick()
        composeRule.onNodeWithText(getString(R.string.theme_editor_save_failed_wallpaper)).assertDoesNotExist()
        saveNewTheme()
        composeRule.waitUntil(timeoutMillis = UI_WAIT_TIMEOUT_MILLIS) { actualClosed == 1 }
        coVerify(exactly = 1) { mockThemeRepository.saveTheme(TEST_NEW_THEME_NAME, TEST_EDITOR_CURRENT_LOOK, null) }
    }

    @Test
    fun `shows the unavailable wallpaper notice only when the draft has a wallpaper whose file is missing`() {
        val mockWallpaperStore: IThemeWallpaperStore = createThemeWallpaperStoreMock(file = { null })
        val viewModel: ThemeEditorViewModel = createThemeEditorViewModel(mockWallpaperStore = mockWallpaperStore)
        setEditorContent(
            viewModel = viewModel,
            title = getString(R.string.create_theme),
            wallpaperStore = mockWallpaperStore
        )
        composeRule.onNodeWithText(getString(R.string.theme_wallpaper_unavailable)).assertDoesNotExist()

        composeRule.runOnIdle { viewModel.importWallpaper(uri = TEST_WALLPAPER_URI) }

        composeRule.waitUntil(timeoutMillis = UI_WAIT_TIMEOUT_MILLIS) {
            composeRule.onAllNodesWithText(getString(R.string.theme_wallpaper_unavailable))
                .fetchSemanticsNodes().isNotEmpty()
        }
        composeRule.onNodeWithText(getString(R.string.theme_wallpaper_unavailable)).assertIsDisplayed()
    }

    @Test
    fun `draws the editor title, labels and Back arrow in the dark colour scheme's content colour`() {
        val inputColorScheme: ColorScheme = darkColorScheme()
        val expectedContentColor: Color = inputColorScheme.onSurface
        val viewModel: ThemeEditorViewModel = createThemeEditorViewModel()
        setEditorContent(
            viewModel = viewModel,
            title = getString(R.string.create_theme),
            colorScheme = inputColorScheme
        )
        composeRule.onNodeWithText(getString(R.string.create_theme)).assertTextColor(expectedColor = expectedContentColor)
        showEditorLabel(CoreUiR.string.text_colour).assertTextColor(expectedColor = expectedContentColor)
        showEditorLabel(CoreUiR.string.text_size).assertTextColor(expectedColor = expectedContentColor)
        showEditorLabel(CoreUiR.string.dim_wallpaper).assertTextColor(expectedColor = expectedContentColor)
        assertTrue(
            composeRule.onNodeWithContentDescription(getString(CoreUiR.string.back)).hasPixelCloseTo(color = expectedContentColor)
        )
    }

    @Test
    fun `shows the general save failure message when the wallpaper did not cause it`() {
        val mockThemeRepository: IThemeRepository = createThemeEditorRepositoryMock()
        coEvery { mockThemeRepository.saveTheme(any(), any(), any()) } throws IOException("No space")
        val viewModel: ThemeEditorViewModel = createThemeEditorViewModel(mockThemeRepository = mockThemeRepository)
        setEditorContent(viewModel = viewModel, title = getString(R.string.create_theme))

        saveNewTheme()

        composeRule.waitUntil(timeoutMillis = UI_WAIT_TIMEOUT_MILLIS) {
            composeRule.onAllNodesWithText(getString(R.string.theme_save_failed))
                .fetchSemanticsNodes().isNotEmpty()
        }
        composeRule.onNodeWithText(getString(R.string.theme_save_failed)).assertIsDisplayed()
        composeRule.onNodeWithText(getString(R.string.theme_editor_save_failed_wallpaper)).assertDoesNotExist()
    }

    private fun setEditorContent(
        viewModel: ThemeEditorViewModel,
        title: String,
        onClose: () -> Unit = {},
        fontScale: Float = 1f,
        mockActivityResultRegistry: RecordingActivityResultRegistry? = null,
        wallpaperStore: IThemeWallpaperStore? = null,
        colorScheme: ColorScheme = lightColorScheme()
    ) {
        currentViewModel = viewModel
        composeRule.setContent {
            ActivityResultRegistryContent(registry = mockActivityResultRegistry) {
                CompositionLocalProvider(
                    LocalResolvedAppearance provides createResolvedAppearance(colorScheme = colorScheme),
                    LocalDensity provides Density(density = 1f, fontScale = fontScale)
                ) {
                    MaterialTheme(colorScheme = colorScheme) {
                        if (wallpaperStore == null) {
                            ThemeEditorScreen(onClose = onClose, viewModel = viewModel)
                        } else {
                            ThemeEditorScreen(onClose = onClose, viewModel = viewModel, wallpaperStore = wallpaperStore)
                        }
                    }
                }
            }
        }
        val previewDescription: String = getString(CoreUiR.string.preview_of, title)
        composeRule.waitUntil(timeoutMillis = UI_WAIT_TIMEOUT_MILLIS) {
            composeRule.onAllNodesWithContentDescription(previewDescription).fetchSemanticsNodes().isNotEmpty()
        }
    }

    private fun saveNewTheme() {
        composeRule.onNodeWithText(getString(CoreUiR.string.save)).performClick()
        composeRule.enterThemeName(name = TEST_NEW_THEME_NAME)
    }

    private fun showEditorLabel(label: Int) = composeRule.showSettingsLabel(getString(label))

    private fun assertDraft(assertion: (ThemeSnapshot) -> Boolean) {
        composeRule.runOnIdle {
            val actualDraft: ThemeSnapshot = requireNotNull(currentViewModel.uiState.value?.draft)
            assertTrue("Draft $actualDraft", assertion(actualDraft))
        }
    }
}
