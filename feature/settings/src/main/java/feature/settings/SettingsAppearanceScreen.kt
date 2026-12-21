package feature.settings

import android.os.Build
import androidx.annotation.StringRes
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.LayoutDirection
import core.data.fonts.ImportedFont
import core.data.icons.model.IconPack
import core.data.prefs.AppListOrder
import core.data.prefs.RailSide
import core.data.prefs.ScrubEdges
import core.ui.composables.SettingsConfirmedDestructiveRow
import core.ui.composables.SettingsSectionTitle
import core.ui.composables.SettingsSegmentedRow
import core.ui.composables.SettingsSwitchDependency
import core.ui.composables.SettingsSwitchRow
import core.ui.layout.isRotationForced
import core.ui.layout.resolveRotateHome
import core.ui.settings.IAppearanceActions
import core.ui.settings.IconsSectionSettings
import core.ui.settings.themeAppearanceItems
import core.ui.settings.themeIconItems
import core.util.RECENT_INSTALL_WINDOW_DAYS

/** The live Appearance screen's actions outside the Theme-owned Appearance and Icon settings. */
class SettingsAppearanceActions(
    val onRemoveImportedFont: (ImportedFont) -> Unit,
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
    iconSettings: IconsSectionSettings,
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
    appearanceActions: IAppearanceActions,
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
            themeAppearanceItems(
                settings = appearance.settings,
                fonts = appearance.fonts,
                fontImportFailure = appearance.fontImportFailure,
                actions = appearanceActions,
                onRemoveImportedFont = actions.onRemoveImportedFont
            )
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
        themeIconItems(
            iconPacks = iconPacks,
            selectedIconPack = selectedIconPack,
            settings = iconSettings,
            actions = appearanceActions
        )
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
