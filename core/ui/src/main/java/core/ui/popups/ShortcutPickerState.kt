package core.ui.popups

import core.data.apps.model.App
import core.data.launchables.LaunchableState
import core.data.launchables.model.LaunchableGroup
import core.data.popups.resolveLaunchables
import core.data.shortcuts.AppShortcuts
import core.data.shortcuts.ShortcutsResult

/** One App List group in the Shortcut picker. */
data class ShortcutPickerGroup(val launchableGroup: LaunchableGroup.Listed, val apps: List<AppShortcuts>)

/** Whether the Add shortcuts picker is showing and, when it is, its candidates and checked items. */
sealed interface ShortcutPickerState {
    data object Closed : ShortcutPickerState

    data class Picking(val groups: List<ShortcutPickerGroup>, val selectedKeys: Set<String>, val shortcutsUnavailable: Boolean) :
        ShortcutPickerState
}

/**
 * The Shortcut picker state for [appsWithShortcuts] resolved against [launchableState], omitting
 * the App at [ownerKey] when given, with [selectedKeys] already checked or selected.
 */
fun createShortcutPickerState(
    launchableState: LaunchableState,
    appsWithShortcuts: List<AppShortcuts>,
    ownerKey: String?,
    selectedKeys: Set<String>
): ShortcutPickerState.Picking {
    val resolvedApps: List<AppShortcuts> = appsWithShortcuts.map { appShortcuts ->
        appShortcuts.copy(result = appShortcuts.result.resolveLaunchables(launchables = launchableState.launchables))
    }
    return ShortcutPickerState.Picking(
        groups = createShortcutPickerGroups(groups = launchableState.pickerGroups, apps = resolvedApps, ownerKey = ownerKey),
        selectedKeys = selectedKeys,
        shortcutsUnavailable = resolvedApps.isNotEmpty() &&
            resolvedApps.all { appShortcuts ->
                appShortcuts.result is ShortcutsResult.Unavailable
            }
    )
}

private fun createShortcutPickerGroups(
    groups: List<LaunchableGroup.Listed>,
    apps: List<AppShortcuts>,
    ownerKey: String?
): List<ShortcutPickerGroup> {
    val appsByKey: Map<String, AppShortcuts> = apps.associateBy { appShortcuts -> appShortcuts.app.key }
    return groups.mapNotNull { group ->
        val candidates: List<AppShortcuts> = group.items
            .filterIsInstance<App>()
            .filterNot { app -> app.key == ownerKey }
            .mapNotNull { app -> appsByKey[app.key] }
            .filter { appShortcuts ->
                val result: ShortcutsResult = appShortcuts.result
                result is ShortcutsResult.ProfilePaused ||
                    (result is ShortcutsResult.Available && result.shortcuts.isNotEmpty())
            }
        if (candidates.isEmpty()) {
            null
        } else {
            ShortcutPickerGroup(launchableGroup = group, apps = candidates)
        }
    }
}
