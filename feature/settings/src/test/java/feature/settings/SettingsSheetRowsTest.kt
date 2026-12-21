package feature.settings

import android.net.Uri
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertIsOn
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isDialog
import androidx.compose.ui.test.junit4.ComposeContentTestRule
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performImeAction
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.height
import core.data.appearance.AccentColor
import core.data.appearance.AppearanceSettings
import core.data.appearance.DimLevel
import core.data.appearance.FontId
import core.data.appearance.IconSize
import core.data.appearance.TextColor
import core.data.appearance.TextSize
import core.data.appearance.ThemeMode
import core.data.folders.Folder
import core.data.fonts.ImportedFont
import core.data.icons.model.DotColor
import core.data.icons.model.IconPack
import core.data.icons.model.IconShape
import core.data.icons.model.IconStyle
import core.data.prefs.AppListOrder
import core.data.prefs.RailSide
import core.data.prefs.ScrubEdges
import core.data.testing.TEST_ACCENT_COLOR
import core.data.testing.TEST_IMPORTED_FONT
import core.data.testing.TEST_IMPORTED_FONT_ID
import core.data.testing.TEST_IMPORTED_FONT_NAME
import core.data.testing.TEST_SDK
import core.data.testing.TEST_SDK_36
import core.data.testing.createCustomIconPack
import core.ui.R as CoreUiR
import core.ui.composables.RowTestContent
import core.ui.composables.SHEET_TITLE_ICON_TEST_TAG
import core.ui.composables.assertSheetRowsPaintSheetColor
import core.ui.composables.assertSheetTitleMatchesRowContent
import core.ui.composables.getString
import core.ui.settings.ChosenFont
import core.ui.settings.FontImportFailure
import core.ui.settings.FontsUiState
import core.ui.settings.IAppearanceActions
import core.ui.settings.IconsSectionSettings
import core.ui.testing.createResolvedAppearance
import core.ui.theme.LocalResolvedAppearance
import core.util.RECENT_INSTALL_WINDOW_DAYS
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

private const val FOLDER_NAME: String = "Work"

private val FOLDER_ACTIONS_LABELS: List<Int> = listOf(
    R.string.name,
    CoreUiR.string.change_icon,
    R.string.edit_contents,
    R.string.on_home,
    CoreUiR.string.delete_folder
)

private const val INPUT_ACCENT_COLOR_HEX: String = "#0F9D58"
private val EXPECTED_ACCENT_COLOR_HEX_VALUE: AccentColor.Custom = AccentColor.Custom(0xFF0F9D58.toInt())
private const val INVALID_ACCENT_COLOR_HEX: String = "#GGGGGG"

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [TEST_SDK])
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class SettingsSheetRowsTest {
    @get:Rule
    val composeRule: ComposeContentTestRule = createComposeRule()

    private val inputFolder: PopupSettingsFolder = PopupSettingsFolder(
        folder = Folder(folderId = 1L, name = FOLDER_NAME),
        itemCount = 2,
        isOnHome = true
    )

    @Test
    fun `paints the Folder actions rows with the sheet container colour`() {
        composeRule.assertSheetRowsPaintSheetColor(
            content = { FolderActionsRows() },
            labels = FOLDER_ACTIONS_LABELS
        )
    }

    @Test
    fun `lines the Folder actions title up with the rows`() {
        setFolderActionsContent()

        assertSheetTitleMatchesRowContent(
            titleContent = composeRule.onNodeWithTag(SHEET_TITLE_ICON_TEST_TAG, useUnmergedTree = true),
            rowLeadingContent = composeRule.onNodeWithText(getString(R.string.name), useUnmergedTree = true)
        )
    }

    @Test
    fun `shows the Theme mode as the chosen value and reports the chosen mode from its dialog`() {
        val expectedThemeMode: ThemeMode = ThemeMode.DARK
        var actualThemeMode: ThemeMode? = null
        setAppearanceContent(
            themeMode = ThemeMode.SYSTEM,
            onThemeModeSelected = { themeMode -> actualThemeMode = themeMode }
        )

        composeRule.showSettingsLabel(getString(CoreUiR.string.theme_mode))
        composeRule.onNode(hasText(getString(CoreUiR.string.theme_mode)) and hasClickAction()).performClick()
        composeRule.onNode(hasText(getString(CoreUiR.string.theme_mode_system)) and hasAnyAncestor(isDialog())).assertIsSelected()
        composeRule.onNode(hasText(getString(CoreUiR.string.theme_mode_light)) and hasAnyAncestor(isDialog())).assertIsDisplayed()
        composeRule.onNode(hasText(getString(CoreUiR.string.theme_mode_dark)) and hasAnyAncestor(isDialog())).performClick()

        composeRule.runOnIdle { assertEquals(expectedThemeMode, actualThemeMode) }
    }

    @Test
    @Config(sdk = [TEST_SDK], qualifiers = "w300dp-h800dp")
    fun `gives every App List order segment the height of its wrapped label`() {
        setAppearanceContent(appListOrder = AppListOrder.ALPHABETICAL)
        val expectedSegmentHeight: Dp = 56.dp

        composeRule.showSettingsLabel(getString(R.string.app_list_order))
        val actualSegmentHeights: List<Dp> = listOf(
            getString(R.string.app_list_order_alphabetical),
            getString(R.string.app_list_order_most_used),
            getString(R.string.app_list_order_recently_used)
        ).map { label ->
            composeRule.onNode(hasText(label) and hasClickAction()).getUnclippedBoundsInRoot().height
        }

        assertEquals(listOf(expectedSegmentHeight, expectedSegmentHeight, expectedSegmentHeight), actualSegmentHeights)
    }

    @Test
    fun `shows the Font choices and reports the chosen Font`() {
        assertSingleChoiceRow(
            title = getString(CoreUiR.string.font),
            selectedLabel = getString(CoreUiR.string.system_default),
            optionLabel = getString(CoreUiR.string.font_space_grotesk),
            expectedValue = FontId.SPACE_GROTESK,
            setContent = { onFontSelected ->
                setAppearanceContent(
                    font = ChosenFont(fontId = FontId.SYSTEM, isUnavailable = false),
                    onFontSelected = onFontSelected
                )
            }
        )
    }

    @Test
    fun `hides the Font rows until the Imported fonts load`() {
        setAppearanceContent(importedFonts = null)

        composeRule.onNodeWithText(getString(CoreUiR.string.font)).assertDoesNotExist()
        composeRule.onNodeWithText(getString(CoreUiR.string.import_font_file)).assertDoesNotExist()
    }

    @Test
    fun `shows the chosen bundled Font`() {
        setAppearanceContent(font = ChosenFont(fontId = FontId.FRAUNCES, isUnavailable = false))

        composeRule.showSettingsLabel(getString(CoreUiR.string.font))
        composeRule.onNodeWithText(getString(CoreUiR.string.font_fraunces)).assertIsDisplayed()
    }

    @Test
    fun `shows an imported Font in the Font choices and reports it`() {
        assertSingleChoiceRow(
            title = getString(CoreUiR.string.font),
            selectedLabel = getString(CoreUiR.string.system_default),
            optionLabel = TEST_IMPORTED_FONT_NAME,
            expectedValue = TEST_IMPORTED_FONT_ID,
            setContent = { onFontSelected ->
                setAppearanceContent(
                    font = ChosenFont(fontId = FontId.SYSTEM, isUnavailable = false),
                    importedFonts = listOf(TEST_IMPORTED_FONT),
                    onFontSelected = onFontSelected
                )
            }
        )
    }

    @Test
    fun `shows the chosen imported Font by name`() {
        setAppearanceContent(
            font = ChosenFont(fontId = TEST_IMPORTED_FONT_ID, isUnavailable = false),
            importedFonts = listOf(TEST_IMPORTED_FONT)
        )

        composeRule.showSettingsLabel(getString(CoreUiR.string.font))
        composeRule.onNodeWithText(TEST_IMPORTED_FONT_NAME).assertIsDisplayed()
    }

    @Test
    fun `shows the system font and a message when the chosen Font cannot be drawn`() {
        assertUnavailableFontRow(title = getString(CoreUiR.string.font)) {
            setAppearanceContent(
                font = ChosenFont(fontId = FontId.SYSTEM, isUnavailable = true),
                importedFonts = emptyList()
            )
        }
    }

    @Test
    fun `shows Two-font mode with its summary and reports turning it on`() {
        assertSwitchRow(
            title = getString(CoreUiR.string.two_font_mode),
            summary = getString(CoreUiR.string.two_font_mode_summary),
            checked = false,
            setContent = { onCheckedChange ->
                setAppearanceContent(twoFontMode = false, onTwoFontModeChange = onCheckedChange)
            }
        )
    }

    @Test
    fun `hides the Decorative font row while Two-font mode is off`() {
        setAppearanceContent(twoFontMode = false)

        composeRule.onNodeWithText(getString(CoreUiR.string.decorative_font)).assertDoesNotExist()
    }

    @Test
    fun `shows the Decorative font choices and reports the chosen Font`() {
        assertSingleChoiceRow(
            title = getString(CoreUiR.string.decorative_font),
            selectedLabel = getString(CoreUiR.string.system_default),
            optionLabel = getString(CoreUiR.string.font_fraunces),
            expectedValue = FontId.FRAUNCES,
            setContent = { onDecorativeFontSelected ->
                setAppearanceContent(
                    font = ChosenFont(fontId = FontId.SPACE_GROTESK, isUnavailable = false),
                    twoFontMode = true,
                    decorativeFont = ChosenFont(fontId = FontId.SYSTEM, isUnavailable = false),
                    onDecorativeFontSelected = onDecorativeFontSelected
                )
            }
        )
    }

    @Test
    fun `shows the system font and a message when the Decorative font cannot be drawn`() {
        assertUnavailableFontRow(title = getString(CoreUiR.string.decorative_font)) {
            setAppearanceContent(
                font = ChosenFont(fontId = FontId.SPACE_GROTESK, isUnavailable = false),
                twoFontMode = true,
                decorativeFont = ChosenFont(fontId = FontId.SYSTEM, isUnavailable = true),
                importedFonts = emptyList()
            )
        }
    }

    @Test
    fun `hides the Decorative font row until the stored Decorative font loads`() {
        setAppearanceContent(twoFontMode = true, importedFonts = null)

        composeRule.onNodeWithText(getString(CoreUiR.string.decorative_font)).assertDoesNotExist()
    }

    @Test
    fun `shows a failed font import message`() {
        setAppearanceContent(fontImportFailure = FontImportFailure.NOT_A_FONT)

        composeRule.showSettingsLabel(getString(CoreUiR.string.import_font_failed))
    }

    @Test
    fun `shows a too-large font import message`() {
        setAppearanceContent(fontImportFailure = FontImportFailure.TOO_LARGE)

        composeRule.showSettingsLabel(getString(CoreUiR.string.import_font_too_large))
    }

    @Test
    fun `hides the Imported fonts row when no Imported font exists`() {
        setAppearanceContent(importedFonts = emptyList())

        composeRule.onNodeWithText(getString(CoreUiR.string.imported_fonts)).assertDoesNotExist()
    }

    @Test
    fun `lists the Imported fonts and reports the removed one`() {
        var actualRemovedFont: ImportedFont? = null
        setAppearanceContent(
            importedFonts = listOf(TEST_IMPORTED_FONT),
            onRemoveImportedFont = { font -> actualRemovedFont = font }
        )

        composeRule.showSettingsLabel(getString(CoreUiR.string.imported_fonts)).performClick()
        composeRule.onNodeWithContentDescription(getString(CoreUiR.string.remove_item, TEST_IMPORTED_FONT_NAME)).performClick()

        composeRule.runOnIdle { assertEquals(TEST_IMPORTED_FONT, actualRemovedFont) }
    }

    @Test
    fun `hides the Appearance settings until they load`() {
        setAppearanceContent(isAppearanceLoaded = false)

        listOf(
            CoreUiR.string.theme_mode,
            CoreUiR.string.accent_colour,
            CoreUiR.string.text_colour,
            CoreUiR.string.text_size,
            CoreUiR.string.icon_size,
            CoreUiR.string.hide_status_bar,
            CoreUiR.string.dim_wallpaper,
            CoreUiR.string.two_font_mode
        ).forEach { label: Int -> composeRule.onNodeWithText(getString(label)).assertDoesNotExist() }
    }

    @Test
    fun `shows the Text colour choices and reports the chosen colour`() {
        val expectedTextColor: TextColor = TextColor.WHITE
        var actualTextColor: TextColor? = null
        setAppearanceContent(
            textColor = TextColor.AUTOMATIC,
            onTextColorSelected = { textColor -> actualTextColor = textColor }
        )

        composeRule.showSettingsLabel(getString(CoreUiR.string.text_colour))
        composeRule.onNodeWithText(getString(CoreUiR.string.text_colour_automatic)).assertIsSelected()
        composeRule.onNodeWithText(getString(CoreUiR.string.text_colour_white)).assertIsDisplayed()
        composeRule.onNodeWithText(getString(CoreUiR.string.text_colour_black)).assertIsDisplayed()

        composeRule.onNodeWithText(getString(CoreUiR.string.text_colour_white)).performClick()

        composeRule.runOnIdle { assertEquals(expectedTextColor, actualTextColor) }
    }

    @Test
    fun `shows the stored Text size with its percentage and announces it`() {
        setAppearanceContent(textSize = TextSize(130))
        val expectedValue: String = getString(CoreUiR.string.percent_value, 130)

        composeRule.showSettingsLabel(getString(CoreUiR.string.text_size))
        composeRule.onNodeWithText(expectedValue).assertIsDisplayed()
        composeRule.onNodeWithContentDescription(getString(CoreUiR.string.text_size))
            .assert(SemanticsMatcher.expectValue(SemanticsProperties.StateDescription, expectedValue))
    }

    @Test
    fun `reports the chosen Text size`() {
        val expectedTextSize: TextSize = TextSize(130)
        var actualTextSize: TextSize? = null
        setAppearanceContent(
            textSize = TextSize.DEFAULT,
            onTextSizeChange = { textSize -> actualTextSize = textSize }
        )

        composeRule.onNodeWithContentDescription(getString(CoreUiR.string.text_size))
            .performSemanticsAction(SemanticsActions.SetProgress) { setProgress -> setProgress(130f) }

        composeRule.runOnIdle { assertEquals(expectedTextSize, actualTextSize) }
    }

    @Test
    fun `shows the Icon size choices and reports the chosen size`() {
        assertSingleChoiceRow(
            title = getString(CoreUiR.string.icon_size),
            selectedLabel = getString(CoreUiR.string.size_small),
            optionLabel = getString(CoreUiR.string.size_large),
            expectedValue = IconSize.LARGE,
            setContent = { onIconSizeSelected ->
                setAppearanceContent(
                    iconSize = IconSize.SMALL,
                    onIconSizeSelected = onIconSizeSelected
                )
            }
        )
    }

    @Test
    fun `shows the chosen Icon size`() {
        setAppearanceContent(iconSize = IconSize.EXTRA_LARGE)

        composeRule.showSettingsLabel(getString(CoreUiR.string.icon_size))
        composeRule.onNodeWithText(getString(CoreUiR.string.size_extra_large)).assertIsDisplayed()
    }

    @Test
    fun `shows the Icon shape choices and reports the chosen shape`() {
        assertSingleChoiceRow(
            title = getString(CoreUiR.string.icon_shape),
            selectedLabel = getString(CoreUiR.string.icon_shape_circle),
            optionLabel = getString(CoreUiR.string.icon_shape_squircle),
            expectedValue = IconShape.SQUIRCLE,
            setContent = { onIconShapeSelected ->
                setAppearanceContent(
                    iconShape = IconShape.CIRCLE,
                    onIconShapeSelected = onIconShapeSelected
                )
            }
        )
    }

    @Test
    fun `shows Reshape old icons with its summary and reports turning it off`() {
        assertSwitchRow(
            title = getString(CoreUiR.string.reshape_old_icons),
            summary = getString(CoreUiR.string.reshape_old_icons_summary),
            checked = true,
            setContent = { onReshapeOldIconsChange ->
                setAppearanceContent(
                    reshapeOldIcons = true,
                    onReshapeOldIconsChange = onReshapeOldIconsChange
                )
            }
        )
    }

    @Test
    fun `shows the Icon style choices and reports the chosen style`() {
        assertSingleChoiceRow(
            title = getString(CoreUiR.string.icon_style),
            selectedLabel = getString(CoreUiR.string.icon_style_icons),
            optionLabel = getString(CoreUiR.string.icon_style_dots),
            expectedValue = IconStyle.DOTS,
            setContent = { onIconStyleSelected ->
                setAppearanceContent(
                    iconStyle = IconStyle.ICONS,
                    onIconStyleSelected = onIconStyleSelected
                )
            }
        )
    }

    @Test
    fun `shows the Dot colour choices with the Dots style and reports the chosen colour`() {
        assertSingleChoiceRow(
            title = getString(CoreUiR.string.dot_color),
            selectedLabel = getString(CoreUiR.string.dot_color_dominant),
            optionLabel = getString(CoreUiR.string.dot_color_accent),
            expectedValue = DotColor.ACCENT,
            setContent = { onDotColorSelected ->
                setAppearanceContent(
                    iconStyle = IconStyle.DOTS,
                    dotColor = DotColor.DOMINANT,
                    onDotColorSelected = onDotColorSelected
                )
            }
        )
    }

    @Test
    fun `shows Auto-fill with its summary and reports turning it on`() {
        assertSwitchRow(
            title = getString(CoreUiR.string.auto_fill),
            summary = getString(CoreUiR.string.auto_fill_summary),
            checked = false,
            setContent = { onAutoFillChange ->
                setAppearanceContent(
                    autoFill = false,
                    selectedIconPack = createCustomIconPack(),
                    onAutoFillChange = onAutoFillChange
                )
            }
        )
    }

    @Test
    fun `hides Auto-fill while the System pack is selected`() {
        setAppearanceContent(selectedIconPack = IconPack.SystemIconPack)

        composeRule.onNodeWithText(getString(CoreUiR.string.auto_fill)).assertDoesNotExist()
    }

    @Test
    fun `hides Auto-fill while the Icon style is Dots`() {
        setAppearanceContent(selectedIconPack = createCustomIconPack(), iconStyle = IconStyle.DOTS)

        composeRule.onNodeWithText(getString(CoreUiR.string.auto_fill)).assertDoesNotExist()
    }

    @Test
    fun `hides the Dot colour row while the Icon style is Icons`() {
        setAppearanceContent(iconStyle = IconStyle.ICONS)

        composeRule.onNodeWithText(getString(CoreUiR.string.dot_color)).assertDoesNotExist()
    }

    @Test
    fun `hides the Icon shape and Reshape old icons rows while the Icon style is Dots`() {
        setAppearanceContent(iconStyle = IconStyle.DOTS)

        composeRule.onNodeWithText(getString(CoreUiR.string.icon_shape)).assertDoesNotExist()
        composeRule.onNodeWithText(getString(CoreUiR.string.reshape_old_icons)).assertDoesNotExist()
    }

    @Test
    fun `shows the chosen Icon shape in the Icons section`() {
        setAppearanceContent(iconShape = IconShape.ROUNDED_SQUARE)

        composeRule.showSettingsLabel(getString(CoreUiR.string.icon_shape))
        // Both the section title and the Icon style value read "Icons" here.
        composeRule.onAllNodesWithText(getString(R.string.icons)).assertCountEquals(2)
        composeRule.onNodeWithText(getString(CoreUiR.string.icon_shape_rounded_square)).assertIsDisplayed()
    }

    @Test
    fun `shows Hide status bar with its summary and reports turning it on`() {
        assertSwitchRow(
            title = getString(CoreUiR.string.hide_status_bar),
            summary = getString(CoreUiR.string.hide_status_bar_summary),
            checked = false,
            setContent = { onCheckedChange ->
                setAppearanceContent(hideStatusBar = false, onHideStatusBarChange = onCheckedChange)
            }
        )
    }

    @Test
    fun `shows the stored Dim level with its percentage and announces it`() {
        setAppearanceContent(dimLevel = DimLevel(60))
        val expectedValue: String = getString(CoreUiR.string.percent_value, 60)

        composeRule.showSettingsLabel(getString(CoreUiR.string.dim_wallpaper))
        composeRule.onNodeWithText(expectedValue).assertIsDisplayed()
        composeRule.onNodeWithContentDescription(getString(CoreUiR.string.dim_wallpaper))
            .assert(SemanticsMatcher.expectValue(SemanticsProperties.StateDescription, expectedValue))
    }

    @Test
    fun `reports the chosen Dim level`() {
        val expectedDimLevel: DimLevel = DimLevel(60)
        var actualDimLevel: DimLevel? = null
        setAppearanceContent(
            dimLevel = DimLevel.DEFAULT,
            onDimLevelChange = { dimLevel -> actualDimLevel = dimLevel }
        )

        composeRule.showSettingsLabel(getString(CoreUiR.string.dim_wallpaper))
        composeRule.onNodeWithContentDescription(getString(CoreUiR.string.dim_wallpaper))
            .performSemanticsAction(SemanticsActions.SetProgress) { setProgress -> setProgress(60f) }

        composeRule.runOnIdle { assertEquals(expectedDimLevel, actualDimLevel) }
    }

    @Test
    fun `shows Material You as the default Accent colour`() {
        setAppearanceContent(accentColor = AccentColor.MaterialYou)

        composeRule.showSettingsLabel(getString(CoreUiR.string.accent_colour))
        composeRule.onNodeWithText(getString(CoreUiR.string.accent_colour_material_you)).assertIsDisplayed()
    }

    @Test
    fun `shows a palette Accent colour by name`() {
        setAppearanceContent(accentColor = TEST_ACCENT_COLOR)

        composeRule.showSettingsLabel(getString(CoreUiR.string.accent_colour))
        composeRule.onNodeWithText(getString(CoreUiR.string.accent_colour_blue)).assertIsDisplayed()
    }

    @Test
    fun `reports a palette Accent colour`() {
        var actualAccentColor: AccentColor? = null
        var hasReported: Boolean = false
        setAppearanceContent(
            onAccentColorSelected = { accentColor ->
                actualAccentColor = accentColor
                hasReported = true
            }
        )

        composeRule.showSettingsLabel(getString(CoreUiR.string.accent_colour)).performClick()
        composeRule.onNodeWithContentDescription(getString(CoreUiR.string.accent_colour_blue)).performClick()

        composeRule.runOnIdle {
            assertTrue(hasReported)
            assertEquals(TEST_ACCENT_COLOR, actualAccentColor)
        }
    }

    @Test
    fun `reports Material You from the Accent colour dialog`() {
        var actualAccentColor: AccentColor? = TEST_ACCENT_COLOR
        setAppearanceContent(
            accentColor = TEST_ACCENT_COLOR,
            onAccentColorSelected = { accentColor -> actualAccentColor = accentColor }
        )

        composeRule.showSettingsLabel(getString(CoreUiR.string.accent_colour)).performClick()
        composeRule.onNode(
            hasText(getString(CoreUiR.string.accent_colour_material_you)) and
                hasText(getString(CoreUiR.string.accent_colour_material_you_summary))
        ).performClick()

        composeRule.runOnIdle { assertEquals(AccentColor.MaterialYou, actualAccentColor) }
    }

    @Test
    fun `reports a valid hex Accent colour from the dialog confirm action`() {
        var actualAccentColor: AccentColor? = null
        setAppearanceContent(onAccentColorSelected = { accentColor -> actualAccentColor = accentColor })

        composeRule.showSettingsLabel(getString(CoreUiR.string.accent_colour)).performClick()
        composeRule.onNode(hasSetTextAction()).performTextInput(INPUT_ACCENT_COLOR_HEX)
        composeRule.onNodeWithText(getString(CoreUiR.string.done)).performClick()

        composeRule.runOnIdle { assertEquals(EXPECTED_ACCENT_COLOR_HEX_VALUE, actualAccentColor) }
    }

    @Test
    fun `reports a valid hex Accent colour from the keyboard Done action`() {
        var actualAccentColor: AccentColor? = null
        setAppearanceContent(onAccentColorSelected = { accentColor -> actualAccentColor = accentColor })

        composeRule.showSettingsLabel(getString(CoreUiR.string.accent_colour)).performClick()
        composeRule.onNode(hasSetTextAction()).performTextInput(INPUT_ACCENT_COLOR_HEX)
        composeRule.onNode(hasSetTextAction()).performImeAction()

        composeRule.runOnIdle { assertEquals(EXPECTED_ACCENT_COLOR_HEX_VALUE, actualAccentColor) }
    }

    @Test
    fun `rejects an invalid hex Accent colour with a message`() {
        var hasReported: Boolean = false
        setAppearanceContent(onAccentColorSelected = { hasReported = true })

        composeRule.showSettingsLabel(getString(CoreUiR.string.accent_colour)).performClick()
        composeRule.onNode(hasSetTextAction()).performTextInput(INVALID_ACCENT_COLOR_HEX)
        composeRule.onNodeWithText(getString(CoreUiR.string.done)).performClick()

        composeRule.onNodeWithText(getString(CoreUiR.string.accent_colour_hex_invalid)).assertIsDisplayed()
        composeRule.runOnIdle { assertFalse(hasReported) }
    }

    @Test
    fun `clears an invalid hex message when a palette Accent colour is chosen`() {
        setAppearanceContent()

        composeRule.showSettingsLabel(getString(CoreUiR.string.accent_colour)).performClick()
        composeRule.onNode(hasSetTextAction()).performTextInput(INVALID_ACCENT_COLOR_HEX)
        composeRule.onNodeWithText(getString(CoreUiR.string.done)).performClick()
        composeRule.onNodeWithText(getString(CoreUiR.string.accent_colour_hex_invalid)).assertIsDisplayed()

        composeRule.onNodeWithContentDescription(getString(CoreUiR.string.accent_colour_blue)).performClick()

        composeRule.onNodeWithText(getString(CoreUiR.string.accent_colour_hex_invalid)).assertDoesNotExist()
    }

    @Test
    fun `resets the Appearance settings only after the user confirms`() {
        var actualResets = 0
        setAppearanceContent(onResetAppearance = { actualResets++ })

        assertResetRunsOnlyAfterConfirming(title = getString(R.string.reset_appearance), actualResets = { actualResets })
    }

    @Test
    fun `shows the App List order choices and reports the chosen order`() {
        val expectedOrder: AppListOrder = AppListOrder.ALPHABETICAL
        var actualOrder: AppListOrder? = null
        setAppearanceContent(
            appListOrder = AppListOrder.MOST_USED,
            onAppListOrderSelected = { order -> actualOrder = order }
        )

        composeRule.showSettingsLabel(getString(R.string.app_list_order_most_used))
        composeRule.onNodeWithText(getString(R.string.app_list_order_alphabetical)).assertIsDisplayed()
        composeRule.onNodeWithText(getString(R.string.app_list_order_most_used)).assertIsDisplayed().assertIsSelected()
        composeRule.onNodeWithText(getString(R.string.app_list_order_recently_used)).assertIsDisplayed()

        composeRule.onNodeWithText(getString(R.string.app_list_order_alphabetical)).performClick()

        composeRule.runOnIdle { assertEquals(expectedOrder, actualOrder) }
    }

    @Test
    fun `hides Rank Folders by use while the App List order is Alphabetical`() {
        setAppearanceContent(appListOrder = AppListOrder.ALPHABETICAL)

        composeRule.onNodeWithText(getString(R.string.rank_folders_by_use)).assertDoesNotExist()
    }

    @Test
    fun `shows Rank Folders by use for a usage mode and reports its change`() {
        assertSwitchRow(
            title = getString(R.string.rank_folders_by_use),
            checked = true,
            setContent = { onCheckedChange ->
                setAppearanceContent(
                    appListOrder = AppListOrder.RECENTLY_USED,
                    rankFoldersByUse = true,
                    onRankFoldersByUseChange = onCheckedChange
                )
            }
        )
    }

    @Test
    fun `shows Show Recently installed with its derived window and reports its change`() {
        assertSwitchRow(
            title = getString(R.string.show_recently_installed),
            summary = getString(R.string.show_recently_installed_summary, RECENT_INSTALL_WINDOW_DAYS),
            checked = false,
            setContent = { onCheckedChange ->
                setAppearanceContent(showRecentlyInstalled = false, onShowRecentlyInstalledChange = onCheckedChange)
            }
        )
    }

    @Test
    fun `shows Rotate Home off by default on a phone`() {
        assertSwitchRow(
            title = getString(R.string.rotate_home),
            checked = false,
            setContent = { onCheckedChange ->
                setAppearanceContent(
                    smallestScreenWidthDp = 411,
                    onRotateHomeChange = onCheckedChange
                )
            }
        )
    }

    @Test
    fun `shows Rotate Home on by default at 600dp`() {
        assertSwitchRow(
            title = getString(R.string.rotate_home),
            checked = true,
            setContent = { onCheckedChange ->
                setAppearanceContent(
                    smallestScreenWidthDp = 600,
                    onRotateHomeChange = onCheckedChange
                )
            }
        )
    }

    @Test
    fun `keeps a stored Rotate Home off choice toggleable on Android 15 large screens`() {
        assertSwitchRow(
            title = getString(R.string.rotate_home),
            checked = false,
            setContent = { onCheckedChange ->
                setAppearanceContent(
                    rotateHome = false,
                    smallestScreenWidthDp = 600,
                    onRotateHomeChange = onCheckedChange
                )
            }
        )
    }

    @Test
    @Config(sdk = [TEST_SDK_36])
    fun `keeps Rotate Home toggleable on Android 16 phone-sized screens`() {
        assertSwitchRow(
            title = getString(R.string.rotate_home),
            checked = false,
            setContent = { onCheckedChange ->
                setAppearanceContent(
                    rotateHome = false,
                    smallestScreenWidthDp = 411,
                    onRotateHomeChange = onCheckedChange
                )
            }
        )
    }

    @Test
    @Config(sdk = [TEST_SDK_36])
    fun `exposes Rotate Home as on and disabled with its summary on Android 16 large screens`() {
        val inputTitle: String = getString(R.string.rotate_home)
        val inputSummary: String = getString(R.string.rotate_home_forced_summary)
        setAppearanceContent(
            rotateHome = false,
            smallestScreenWidthDp = 600
        )
        composeRule.showSettingsLabel(inputTitle)

        composeRule.onNode(hasText(inputTitle) and hasText(inputSummary))
            .assertIsDisplayed()
            .assertIsOn()
            .assertIsNotEnabled()
    }

    @Test
    fun `shows Rail haptics with its summary and reports its change`() {
        assertSwitchRow(
            title = getString(R.string.rail_haptics),
            summary = getString(R.string.rail_haptics_summary),
            checked = true,
            setContent = { onCheckedChange ->
                setAppearanceContent(railHaptics = true, onRailHapticsChange = onCheckedChange)
            }
        )
    }

    @Test
    fun `shows Show Rail with its summary and reports its change`() {
        assertSwitchRow(
            title = getString(R.string.show_rail),
            summary = getString(R.string.show_rail_summary),
            checked = true,
            setContent = { onCheckedChange ->
                setAppearanceContent(showRail = true, onShowRailChange = onCheckedChange)
            }
        )
    }

    @Test
    fun `shows Suggest often-used Apps with its summary and reports its change`() {
        assertSwitchRow(
            title = getString(R.string.suggest_often_used_apps),
            summary = getString(R.string.suggest_often_used_apps_summary),
            checked = true,
            setContent = { onCheckedChange ->
                setAppearanceContent(suggestOftenUsedApps = true, onSuggestOftenUsedAppsChange = onCheckedChange)
            }
        )
    }

    @Test
    fun `resets custom icons only after the user confirms`() {
        var actualResets = 0
        setAppearanceContent(onResetCustomIcons = { actualResets++ })

        assertResetRunsOnlyAfterConfirming(title = getString(R.string.reset_custom_icons), actualResets = { actualResets })
    }

    @Test
    fun `shows Reset stopped suggestions and resets only after the user confirms when a suggestion is stopped`() {
        var actualResets = 0
        setAppearanceContent(hasStoppedSuggestions = true, onResetStoppedSuggestions = { actualResets++ })

        assertResetRunsOnlyAfterConfirming(title = getString(R.string.reset_stopped_suggestions), actualResets = { actualResets })
    }

    @Test
    fun `hides Reset stopped suggestions when nothing is stopped`() {
        setAppearanceContent(hasStoppedSuggestions = false)

        composeRule.onNodeWithText(getString(R.string.reset_stopped_suggestions)).assertDoesNotExist()
    }

    /**
     * Asserts the destructive row [title] resets nothing when dismissed and resets once when confirmed,
     * reading resets with [actualResets].
     */
    private fun assertResetRunsOnlyAfterConfirming(title: String, actualResets: () -> Int) {
        val confirmButton: SemanticsMatcher = hasText(title) and hasAnyAncestor(isDialog())
        composeRule.showSettingsLabel(title)

        composeRule.onNodeWithText(title).performClick()
        composeRule.onNodeWithText(getString(CoreUiR.string.cancel)).performClick()
        composeRule.runOnIdle { assertEquals(0, actualResets()) }
        composeRule.onNodeWithText(title).performClick()
        composeRule.onNode(confirmButton).performClick()

        composeRule.runOnIdle { assertEquals(1, actualResets()) }
        composeRule.onNode(confirmButton).assertDoesNotExist()
    }

    /** Asserts the switch row [title] shows [summary] and reports the opposite of [checked] when clicked. */
    private fun assertSwitchRow(
        title: String,
        summary: String? = null,
        checked: Boolean,
        setContent: (onCheckedChange: (Boolean) -> Unit) -> Unit
    ) {
        var actualEnabled: Boolean? = null
        setContent { enabled -> actualEnabled = enabled }

        composeRule.showSettingsLabel(title)
        summary?.let { text -> composeRule.onNodeWithText(text).assertIsDisplayed() }
        composeRule.onNodeWithText(title).performClick()

        composeRule.runOnIdle { assertEquals(!checked, actualEnabled) }
    }

    /**
     * Asserts the single-choice row [title] marks [selectedLabel] as chosen, offers [optionLabel]
     * and reports [expectedValue] when it is picked.
     */
    private fun <T> assertSingleChoiceRow(
        title: String,
        selectedLabel: String,
        optionLabel: String,
        expectedValue: T,
        setContent: (onSelected: (T) -> Unit) -> Unit
    ) {
        var actualValue: T? = null
        setContent { value -> actualValue = value }

        composeRule.showSettingsLabel(title)
        composeRule.onNode(hasText(title) and hasClickAction()).performClick()
        composeRule.onNode(hasText(selectedLabel) and hasAnyAncestor(isDialog())).assertIsSelected()
        composeRule.onNode(hasText(optionLabel) and hasAnyAncestor(isDialog())).performClick()

        composeRule.runOnIdle { assertEquals(expectedValue, actualValue) }
    }

    /** Asserts the Font row [title] shows the system font and the load-failure message after [setContent]. */
    private fun assertUnavailableFontRow(title: String, setContent: () -> Unit) {
        setContent()

        composeRule.showSettingsLabel(title)
        // The Icon shape row also reads "System default", so take the first match: the Font rows compose first.
        composeRule.onAllNodesWithText(getString(CoreUiR.string.system_default))[0].assertIsDisplayed()
        composeRule.showSettingsLabel(getString(CoreUiR.string.font_unavailable))
    }

    private fun setAppearanceContent(
        isAppearanceLoaded: Boolean = true,
        themeMode: ThemeMode = ThemeMode.DARK,
        textColor: TextColor = TextColor.DEFAULT,
        textSize: TextSize = TextSize.DEFAULT,
        iconSize: IconSize = IconSize.DEFAULT,
        hideStatusBar: Boolean = false,
        dimLevel: DimLevel = DimLevel.DEFAULT,
        font: ChosenFont = ChosenFont(fontId = FontId.SYSTEM, isUnavailable = false),
        twoFontMode: Boolean = false,
        decorativeFont: ChosenFont = ChosenFont(fontId = FontId.SYSTEM, isUnavailable = false),
        importedFonts: List<ImportedFont>? = emptyList(),
        fontImportFailure: FontImportFailure? = null,
        accentColor: AccentColor = AccentColor.MaterialYou,
        appListOrder: AppListOrder = AppListOrder.RECENTLY_USED,
        rankFoldersByUse: Boolean = true,
        showRecentlyInstalled: Boolean = false,
        railHaptics: Boolean = true,
        showRail: Boolean = true,
        suggestOftenUsedApps: Boolean = true,
        rotateHome: Boolean? = null,
        smallestScreenWidthDp: Int = 411,
        hasStoppedSuggestions: Boolean = false,
        iconShape: IconShape = IconShape.SYSTEM_DEFAULT,
        reshapeOldIcons: Boolean = true,
        iconStyle: IconStyle = IconStyle.ICONS,
        dotColor: DotColor = DotColor.DOMINANT,
        autoFill: Boolean = false,
        selectedIconPack: IconPack = IconPack.SystemIconPack,
        onThemeModeSelected: (ThemeMode) -> Unit = {},
        onIconShapeSelected: (IconShape) -> Unit = {},
        onReshapeOldIconsChange: (Boolean) -> Unit = {},
        onIconStyleSelected: (IconStyle) -> Unit = {},
        onDotColorSelected: (DotColor) -> Unit = {},
        onAutoFillChange: (Boolean) -> Unit = {},
        onTextColorSelected: (TextColor) -> Unit = {},
        onTextSizeChange: (TextSize) -> Unit = {},
        onIconSizeSelected: (IconSize) -> Unit = {},
        onHideStatusBarChange: (Boolean) -> Unit = {},
        onDimLevelChange: (DimLevel) -> Unit = {},
        onFontSelected: (FontId) -> Unit = {},
        onTwoFontModeChange: (Boolean) -> Unit = {},
        onDecorativeFontSelected: (FontId) -> Unit = {},
        onRemoveImportedFont: (ImportedFont) -> Unit = {},
        onAccentColorSelected: (AccentColor) -> Unit = {},
        onAppListOrderSelected: (AppListOrder) -> Unit = {},
        onRankFoldersByUseChange: (Boolean) -> Unit = {},
        onShowRecentlyInstalledChange: (Boolean) -> Unit = {},
        onRailHapticsChange: (Boolean) -> Unit = {},
        onShowRailChange: (Boolean) -> Unit = {},
        onSuggestOftenUsedAppsChange: (Boolean) -> Unit = {},
        onRotateHomeChange: (Boolean) -> Unit = {},
        onResetAppearance: () -> Unit = {},
        onResetCustomIcons: () -> Unit = {},
        onResetStoppedSuggestions: () -> Unit = {}
    ) {
        composeRule.setContent {
            CompositionLocalProvider(LocalResolvedAppearance provides createResolvedAppearance()) {
                SettingsAppearanceScreen(
                    iconPacks = setOf(IconPack.SystemIconPack),
                    selectedIconPack = selectedIconPack,
                    iconSettings = IconsSectionSettings(
                        iconShape = iconShape,
                        reshapeOldIcons = reshapeOldIcons,
                        iconStyle = iconStyle,
                        dotColor = dotColor,
                        autoFill = autoFill
                    ),
                    appearance = AppearanceUiState(
                        settings = AppearanceSettings(
                            themeMode = themeMode,
                            textColor = textColor,
                            textSize = textSize,
                            iconSize = iconSize,
                            hideStatusBar = hideStatusBar,
                            dimLevel = dimLevel,
                            twoFontMode = twoFontMode
                        ).withAccentColor(accentColor),
                        fonts = importedFonts?.let { fonts: List<ImportedFont> ->
                            FontsUiState(font = font, decorativeFont = decorativeFont, importedFonts = fonts)
                        },
                        fontImportFailure = fontImportFailure
                    ).takeIf { isAppearanceLoaded },
                    railSide = RailSide.DEFAULT,
                    scrubEdges = ScrubEdges.DEFAULT,
                    appListOrder = appListOrder,
                    rankFoldersByUse = rankFoldersByUse,
                    showRecentlyInstalled = showRecentlyInstalled,
                    railHaptics = railHaptics,
                    showRail = showRail,
                    suggestOftenUsedApps = suggestOftenUsedApps,
                    rotateHome = rotateHome,
                    smallestScreenWidthDp = smallestScreenWidthDp,
                    hasStoppedSuggestions = hasStoppedSuggestions,
                    appearanceActions = createAppearanceActions(
                        onThemeModeSelected = onThemeModeSelected,
                        onIconShapeSelected = onIconShapeSelected,
                        onReshapeOldIconsChange = onReshapeOldIconsChange,
                        onIconStyleSelected = onIconStyleSelected,
                        onDotColorSelected = onDotColorSelected,
                        onAutoFillChange = onAutoFillChange,
                        onTextColorSelected = onTextColorSelected,
                        onTextSizeChange = onTextSizeChange,
                        onIconSizeSelected = onIconSizeSelected,
                        onHideStatusBarChange = onHideStatusBarChange,
                        onDimLevelChange = onDimLevelChange,
                        onFontSelected = onFontSelected,
                        onTwoFontModeChange = onTwoFontModeChange,
                        onDecorativeFontSelected = onDecorativeFontSelected,
                        onAccentColorSelected = onAccentColorSelected
                    ),
                    actions = SettingsAppearanceActions(
                        onRemoveImportedFont = onRemoveImportedFont,
                        onResetAppearance = onResetAppearance,
                        onResetCustomIcons = onResetCustomIcons,
                        onAppListOrderSelected = onAppListOrderSelected,
                        onRankFoldersByUseChange = onRankFoldersByUseChange,
                        onShowRecentlyInstalledChange = onShowRecentlyInstalledChange,
                        onRailHapticsChange = onRailHapticsChange,
                        onShowRailChange = onShowRailChange,
                        onSuggestOftenUsedAppsChange = onSuggestOftenUsedAppsChange,
                        onRotateHomeChange = onRotateHomeChange,
                        onResetStoppedSuggestions = onResetStoppedSuggestions,
                        onRailSideSelected = {},
                        onScrubEdgesSelected = {}
                    )
                )
            }
        }
    }

    private fun setFolderActionsContent() {
        composeRule.setContent {
            RowTestContent {
                FolderActionsRows()
            }
        }
    }

    @Composable
    private fun FolderActionsRows() {
        FolderActionsContent(
            row = inputFolder,
            onRenameClick = {},
            onIconChange = {},
            onEditContents = {},
            onOnHomeChange = {},
            onDeleteClick = {}
        )
    }
}

private fun createAppearanceActions(
    onThemeModeSelected: (ThemeMode) -> Unit = {},
    onIconShapeSelected: (IconShape) -> Unit = {},
    onReshapeOldIconsChange: (Boolean) -> Unit = {},
    onIconStyleSelected: (IconStyle) -> Unit = {},
    onDotColorSelected: (DotColor) -> Unit = {},
    onAutoFillChange: (Boolean) -> Unit = {},
    onTextColorSelected: (TextColor) -> Unit = {},
    onTextSizeChange: (TextSize) -> Unit = {},
    onIconSizeSelected: (IconSize) -> Unit = {},
    onHideStatusBarChange: (Boolean) -> Unit = {},
    onDimLevelChange: (DimLevel) -> Unit = {},
    onFontSelected: (FontId) -> Unit = {},
    onTwoFontModeChange: (Boolean) -> Unit = {},
    onDecorativeFontSelected: (FontId) -> Unit = {},
    onAccentColorSelected: (AccentColor) -> Unit = {}
): IAppearanceActions = object : IAppearanceActions {
    override fun setThemeMode(themeMode: ThemeMode) = onThemeModeSelected(themeMode)

    override fun setAccentColor(accentColor: AccentColor) = onAccentColorSelected(accentColor)

    override fun setTextColor(textColor: TextColor) = onTextColorSelected(textColor)

    override fun setTextSize(textSize: TextSize) = onTextSizeChange(textSize)

    override fun setIconSize(iconSize: IconSize) = onIconSizeSelected(iconSize)

    override fun setHideStatusBar(hideStatusBar: Boolean) = onHideStatusBarChange(hideStatusBar)

    override fun setDimLevel(dimLevel: DimLevel) = onDimLevelChange(dimLevel)

    override fun setFont(fontId: FontId) = onFontSelected(fontId)

    override fun importFont(uri: Uri) = error("Unexpected font import")

    override fun setTwoFontMode(enabled: Boolean) = onTwoFontModeChange(enabled)

    override fun setDecorativeFont(fontId: FontId) = onDecorativeFontSelected(fontId)

    override fun setIconPack(iconPack: IconPack) = error("Unexpected Icon pack choice")

    override fun setIconShape(iconShape: IconShape) = onIconShapeSelected(iconShape)

    override fun setReshapeOldIcons(enabled: Boolean) = onReshapeOldIconsChange(enabled)

    override fun setIconStyle(iconStyle: IconStyle) = onIconStyleSelected(iconStyle)

    override fun setDotColor(dotColor: DotColor) = onDotColorSelected(dotColor)

    override fun setAutoFill(enabled: Boolean) = onAutoFillChange(enabled)
}
