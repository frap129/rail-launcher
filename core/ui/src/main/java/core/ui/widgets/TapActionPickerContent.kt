package core.ui.widgets

import androidx.annotation.StringRes
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.selection.selectable
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import coil3.compose.AsyncImage
import core.data.icons.model.Icon
import core.data.launchables.LaunchableState
import core.data.launchables.model.Launchable
import core.data.prefs.TapAction
import core.data.search.filterLaunchables
import core.ui.R as CoreUiR
import core.ui.composables.RowLeadingIcon
import core.ui.composables.SheetRow
import core.ui.composables.sheetRowContentInset

private val tapActionLoadingPadding: Dp = 24.dp
private val tapActionLaunchableIconSize: Dp = 40.dp

/** One fixed choice an owner's picker lists above its Launchables. */
data class TapActionFixedChoice(val action: TapAction, @StringRes val label: Int, val leadingIcon: ImageVector? = null)

/** The entry in a Tap action picker that opens the Shortcut picker. */
data class TapActionShortcutEntry(@StringRes val label: Int, val onClick: () -> Unit)

/** The open picker's owner-specific target, Search query and the Launchables its owner offers. */
data class TapActionPickerState<Target>(
    val target: Target,
    val query: String = "",
    val isLoaded: Boolean = false,
    val launchables: List<TapActionLaunchable> = emptyList()
)

/** The open picker's current selection, fixed choices, optional Shortcut picker entry and how to change it. */
data class TapActionPickerUi(
    val selected: TapAction?,
    val fixedChoices: List<TapActionFixedChoice>,
    val onSelect: (TapAction) -> Unit,
    val shortcutEntry: TapActionShortcutEntry? = null
)

data class TapActionLaunchable(val action: TapAction.Launchable, val name: String, val icon: Icon)

/** The open picker state for [target] with the Launchables [state] offers that match [query]. */
fun <Target> createTapActionPickerState(
    target: Target,
    state: LaunchableState,
    query: String,
    offers: (Launchable) -> Boolean
): TapActionPickerState<Target> = TapActionPickerState(
    target = target,
    query = query,
    isLoaded = state.isAppListReady,
    launchables = createTapActionPickerLaunchables(state = state, query = query, offers = offers)
)

/** The picker rows for the Launchables in [state] that [offers] accepts and that match [query]. */
private fun createTapActionPickerLaunchables(
    state: LaunchableState,
    query: String,
    offers: (Launchable) -> Boolean
): List<TapActionLaunchable> =
    filterLaunchables(launchables = state.launchables.filter(offers), query = query).map { launchable: Launchable ->
        TapActionLaunchable(
            action = TapAction.Launchable(key = launchable.key),
            name = launchable.name,
            icon = launchable.icon
        )
    }

/** The Search field and tap action rows an owner offers, on the sheet's container colour. */
@Composable
fun TapActionPickerContent(state: TapActionPickerState<*>, pickerUi: TapActionPickerUi, onQueryChange: (String) -> Unit) {
    Column(modifier = Modifier.fillMaxHeight()) {
        OutlinedTextField(
            value = state.query,
            onValueChange = onQueryChange,
            modifier = Modifier.fillMaxWidth().padding(horizontal = sheetRowContentInset),
            label = { Text(stringResource(CoreUiR.string.search)) },
            trailingIcon = pickerUi.shortcutEntry?.let { entry: TapActionShortcutEntry ->
                {
                    TextButton(onClick = entry.onClick) {
                        Text(stringResource(entry.label))
                    }
                }
            },
            singleLine = true
        )
        LazyColumn(modifier = Modifier.weight(1f)) {
            if (pickerUi.fixedChoices.isNotEmpty()) {
                items(items = pickerUi.fixedChoices) { choice: TapActionFixedChoice ->
                    TapActionRow(
                        label = stringResource(choice.label),
                        selected = pickerUi.selected == choice.action,
                        icon = choice.leadingIcon?.let { leadingIcon: ImageVector ->
                            { RowLeadingIcon(imageVector = leadingIcon) }
                        },
                        onClick = { pickerUi.onSelect(choice.action) }
                    )
                }
                item { HorizontalDivider() }
            }
            if (!state.isLoaded) {
                item {
                    Box(modifier = Modifier.fillMaxWidth().padding(tapActionLoadingPadding), contentAlignment = Alignment.Center) {
                        CircularProgressIndicator()
                    }
                }
            } else {
                items(items = state.launchables, key = { launchable: TapActionLaunchable -> launchable.action.key }) { launchable ->
                    TapActionRow(
                        label = launchable.name,
                        selected = pickerUi.selected == launchable.action,
                        icon = {
                            AsyncImage(
                                modifier = Modifier.size(tapActionLaunchableIconSize),
                                model = launchable.icon,
                                contentDescription = null
                            )
                        },
                        onClick = { pickerUi.onSelect(launchable.action) }
                    )
                }
            }
        }
    }
}

@Composable
private fun TapActionRow(label: String, selected: Boolean, onClick: () -> Unit, icon: (@Composable () -> Unit)? = null) {
    SheetRow(
        modifier = Modifier.selectable(selected = selected, role = Role.RadioButton, onClick = onClick),
        headlineContent = { Text(label) },
        leadingContent = icon,
        trailingContent = if (selected) {
            { Icon(imageVector = Icons.Default.Check, contentDescription = null) }
        } else {
            null
        }
    )
}
