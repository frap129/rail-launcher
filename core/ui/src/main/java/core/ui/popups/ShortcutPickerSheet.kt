package core.ui.popups

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.toggleable
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material3.Checkbox
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.snapshots.SnapshotStateList
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import coil3.compose.AsyncImage
import compose.icons.FontAwesomeIcons
import compose.icons.fontawesomeicons.Solid
import compose.icons.fontawesomeicons.solid.ChevronDown
import compose.icons.fontawesomeicons.solid.ChevronUp
import core.data.shortcuts.AppShortcuts
import core.data.shortcuts.ShortcutLaunchable
import core.data.shortcuts.ShortcutsResult
import core.ui.R
import core.ui.composables.LaunchableGroupHeader
import core.ui.composables.sheetHorizontalPadding
import core.ui.composables.sheetVerticalPadding
import core.ui.layout.UNAVAILABLE_ALPHA
import core.ui.layout.compactIconSize

private val pickerShortcutRowStartPadding = sheetHorizontalPadding + pickerRowIconSize + pickerRowIconGap

/** Whether the Shortcut picker collects several Shortcuts to confirm or chooses one at once. */
sealed interface ShortcutPickerMode {
    /** Toggles Shortcuts and confirms the chosen ones together. */
    data class Multiple(val onConfirm: (selectedInOrder: List<String>) -> Unit) : ShortcutPickerMode

    /** Chooses one Shortcut as soon as it is tapped. */
    data class Single(val onSelect: (shortcutKey: String) -> Unit) : ShortcutPickerMode
}

/** The full-height sheet for choosing Shortcuts, shared by Pop-up editing and Tap action selection. */
@Composable
fun ShortcutPickerSheet(
    state: ShortcutPickerState.Picking,
    onRequestHomeRole: () -> Unit,
    mode: ShortcutPickerMode,
    onDismiss: () -> Unit
) {
    val presentation: ShortcutPickerPresentation = when (mode) {
        is ShortcutPickerMode.Multiple -> {
            val checkedKeys: SnapshotStateList<String> = remember(state.selectedKeys) {
                mutableStateListOf<String>().apply { addAll(state.selectedKeys) }
            }
            ShortcutPickerPresentation(
                title = stringResource(R.string.add_shortcuts),
                titleAction = PopupSheetTitleAction(
                    label = stringResource(R.string.add),
                    onClick = { mode.onConfirm(checkedKeys.toList()) }
                ),
                selection = ShortcutPickerSelection(
                    isSelected = { key -> key in checkedKeys },
                    onShortcutClick = { key ->
                        if (key in checkedKeys) {
                            checkedKeys.remove(key)
                        } else {
                            checkedKeys.add(key)
                        }
                    },
                    rowModifier = { isSelected, onClick ->
                        Modifier.toggleable(value = isSelected, role = Role.Checkbox, onValueChange = { onClick() })
                    },
                    trailingContent = { isSelected -> Checkbox(checked = isSelected, onCheckedChange = null) }
                )
            )
        }

        is ShortcutPickerMode.Single -> ShortcutPickerPresentation(
            title = stringResource(R.string.shortcuts),
            titleAction = null,
            selection = ShortcutPickerSelection(
                isSelected = { key -> key in state.selectedKeys },
                onShortcutClick = mode.onSelect,
                rowModifier = { isSelected, onClick ->
                    Modifier.selectable(selected = isSelected, role = Role.RadioButton, onClick = onClick)
                },
                trailingContent = { isSelected ->
                    if (isSelected) {
                        Icon(imageVector = Icons.Default.Check, contentDescription = null, modifier = Modifier.size(compactIconSize))
                    }
                }
            )
        )
    }
    val expandedApps: SnapshotStateList<String> = remember { mutableStateListOf() }
    PopupFullHeightSheet(onDismissRequest = onDismiss) {
        PopupSheetTitleRow(title = presentation.title, action = presentation.titleAction)
        if (state.shortcutsUnavailable) {
            PopupEmptyState(
                messageResId = R.string.set_rail_as_home_to_add_shortcuts,
                onRequestHomeRole = onRequestHomeRole
            )
        } else {
            LazyColumn(modifier = Modifier.weight(1f)) {
                state.groups.forEachIndexed { groupIndex, group ->
                    item(key = "shortcut-picker-group:$groupIndex") {
                        LaunchableGroupHeader(group = group.launchableGroup, endPadding = sheetHorizontalPadding)
                    }
                    items(items = group.apps, key = { appShortcuts -> "shortcut-picker-app:${appShortcuts.app.key}" }) { appShortcuts ->
                        PickerAppSection(
                            appShortcuts = appShortcuts,
                            selection = presentation.selection,
                            isExpanded = appShortcuts.app.key in expandedApps,
                            onToggleExpanded = {
                                if (appShortcuts.app.key in expandedApps) {
                                    expandedApps.remove(appShortcuts.app.key)
                                } else {
                                    expandedApps.add(appShortcuts.app.key)
                                }
                            }
                        )
                    }
                }
            }
        }
    }
}

private class ShortcutPickerPresentation(val title: String, val titleAction: PopupSheetTitleAction?, val selection: ShortcutPickerSelection)

private class ShortcutPickerSelection(
    val isSelected: (String) -> Boolean,
    val onShortcutClick: (String) -> Unit,
    val rowModifier: (isSelected: Boolean, onClick: () -> Unit) -> Modifier,
    val trailingContent: @Composable (isSelected: Boolean) -> Unit
)

@Composable
private fun PickerAppSection(
    appShortcuts: AppShortcuts,
    selection: ShortcutPickerSelection,
    isExpanded: Boolean,
    onToggleExpanded: () -> Unit
) {
    val result: ShortcutsResult = appShortcuts.result
    val isPaused: Boolean = result is ShortcutsResult.ProfilePaused
    val canExpand: Boolean = result is ShortcutsResult.Available && result.shortcuts.isNotEmpty()
    Column {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier
                .fillMaxWidth()
                .alpha(if (isPaused) UNAVAILABLE_ALPHA else 1f)
                .clickable(enabled = canExpand, onClick = onToggleExpanded)
                .padding(horizontal = sheetHorizontalPadding, vertical = sheetVerticalPadding)
        ) {
            AsyncImage(
                modifier = Modifier.size(pickerRowIconSize),
                model = appShortcuts.app.icon,
                contentDescription = appShortcuts.app.accessibilityName
            )
            Spacer(Modifier.width(pickerRowIconGap))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = appShortcuts.app.name,
                    style = MaterialTheme.typography.bodyLarge
                )
                if (isPaused) {
                    Text(
                        text = stringResource(R.string.work_apps_paused),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
            if (canExpand) {
                Icon(
                    imageVector = if (isExpanded) FontAwesomeIcons.Solid.ChevronUp else FontAwesomeIcons.Solid.ChevronDown,
                    contentDescription = null,
                    modifier = Modifier.size(compactIconSize)
                )
            }
        }
        if (isExpanded && result is ShortcutsResult.Available) {
            result.shortcuts.forEach { shortcut -> PickerShortcutRow(shortcut = shortcut, selection = selection) }
        }
    }
}

@Composable
private fun PickerShortcutRow(shortcut: ShortcutLaunchable, selection: ShortcutPickerSelection) {
    val isSelected: Boolean = selection.isSelected(shortcut.key)
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier
            .fillMaxWidth()
            .then(selection.rowModifier(isSelected) { selection.onShortcutClick(shortcut.key) })
            .padding(
                start = pickerShortcutRowStartPadding,
                end = sheetHorizontalPadding,
                top = sheetVerticalPadding,
                bottom = sheetVerticalPadding
            )
    ) {
        AsyncImage(
            modifier = Modifier.size(compactIconSize),
            model = shortcut.icon,
            contentDescription = null
        )
        Spacer(Modifier.width(pickerRowIconGap))
        PopupShortcutLabel(shortcut = shortcut, modifier = Modifier.weight(1f))
        selection.trailingContent(isSelected)
    }
}
