package feature.settings

import android.net.Uri
import android.os.Build
import androidx.annotation.StringRes
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Card
import androidx.compose.material3.CardColors
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.Icon
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import coil3.compose.AsyncImage
import com.composables.core.Menu
import com.composables.core.MenuButton
import com.composables.core.MenuContent
import com.composables.core.MenuItem
import com.composables.core.MenuState
import com.composables.core.rememberMenuState
import compose.icons.FontAwesomeIcons
import compose.icons.fontawesomeicons.Solid
import compose.icons.fontawesomeicons.solid.Icons
import core.data.appearance.AccentColor
import core.data.appearance.AccentColorPalette
import core.data.appearance.AppearanceSettings
import core.data.appearance.DimLevel
import core.data.appearance.FontId
import core.data.appearance.IconSize
import core.data.appearance.TextColor
import core.data.appearance.TextSize
import core.data.appearance.ThemeMode
import core.data.appearance.formatAccentColorHex
import core.data.appearance.parseAccentColorHex
import core.data.fonts.ImportedFont
import core.data.icons.model.DotColor
import core.data.icons.model.IconPack
import core.data.icons.model.IconShape
import core.data.icons.model.IconStyle
import core.data.prefs.AppListOrder
import core.data.prefs.RailSide
import core.data.prefs.ScrubEdges
import core.ui.R as CoreUiR
import core.ui.composables.OutlinedText
import core.ui.composables.PercentSettingsRow
import core.ui.composables.SettingsActionRow
import core.ui.composables.SettingsConfirmedDestructiveRow
import core.ui.composables.SettingsSectionTitle
import core.ui.composables.SettingsSegmentedRow
import core.ui.composables.SettingsSwitchDependency
import core.ui.composables.SettingsSwitchRow
import core.ui.composables.SingleChoiceOption
import core.ui.composables.SingleChoiceRow
import core.ui.composables.SingleChoiceSettingsRow
import core.ui.composables.WallpaperScrim
import core.ui.composables.settingsContentPadding
import core.ui.layout.isRotationForced
import core.ui.layout.minTouchTargetSize
import core.ui.layout.resolveRotateHome
import core.ui.theme.ProvideLauncherTextColor
import core.util.RECENT_INSTALL_WINDOW_DAYS

private val accentColorSwatchPadding: Dp = 4.dp
private val accentColorSwatchGap: Dp = 8.dp
private val accentColorSwatchBorderWidth: Dp = 2.dp
private val dimWallpaperPreviewMinHeight: Dp = 72.dp
private val dimWallpaperPreviewVerticalPadding: Dp = 8.dp
private val dimWallpaperPreviewLabelStartPadding: Dp = 20.dp
private const val ACCENT_COLOR_SWATCHES_PER_ROW: Int = 4
internal const val DIM_WALLPAPER_PREVIEW_TEST_TAG: String = "dimWallpaperPreview"

private data class AccentColorSwatch(val color: AccentColor.Custom, @StringRes val label: Int)

private val accentColorSwatches: List<AccentColorSwatch> = listOf(
    AccentColorSwatch(color = AccentColorPalette.red, label = R.string.accent_colour_red),
    AccentColorSwatch(color = AccentColorPalette.orange, label = R.string.accent_colour_orange),
    AccentColorSwatch(color = AccentColorPalette.yellow, label = R.string.accent_colour_yellow),
    AccentColorSwatch(color = AccentColorPalette.green, label = R.string.accent_colour_green),
    AccentColorSwatch(color = AccentColorPalette.teal, label = R.string.accent_colour_teal),
    AccentColorSwatch(color = AccentColorPalette.blue, label = R.string.accent_colour_blue),
    AccentColorSwatch(color = AccentColorPalette.indigo, label = R.string.accent_colour_indigo),
    AccentColorSwatch(color = AccentColorPalette.purple, label = R.string.accent_colour_purple)
)

/** An Appearance single-choice row: [title] with the chosen option and every option in a dialog. */
@Composable
private fun <T> AppearanceChoiceRow(title: String, selected: T, options: List<T>, label: @Composable (T) -> String, onSelect: (T) -> Unit) {
    SingleChoiceSettingsRow(
        title = title,
        value = label(selected),
        selected = selected,
        options = options.map { option -> SingleChoiceOption(value = option, label = label(option)) },
        onSelect = onSelect
    )
}

/**
 * The Dim wallpaper preview: a hole in the Settings surface that shows the real wallpaper, under
 * the Wallpaper scrim at [dimLevel], with a sample App List row label in the dimmed launcher text
 * colour. It is decorative, so TalkBack reaches the slider instead of the preview.
 */
@Composable
internal fun DimWallpaperPreview(dimLevel: DimLevel, modifier: Modifier = Modifier) {
    Box(modifier = modifier.testTag(DIM_WALLPAPER_PREVIEW_TEST_TAG)) {
        Box(
            modifier = Modifier
                .matchParentSize()
                .drawBehind { drawRect(color = Color.Transparent, blendMode = BlendMode.Clear) }
        )
        Box(
            modifier = Modifier.matchParentSize().clearAndSetSemantics {},
            contentAlignment = Alignment.CenterStart
        ) {
            WallpaperScrim(alpha = dimLevel.fraction)
            ProvideLauncherTextColor(isDimmed = true) {
                OutlinedText(
                    text = stringResource(R.string.dim_wallpaper_preview),
                    modifier = Modifier.padding(start = dimWallpaperPreviewLabelStartPadding),
                    style = MaterialTheme.typography.titleMedium
                )
            }
        }
    }
}

@StringRes
private fun ThemeMode.labelResource(): Int = when (this) {
    ThemeMode.SYSTEM -> R.string.theme_mode_system
    ThemeMode.LIGHT -> R.string.theme_mode_light
    ThemeMode.DARK -> R.string.theme_mode_dark
}

@StringRes
private fun TextColor.labelResource(): Int = when (this) {
    TextColor.AUTOMATIC -> R.string.text_colour_automatic
    TextColor.WHITE -> R.string.text_colour_white
    TextColor.BLACK -> R.string.text_colour_black
}

@StringRes
private fun IconShape.labelResource(): Int = when (this) {
    IconShape.SYSTEM_DEFAULT -> CoreUiR.string.system_default
    IconShape.CIRCLE -> R.string.icon_shape_circle
    IconShape.SQUIRCLE -> R.string.icon_shape_squircle
    IconShape.ROUNDED_SQUARE -> R.string.icon_shape_rounded_square
    IconShape.SQUARE -> R.string.icon_shape_square
}

@StringRes
private fun IconStyle.labelResource(): Int = when (this) {
    IconStyle.ICONS -> R.string.icon_style_icons
    IconStyle.DOTS -> R.string.icon_style_dots
}

@StringRes
private fun DotColor.labelResource(): Int = when (this) {
    DotColor.DOMINANT -> R.string.dot_color_dominant
    DotColor.ACCENT -> R.string.dot_color_accent
}

@StringRes
private fun IconSize.labelResource(): Int = when (this) {
    IconSize.SMALL -> R.string.size_small
    IconSize.DEFAULT -> R.string.size_default
    IconSize.LARGE -> R.string.size_large
    IconSize.EXTRA_LARGE -> R.string.size_extra_large
}

/** What the Appearance screen asks its host to change. */
class SettingsAppearanceActions(
    val onIconPackSelected: (IconPack) -> Unit,
    val onIconShapeSelected: (IconShape) -> Unit,
    val onReshapeOldIconsChange: (Boolean) -> Unit,
    val onIconStyleSelected: (IconStyle) -> Unit,
    val onDotColorSelected: (DotColor) -> Unit,
    val onAutoFillChange: (Boolean) -> Unit,
    val onThemeModeSelected: (ThemeMode) -> Unit,
    val onTextColorSelected: (TextColor) -> Unit,
    val onTextSizeChange: (TextSize) -> Unit,
    val onIconSizeSelected: (IconSize) -> Unit,
    val onHideStatusBarChange: (Boolean) -> Unit,
    val onDimLevelChange: (DimLevel) -> Unit,
    val onFontSelected: (FontId) -> Unit,
    val onTwoFontModeChange: (Boolean) -> Unit,
    val onDecorativeFontSelected: (FontId) -> Unit,
    val onImportFont: (Uri) -> Unit,
    val onRemoveImportedFont: (ImportedFont) -> Unit,
    val onAccentColorSelected: (AccentColor) -> Unit,
    val onResetAppearance: () -> Unit,
    val onResetCustomIcons: () -> Unit,
    val onAppListOrderSelected: (AppListOrder) -> Unit,
    val onRankFoldersByUseChange: (Boolean) -> Unit,
    val onShowRecentlyInstalledChange: (Boolean) -> Unit,
    val onRailHapticsChange: (Boolean) -> Unit,
    val onShowRailChange: (Boolean) -> Unit,
    val onSuggestOftenUsedAppsChange: (Boolean) -> Unit,
    val onRotateHomeChange: (Boolean) -> Unit,
    val onResetStoppedSuggestions: () -> Unit,
    val onRailSideSelected: (RailSide) -> Unit,
    val onScrubEdgesSelected: (ScrubEdges) -> Unit
)

@Composable
fun SettingsAppearanceScreen(
    iconPacks: Set<IconPack>,
    selectedIconPack: IconPack,
    iconShape: IconShape,
    reshapeOldIcons: Boolean,
    iconStyle: IconStyle,
    dotColor: DotColor,
    autoFill: Boolean,
    appearance: AppearanceUiState?,
    railSide: RailSide,
    scrubEdges: ScrubEdges,
    appListOrder: AppListOrder,
    rankFoldersByUse: Boolean,
    showRecentlyInstalled: Boolean,
    railHaptics: Boolean,
    showRail: Boolean,
    suggestOftenUsedApps: Boolean,
    rotateHome: Boolean?,
    smallestScreenWidthDp: Int,
    hasStoppedSuggestions: Boolean,
    actions: SettingsAppearanceActions
) {
    val isRotateHomeForced: Boolean = isRotationForced(
        smallestScreenWidthDp = smallestScreenWidthDp,
        sdkInt = Build.VERSION.SDK_INT
    )
    val isRotateHomeEnabled: Boolean = resolveRotateHome(
        rotateHome = rotateHome,
        smallestScreenWidthDp = smallestScreenWidthDp,
        sdkInt = Build.VERSION.SDK_INT
    )
    LazyColumn(modifier = Modifier.fillMaxSize()) {
        if (appearance != null) {
            appearanceSettingsItems(appearance = appearance, actions = actions)
        }
        item {
            SettingsConfirmedDestructiveRow(
                title = stringResource(R.string.reset_appearance),
                dialogTitle = stringResource(R.string.reset_appearance_title),
                dialogBody = stringResource(R.string.reset_appearance_body),
                onConfirm = actions.onResetAppearance
            )
        }
        item { SettingsSectionTitle(R.string.icons) }
        item {
            IconPackRow(
                iconPacks = iconPacks,
                selectedIconPack = selectedIconPack,
                onIconPackSelected = actions.onIconPackSelected
            )
        }
        item {
            AppearanceChoiceRow(
                title = stringResource(R.string.icon_style),
                selected = iconStyle,
                options = IconStyle.entries,
                label = { style -> stringResource(style.labelResource()) },
                onSelect = actions.onIconStyleSelected
            )
        }
        if (iconStyle == IconStyle.DOTS) {
            item {
                AppearanceChoiceRow(
                    title = stringResource(R.string.dot_color),
                    selected = dotColor,
                    options = DotColor.entries,
                    label = { color -> stringResource(color.labelResource()) },
                    onSelect = actions.onDotColorSelected
                )
            }
        } else {
            item {
                AppearanceChoiceRow(
                    title = stringResource(R.string.icon_shape),
                    selected = iconShape,
                    options = IconShape.entries,
                    label = { shape -> stringResource(shape.labelResource()) },
                    onSelect = actions.onIconShapeSelected
                )
            }
            item {
                SettingsSwitchRow(
                    title = stringResource(R.string.reshape_old_icons),
                    checked = reshapeOldIcons,
                    supportingText = stringResource(R.string.reshape_old_icons_summary),
                    onCheckedChange = actions.onReshapeOldIconsChange
                )
            }
            if (selectedIconPack is IconPack.CustomIconPack) {
                item {
                    SettingsSwitchRow(
                        title = stringResource(R.string.auto_fill),
                        checked = autoFill,
                        supportingText = stringResource(R.string.auto_fill_summary),
                        onCheckedChange = actions.onAutoFillChange
                    )
                }
            }
        }
        item {
            SettingsConfirmedDestructiveRow(
                title = stringResource(R.string.reset_custom_icons),
                dialogTitle = stringResource(R.string.reset_custom_icons_title),
                dialogBody = stringResource(R.string.reset_custom_icons_body),
                onConfirm = actions.onResetCustomIcons
            )
        }
        item {
            SettingsSwitchRow(
                title = stringResource(R.string.rotate_home),
                checked = isRotateHomeEnabled,
                dependency = SettingsSwitchDependency(
                    isMet = !isRotateHomeForced,
                    supportingText = stringResource(R.string.rotate_home_forced_summary)
                ),
                onCheckedChange = actions.onRotateHomeChange
            )
        }
        item {
            SettingsSegmentedRow(
                title = stringResource(R.string.app_list_order),
                options = AppListOrder.entries,
                selected = appListOrder,
                onSelect = actions.onAppListOrderSelected,
                label = { option -> stringResource(option.labelResource()) }
            )
        }
        if (appListOrder != AppListOrder.ALPHABETICAL) {
            item {
                SettingsSwitchRow(
                    title = stringResource(R.string.rank_folders_by_use),
                    checked = rankFoldersByUse,
                    onCheckedChange = actions.onRankFoldersByUseChange
                )
            }
        }
        item {
            SettingsSwitchRow(
                title = stringResource(R.string.show_recently_installed),
                checked = showRecentlyInstalled,
                supportingText = stringResource(R.string.show_recently_installed_summary, RECENT_INSTALL_WINDOW_DAYS),
                onCheckedChange = actions.onShowRecentlyInstalledChange
            )
        }
        item {
            SettingsSwitchRow(
                title = stringResource(R.string.suggest_often_used_apps),
                checked = suggestOftenUsedApps,
                supportingText = stringResource(R.string.suggest_often_used_apps_summary),
                onCheckedChange = actions.onSuggestOftenUsedAppsChange
            )
        }
        if (hasStoppedSuggestions) {
            item {
                SettingsConfirmedDestructiveRow(
                    title = stringResource(R.string.reset_stopped_suggestions),
                    dialogTitle = stringResource(R.string.reset_stopped_suggestions_title),
                    dialogBody = stringResource(R.string.reset_stopped_suggestions_body),
                    onConfirm = actions.onResetStoppedSuggestions
                )
            }
        }
        item { SettingsSectionTitle(R.string.rail) }
        item {
            SettingsSwitchRow(
                title = stringResource(R.string.show_rail),
                checked = showRail,
                supportingText = stringResource(R.string.show_rail_summary),
                onCheckedChange = actions.onShowRailChange
            )
        }
        item {
            RailSideRow(
                railSide = railSide,
                onRailSideSelected = actions.onRailSideSelected
            )
        }
        item {
            ScrubEdgesRow(
                scrubEdges = scrubEdges,
                onScrubEdgesSelected = actions.onScrubEdgesSelected
            )
        }
        item {
            SettingsSwitchRow(
                title = stringResource(R.string.rail_haptics),
                checked = railHaptics,
                supportingText = stringResource(R.string.rail_haptics_summary),
                onCheckedChange = actions.onRailHapticsChange
            )
        }
    }
}

/** The rows of the stored Appearance settings, with the Font rows once the Imported fonts load. */
private fun LazyListScope.appearanceSettingsItems(appearance: AppearanceUiState, actions: SettingsAppearanceActions) {
    val settings: AppearanceSettings = appearance.settings
    item {
        AppearanceChoiceRow(
            title = stringResource(R.string.theme_mode),
            selected = settings.themeMode,
            options = ThemeMode.entries,
            label = { mode -> stringResource(mode.labelResource()) },
            onSelect = actions.onThemeModeSelected
        )
    }
    item {
        AccentColorRow(
            accentColor = settings.accentColor,
            onAccentColorSelected = actions.onAccentColorSelected
        )
    }
    item {
        SettingsSegmentedRow(
            title = stringResource(R.string.text_colour),
            options = TextColor.entries,
            selected = settings.textColor,
            onSelect = actions.onTextColorSelected,
            label = { colour -> stringResource(colour.labelResource()) }
        )
    }
    item {
        PercentSettingsRow(
            title = stringResource(R.string.text_size),
            valueLabel = stringResource(R.string.percent_value, settings.textSize.percent),
            setting = settings.textSize,
            onSettingChange = actions.onTextSizeChange,
            settingFromPercent = ::TextSize
        )
    }
    item {
        AppearanceChoiceRow(
            title = stringResource(R.string.icon_size),
            selected = settings.iconSize,
            options = IconSize.entries,
            label = { size -> stringResource(size.labelResource()) },
            onSelect = actions.onIconSizeSelected
        )
    }
    item {
        SettingsSwitchRow(
            title = stringResource(R.string.hide_status_bar),
            checked = settings.hideStatusBar,
            supportingText = stringResource(R.string.hide_status_bar_summary),
            onCheckedChange = actions.onHideStatusBarChange
        )
    }
    item {
        PercentSettingsRow(
            title = stringResource(R.string.dim_wallpaper),
            valueLabel = stringResource(R.string.percent_value, settings.dimLevel.percent),
            setting = settings.dimLevel,
            onSettingChange = actions.onDimLevelChange,
            settingFromPercent = ::DimLevel
        )
    }
    item {
        DimWallpaperPreview(
            dimLevel = settings.dimLevel,
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = settingsContentPadding, vertical = dimWallpaperPreviewVerticalPadding)
                .heightIn(min = dimWallpaperPreviewMinHeight)
        )
    }
    appearance.fonts?.let { fonts: FontsUiState ->
        fontItems(fonts = fonts, fontImportFailure = appearance.fontImportFailure, actions = actions)
    }
    item {
        SettingsSwitchRow(
            title = stringResource(R.string.two_font_mode),
            checked = settings.twoFontMode,
            supportingText = stringResource(R.string.two_font_mode_summary),
            onCheckedChange = actions.onTwoFontModeChange
        )
    }
    val fonts: FontsUiState? = appearance.fonts
    if (settings.twoFontMode && fonts != null) {
        item {
            FontRow(
                title = stringResource(R.string.decorative_font),
                fontId = fonts.decorativeFont.fontId,
                isUnavailable = fonts.decorativeFont.isUnavailable,
                importedFonts = fonts.importedFonts,
                onFontSelected = actions.onDecorativeFontSelected
            )
        }
    }
}

/** The Font, Import font file and Imported fonts rows. */
private fun LazyListScope.fontItems(fonts: FontsUiState, fontImportFailure: FontImportFailure?, actions: SettingsAppearanceActions) {
    item {
        FontRow(
            title = stringResource(R.string.font),
            fontId = fonts.font.fontId,
            isUnavailable = fonts.font.isUnavailable,
            importedFonts = fonts.importedFonts,
            onFontSelected = actions.onFontSelected
        )
    }
    item {
        ImportFontRow(
            failure = fontImportFailure,
            onImportFont = actions.onImportFont
        )
    }
    if (fonts.importedFonts.isNotEmpty()) {
        item {
            ImportedFontsRow(
                importedFonts = fonts.importedFonts,
                onRemoveFont = actions.onRemoveImportedFont
            )
        }
    }
}

@Composable
private fun AccentColorRow(accentColor: AccentColor, onAccentColorSelected: (AccentColor) -> Unit) {
    var showDialog: Boolean by remember { mutableStateOf(false) }
    val customAccentColor: AccentColor.Custom? = accentColor as? AccentColor.Custom
    val swatch: AccentColorSwatch? = accentColorSwatches.find { candidate -> candidate.color == customAccentColor }
    val value: String = when {
        customAccentColor == null -> stringResource(R.string.accent_colour_material_you)
        swatch != null -> stringResource(swatch.label)
        else -> formatAccentColorHex(customAccentColor)
    }
    SettingsActionRow(
        title = stringResource(R.string.accent_colour),
        value = value,
        onClick = { showDialog = true }
    )
    if (showDialog) {
        AccentColorDialog(
            accentColor = accentColor,
            onAccentColorSelected = onAccentColorSelected,
            onDismiss = { showDialog = false }
        )
    }
}

@Composable
private fun AccentColorDialog(accentColor: AccentColor, onAccentColorSelected: (AccentColor) -> Unit, onDismiss: () -> Unit) {
    var hexText: String by remember(accentColor) {
        mutableStateOf((accentColor as? AccentColor.Custom)?.let(::formatAccentColorHex).orEmpty())
    }
    var isHexInvalid: Boolean by remember { mutableStateOf(false) }
    val selectAccentColor: (AccentColor) -> Unit = { selectedAccentColor ->
        isHexInvalid = false
        onAccentColorSelected(selectedAccentColor)
    }
    val applyHexAndDismiss: () -> Unit = {
        val parsedAccentColor: AccentColor.Custom? = parseAccentColorHex(hexText)
        when {
            hexText.isBlank() -> onDismiss()

            parsedAccentColor == null -> isHexInvalid = true

            else -> {
                selectAccentColor(parsedAccentColor)
                onDismiss()
            }
        }
    }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.accent_colour)) },
        text = {
            Column(modifier = Modifier.verticalScroll(rememberScrollState())) {
                MaterialYouAccentColorRow(
                    isSelected = accentColor == AccentColor.MaterialYou,
                    onClick = { selectAccentColor(AccentColor.MaterialYou) }
                )
                Text(
                    text = stringResource(R.string.accent_colour_palette),
                    modifier = Modifier.padding(top = settingsContentPadding, bottom = accentColorSwatchGap),
                    style = MaterialTheme.typography.titleSmall
                )
                Column(verticalArrangement = Arrangement.spacedBy(accentColorSwatchGap)) {
                    accentColorSwatches.chunked(ACCENT_COLOR_SWATCHES_PER_ROW).forEach { rowSwatches ->
                        Row(horizontalArrangement = Arrangement.spacedBy(accentColorSwatchGap)) {
                            rowSwatches.forEach { swatch ->
                                AccentColorSwatchBox(
                                    swatch = swatch,
                                    isSelected = swatch.color == accentColor,
                                    onClick = { selectAccentColor(swatch.color) }
                                )
                            }
                        }
                    }
                }
                OutlinedTextField(
                    value = hexText,
                    onValueChange = { text ->
                        hexText = text
                        isHexInvalid = false
                    },
                    modifier = Modifier.fillMaxWidth().padding(top = settingsContentPadding),
                    label = { Text(stringResource(R.string.accent_colour_hex)) },
                    isError = isHexInvalid,
                    supportingText = if (isHexInvalid) {
                        {
                            Text(
                                text = stringResource(R.string.accent_colour_hex_invalid),
                                color = MaterialTheme.colorScheme.error
                            )
                        }
                    } else {
                        null
                    },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Ascii, imeAction = ImeAction.Done),
                    keyboardActions = KeyboardActions(onDone = { applyHexAndDismiss() })
                )
            }
        },
        confirmButton = {
            TextButton(onClick = applyHexAndDismiss) {
                Text(stringResource(CoreUiR.string.done))
            }
        }
    )
}

@Composable
private fun MaterialYouAccentColorRow(isSelected: Boolean, onClick: () -> Unit) {
    SingleChoiceRow(isSelected = isSelected, onClick = onClick) {
        Text(stringResource(R.string.accent_colour_material_you))
        Text(
            text = stringResource(R.string.accent_colour_material_you_summary),
            style = MaterialTheme.typography.bodySmall
        )
    }
}

@Composable
private fun AccentColorSwatchBox(swatch: AccentColorSwatch, isSelected: Boolean, onClick: () -> Unit) {
    val label: String = stringResource(swatch.label)
    val selectionModifier: Modifier = if (isSelected) {
        Modifier.border(width = accentColorSwatchBorderWidth, color = MaterialTheme.colorScheme.onSurface, shape = CircleShape)
    } else {
        Modifier
    }
    Box(
        modifier = Modifier
            .size(minTouchTargetSize)
            .selectable(selected = isSelected, role = Role.RadioButton, onClick = onClick)
            .semantics { contentDescription = label }
            .padding(accentColorSwatchPadding)
            .clip(CircleShape)
            .background(color = Color(swatch.color.argb))
            .then(selectionModifier)
    )
}

@Composable
private fun IconPackRow(iconPacks: Set<IconPack>, selectedIconPack: IconPack, onIconPackSelected: (IconPack) -> Unit) {
    val theme: ColorScheme = MaterialTheme.colorScheme
    val state: MenuState = rememberMenuState(expanded = false)
    Menu(state = state) {
        MenuButton {
            ListItem(
                headlineContent = { Text(stringResource(R.string.icon_pack)) },
                supportingContent = { Text(selectedIconPack.name) },
                leadingContent = {
                    Icon(
                        modifier = Modifier.size(64.dp).padding(16.dp),
                        imageVector = FontAwesomeIcons.Solid.Icons,
                        contentDescription = stringResource(R.string.icon_pack)
                    )
                }
            )
        }

        MenuContent(
            modifier = Modifier.padding(horizontal = 16.dp)
        ) {
            Card(
                shape = RoundedCornerShape(16.dp),
                colors = CardColors(
                    containerColor = theme.surfaceVariant,
                    contentColor = theme.onSurfaceVariant,
                    disabledContentColor = theme.onPrimaryContainer,
                    disabledContainerColor = theme.primaryContainer
                )
            ) {
                iconPacks.forEach { iconPack ->
                    MenuItem(onClick = { onIconPackSelected.invoke(iconPack) }) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            AsyncImage(
                                modifier = Modifier.size(64.dp).padding(8.dp),
                                model = iconPack.icon,
                                contentDescription = iconPack.name
                            )
                            Text(
                                modifier = Modifier.padding(end = 16.dp),
                                text = iconPack.name
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun RailSideRow(railSide: RailSide, onRailSideSelected: (RailSide) -> Unit) {
    val isRtl: Boolean = LocalLayoutDirection.current == LayoutDirection.Rtl
    SettingsSwitchRow(
        title = stringResource(R.string.show_rail_on_left),
        checked = railSide.isOnLeft(isRtl = isRtl),
        onCheckedChange = { showOnLeft -> onRailSideSelected(RailSide.forLeft(isOnLeft = showOnLeft, isRtl = isRtl)) }
    )
}

@Composable
private fun ScrubEdgesRow(scrubEdges: ScrubEdges, onScrubEdgesSelected: (ScrubEdges) -> Unit) {
    val isRtl: Boolean = LocalLayoutDirection.current == LayoutDirection.Rtl
    SettingsSegmentedRow(
        title = stringResource(R.string.scrub_edges),
        options = ScrubEdges.entries,
        selected = scrubEdges,
        onSelect = onScrubEdgesSelected,
        label = { option -> stringResource(option.labelResource(isRtl = isRtl)) },
        supportingText = stringResource(R.string.scrub_edges_summary)
    )
}

@StringRes
private fun AppListOrder.labelResource(): Int = when (this) {
    AppListOrder.ALPHABETICAL -> R.string.app_list_order_alphabetical
    AppListOrder.MOST_USED -> R.string.app_list_order_most_used
    AppListOrder.RECENTLY_USED -> R.string.app_list_order_recently_used
}

@StringRes
private fun ScrubEdges.labelResource(isRtl: Boolean): Int = when (this) {
    ScrubEdges.START -> if (isRtl) R.string.scrub_edges_right else R.string.scrub_edges_left
    ScrubEdges.END -> if (isRtl) R.string.scrub_edges_left else R.string.scrub_edges_right
    ScrubEdges.BOTH -> R.string.scrub_edges_both
}
