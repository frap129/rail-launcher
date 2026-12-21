package core.ui.settings

import android.net.Uri
import androidx.annotation.StringRes
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import core.data.appearance.AccentColor
import core.data.appearance.AppearanceSettings
import core.data.appearance.DimLevel
import core.data.appearance.FontId
import core.data.appearance.IconSize
import core.data.appearance.TextColor
import core.data.appearance.TextSize
import core.data.appearance.ThemeMode
import core.data.fonts.ImportedFont
import core.data.icons.model.DotColor
import core.data.icons.model.IconPack
import core.data.icons.model.IconShape
import core.data.icons.model.IconStyle
import core.ui.R as CoreUiR
import core.ui.composables.OutlinedText
import core.ui.composables.PercentSettingsRow
import core.ui.composables.SettingsChoiceRow
import core.ui.composables.SettingsSegmentedRow
import core.ui.composables.SettingsSwitchRow
import core.ui.composables.WallpaperScrim
import core.ui.composables.settingsContentPadding
import core.ui.theme.ProvideLauncherTextColor

private val dimWallpaperPreviewMinHeight: Dp = 72.dp
private val dimWallpaperPreviewVerticalPadding: Dp = 8.dp
private val dimWallpaperPreviewLabelStartPadding: Dp = 20.dp
const val DIM_WALLPAPER_PREVIEW_TEST_TAG: String = "dimWallpaperPreview"

/** The Appearance and Icon settings a host changes. */
interface IAppearanceActions {
    fun setThemeMode(themeMode: ThemeMode)
    fun setAccentColor(accentColor: AccentColor)
    fun setTextColor(textColor: TextColor)
    fun setTextSize(textSize: TextSize)
    fun setIconSize(iconSize: IconSize)
    fun setHideStatusBar(hideStatusBar: Boolean)
    fun setDimLevel(dimLevel: DimLevel)
    fun setFont(fontId: FontId)
    fun importFont(uri: Uri)
    fun setTwoFontMode(enabled: Boolean)
    fun setDecorativeFont(fontId: FontId)
    fun setIconPack(iconPack: IconPack)
    fun setIconShape(iconShape: IconShape)
    fun setReshapeOldIcons(enabled: Boolean)
    fun setIconStyle(iconStyle: IconStyle)
    fun setDotColor(dotColor: DotColor)
    fun setAutoFill(enabled: Boolean)
}

@StringRes
fun ThemeMode.labelResource(): Int = when (this) {
    ThemeMode.SYSTEM -> CoreUiR.string.theme_mode_system
    ThemeMode.LIGHT -> CoreUiR.string.theme_mode_light
    ThemeMode.DARK -> CoreUiR.string.theme_mode_dark
}

@StringRes
fun TextColor.labelResource(): Int = when (this) {
    TextColor.AUTOMATIC -> CoreUiR.string.text_colour_automatic
    TextColor.WHITE -> CoreUiR.string.text_colour_white
    TextColor.BLACK -> CoreUiR.string.text_colour_black
}

@StringRes
fun IconSize.labelResource(): Int = when (this) {
    IconSize.SMALL -> CoreUiR.string.size_small
    IconSize.DEFAULT -> CoreUiR.string.size_default
    IconSize.LARGE -> CoreUiR.string.size_large
    IconSize.EXTRA_LARGE -> CoreUiR.string.size_extra_large
}

/** Adds the Appearance rows a Theme owns to this LazyColumn. */
fun LazyListScope.themeAppearanceItems(
    settings: AppearanceSettings,
    fonts: FontsUiState?,
    fontImportFailure: FontImportFailure?,
    actions: IAppearanceActions,
    onRemoveImportedFont: ((ImportedFont) -> Unit)? = null
) {
    item {
        SettingsChoiceRow(
            title = stringResource(CoreUiR.string.theme_mode),
            selected = settings.themeMode,
            options = ThemeMode.entries,
            label = { mode -> stringResource(mode.labelResource()) },
            onSelect = actions::setThemeMode
        )
    }
    item {
        AccentColorRow(
            accentColor = settings.accentColor,
            onAccentColorSelected = actions::setAccentColor
        )
    }
    item {
        SettingsSegmentedRow(
            title = stringResource(CoreUiR.string.text_colour),
            options = TextColor.entries,
            selected = settings.textColor,
            onSelect = actions::setTextColor,
            label = { colour -> stringResource(colour.labelResource()) }
        )
    }
    item {
        PercentSettingsRow(
            title = stringResource(CoreUiR.string.text_size),
            valueLabel = stringResource(CoreUiR.string.percent_value, settings.textSize.percent),
            setting = settings.textSize,
            onSettingChange = actions::setTextSize,
            settingFromPercent = ::TextSize
        )
    }
    item {
        SettingsChoiceRow(
            title = stringResource(CoreUiR.string.icon_size),
            selected = settings.iconSize,
            options = IconSize.entries,
            label = { size -> stringResource(size.labelResource()) },
            onSelect = actions::setIconSize
        )
    }
    item {
        SettingsSwitchRow(
            title = stringResource(CoreUiR.string.hide_status_bar),
            checked = settings.hideStatusBar,
            supportingText = stringResource(CoreUiR.string.hide_status_bar_summary),
            onCheckedChange = actions::setHideStatusBar
        )
    }
    item {
        PercentSettingsRow(
            title = stringResource(CoreUiR.string.dim_wallpaper),
            valueLabel = stringResource(CoreUiR.string.percent_value, settings.dimLevel.percent),
            setting = settings.dimLevel,
            onSettingChange = actions::setDimLevel,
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
    fonts?.let { loadedFonts: FontsUiState ->
        fontItems(
            fonts = loadedFonts,
            fontImportFailure = fontImportFailure,
            onFontSelected = actions::setFont,
            onImportFont = actions::importFont,
            onRemoveImportedFont = onRemoveImportedFont
        )
    }
    item {
        SettingsSwitchRow(
            title = stringResource(CoreUiR.string.two_font_mode),
            checked = settings.twoFontMode,
            supportingText = stringResource(CoreUiR.string.two_font_mode_summary),
            onCheckedChange = actions::setTwoFontMode
        )
    }
    if (settings.twoFontMode && fonts != null) {
        item {
            FontRow(
                title = stringResource(CoreUiR.string.decorative_font),
                fontId = fonts.decorativeFont.fontId,
                isUnavailable = fonts.decorativeFont.isUnavailable,
                importedFonts = fonts.importedFonts,
                onFontSelected = actions::setDecorativeFont
            )
        }
    }
}

/**
 * The Dim wallpaper preview: a hole in the Settings surface that shows the real wallpaper, under
 * the Wallpaper scrim at [dimLevel], with a sample App List row label in the dimmed launcher text
 * colour. It is decorative, so TalkBack reaches the slider instead of the preview.
 */
@Composable
fun DimWallpaperPreview(dimLevel: DimLevel, modifier: Modifier = Modifier) {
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
                    text = stringResource(CoreUiR.string.dim_wallpaper_preview),
                    modifier = Modifier.padding(start = dimWallpaperPreviewLabelStartPadding),
                    style = MaterialTheme.typography.titleMedium
                )
            }
        }
    }
}
