package core.ui.settings

import androidx.annotation.StringRes
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Card
import androidx.compose.material3.CardColors
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.Icon
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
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
import core.data.icons.model.DotColor
import core.data.icons.model.IconPack
import core.data.icons.model.IconShape
import core.data.icons.model.IconStyle
import core.ui.R as CoreUiR
import core.ui.composables.SettingsChoiceRow
import core.ui.composables.SettingsErrorText
import core.ui.composables.SettingsSwitchRow

/** The Icons section's settings a Theme owns besides its Icon pack. */
data class IconsSectionSettings(
    val iconShape: IconShape,
    val reshapeOldIcons: Boolean,
    val iconStyle: IconStyle,
    val dotColor: DotColor,
    val autoFill: Boolean
)

@StringRes
fun IconShape.labelResource(): Int = when (this) {
    IconShape.SYSTEM_DEFAULT -> CoreUiR.string.system_default
    IconShape.CIRCLE -> CoreUiR.string.icon_shape_circle
    IconShape.SQUIRCLE -> CoreUiR.string.icon_shape_squircle
    IconShape.ROUNDED_SQUARE -> CoreUiR.string.icon_shape_rounded_square
    IconShape.SQUARE -> CoreUiR.string.icon_shape_square
}

@StringRes
fun IconStyle.labelResource(): Int = when (this) {
    IconStyle.ICONS -> CoreUiR.string.icon_style_icons
    IconStyle.DOTS -> CoreUiR.string.icon_style_dots
}

@StringRes
fun DotColor.labelResource(): Int = when (this) {
    DotColor.DOMINANT -> CoreUiR.string.dot_color_dominant
    DotColor.ACCENT -> CoreUiR.string.dot_color_accent
}

/** Adds the Icon pack, Icon style, Dot colour, Icon shape, Reshape old icons and Auto-fill rows to this LazyColumn. */
fun LazyListScope.themeIconItems(
    iconPacks: Set<IconPack>,
    selectedIconPack: IconPack,
    settings: IconsSectionSettings,
    actions: IAppearanceActions,
    isSelectedIconPackUnavailable: Boolean = false
) {
    item {
        IconPackRow(
            iconPacks = iconPacks,
            selectedIconPack = selectedIconPack,
            onIconPackSelected = actions::setIconPack,
            isUnavailable = isSelectedIconPackUnavailable
        )
    }
    item {
        SettingsChoiceRow(
            title = stringResource(CoreUiR.string.icon_style),
            selected = settings.iconStyle,
            options = IconStyle.entries,
            label = { style -> stringResource(style.labelResource()) },
            onSelect = actions::setIconStyle
        )
    }
    if (settings.iconStyle == IconStyle.DOTS) {
        item {
            SettingsChoiceRow(
                title = stringResource(CoreUiR.string.dot_color),
                selected = settings.dotColor,
                options = DotColor.entries,
                label = { color -> stringResource(color.labelResource()) },
                onSelect = actions::setDotColor
            )
        }
    } else {
        item {
            SettingsChoiceRow(
                title = stringResource(CoreUiR.string.icon_shape),
                selected = settings.iconShape,
                options = IconShape.entries,
                label = { shape -> stringResource(shape.labelResource()) },
                onSelect = actions::setIconShape
            )
        }
        item {
            SettingsSwitchRow(
                title = stringResource(CoreUiR.string.reshape_old_icons),
                checked = settings.reshapeOldIcons,
                supportingText = stringResource(CoreUiR.string.reshape_old_icons_summary),
                onCheckedChange = actions::setReshapeOldIcons
            )
        }
        if (selectedIconPack is IconPack.CustomIconPack) {
            item {
                SettingsSwitchRow(
                    title = stringResource(CoreUiR.string.auto_fill),
                    checked = settings.autoFill,
                    supportingText = stringResource(CoreUiR.string.auto_fill_summary),
                    onCheckedChange = actions::setAutoFill
                )
            }
        }
    }
}

@Composable
private fun IconPackRow(
    iconPacks: Set<IconPack>,
    selectedIconPack: IconPack,
    onIconPackSelected: (IconPack) -> Unit,
    isUnavailable: Boolean
) {
    Column {
        val theme: ColorScheme = MaterialTheme.colorScheme
        val state: MenuState = rememberMenuState(expanded = false)
        Menu(state = state) {
            MenuButton {
                ListItem(
                    headlineContent = { Text(stringResource(CoreUiR.string.icon_pack)) },
                    supportingContent = { Text(selectedIconPack.name) },
                    leadingContent = {
                        Icon(
                            modifier = Modifier.size(64.dp).padding(16.dp),
                            imageVector = FontAwesomeIcons.Solid.Icons,
                            contentDescription = stringResource(CoreUiR.string.icon_pack)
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
        if (isUnavailable) {
            SettingsErrorText(text = stringResource(CoreUiR.string.icon_pack_unavailable))
        }
    }
}
