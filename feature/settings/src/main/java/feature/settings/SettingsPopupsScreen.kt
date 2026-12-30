package feature.settings

import android.content.Context
import androidx.annotation.StringRes
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import coil3.compose.AsyncImage
import core.data.accessibility.ILockScreenSource
import core.data.folders.Folder
import core.data.homerole.IHomeRoleSource
import core.data.prefs.FloatingButtonActionSlot
import core.data.prefs.FloatingButtonCorner
import core.data.prefs.TapAction
import core.data.prefs.isUnset
import core.ui.R as CoreUiR
import core.ui.composables.DoubleTapToSleepDialog
import core.ui.composables.NewFolderNameDialog
import core.ui.composables.NotificationAccessRow
import core.ui.composables.RailBottomSheet
import core.ui.composables.SettingsActionRow
import core.ui.composables.SettingsDestructiveRow
import core.ui.composables.SettingsEmptyState
import core.ui.composables.SettingsSectionScrollEffect
import core.ui.composables.SettingsSectionTitle
import core.ui.composables.SettingsSegmentedRow
import core.ui.composables.SettingsSliderRow
import core.ui.composables.SettingsSnackbarHost
import core.ui.composables.SettingsSwitchDependency
import core.ui.composables.SettingsSwitchRow
import core.ui.composables.SheetTitle
import core.ui.composables.settingsContentPadding
import core.ui.composables.sheetContainerColor
import core.ui.homerole.rememberHomeRoleRequest
import core.ui.layout.clampFloatingButtonOffsetDp
import core.ui.layout.floatingButtonContentHeightDp
import core.ui.layout.floatingButtonCorner
import core.ui.layout.floatingButtonMaxOffsetDp
import core.ui.layout.rememberDisplaySafeHeightDp
import core.ui.model.data.FLOATING_BUTTON_SETTINGS_SECTION
import core.ui.popups.FolderDeleteHost
import core.ui.popups.FolderRenameHost
import core.ui.popups.IIconPicker
import core.ui.popups.IPopupEditor
import core.ui.popups.IPopupFolderActions
import core.ui.popups.IPopupPicker
import core.ui.popups.IPopupSession
import core.ui.popups.IconPickerHost
import core.ui.popups.PopupEditorHost
import core.ui.popups.ShortcutPickerMode
import core.ui.popups.ShortcutPickerSheet
import core.ui.popups.showFolderSnackbars
import core.ui.util.formatDpLabel
import core.ui.widgets.FloatingButtonFixedChoice
import core.ui.widgets.NotificationAccessDialog
import core.ui.widgets.TapActionFixedChoice
import core.ui.widgets.TapActionPickerSheet
import core.ui.widgets.TapActionPickerState
import core.ui.widgets.TapActionPickerUi
import core.ui.widgets.TapActionShortcutEntry
import core.ui.widgets.openRailNotificationListenerSettings
import kotlin.math.roundToInt
import org.koin.androidx.compose.koinViewModel
import org.koin.compose.koinInject
import org.koin.core.parameter.parametersOf

private val folderIconSize: Dp = 32.dp

/** The Gestures title and its three switches precede the Floating button switch. */
private const val FLOATING_BUTTON_SWITCH_INDEX: Int = 4

/** The Gestures title, its three switches and the Floating button switch precede the Floating button's settings rows. */
private const val FLOATING_BUTTON_SETTINGS_INDEX: Int = 5

/**
 * Lists the Home swipes, the Floating button's settings rows, the Pop-up notification switches and
 * every Folder, with the actions sheet and dialogs that manage it. When [section] names the Floating
 * button's section, scrolls once when the stored settings load, to its rows or its switch while off.
 */
@Composable
fun SettingsPopupsScreen(
    section: String?,
    listState: LazyListState = rememberLazyListState(),
    settingsViewModel: SettingsViewModel = koinViewModel(),
    popupSession: IPopupSession = koinInject(),
    homeRoleSource: IHomeRoleSource = koinInject(),
    lockScreenSource: ILockScreenSource = koinInject(),
    viewModel: PopupSettingsViewModel = koinViewModel { parametersOf(popupSession) }
) {
    val popupEditor: IPopupEditor = viewModel.collaborators.editor
    val popupPicker: IPopupPicker = viewModel.collaborators.picker
    val popupIconPicker: IIconPicker = viewModel.collaborators.iconPicker
    val popupFolderActions: IPopupFolderActions = viewModel.collaborators.folder
    val uiState: PopupSettingsUiState by viewModel.uiState.collectAsState()
    val settingsUiState: SettingsUiState by settingsViewModel.uiState.collectAsState()
    val floatingButtonActionPicker: TapActionPickerState<FloatingButtonActionSlot>? by
        settingsViewModel.floatingButtonActionPicker.collectAsState()
    val floatingButtonShortcutPicker: FloatingButtonShortcutPickerState by
        settingsViewModel.floatingButtonShortcutPicker.collectAsState()
    val context: Context = LocalContext.current
    val isRtl: Boolean = LocalLayoutDirection.current == LayoutDirection.Rtl
    val orientation: Int = LocalConfiguration.current.orientation
    val displayHeightDp: Int = rememberDisplaySafeHeightDp()
    val contentHeightDp: Int = floatingButtonContentHeightDp(
        reportedHeight = settingsUiState.floatingButtonContentHeight,
        displayHeightDp = displayHeightDp,
        orientation = orientation
    )
    val maxVerticalOffsetDp: Int = floatingButtonMaxOffsetDp(contentHeightDp = contentHeightDp)
    val currentOffsetDp: Int = clampFloatingButtonOffsetDp(
        offsetDp = settingsUiState.floatingButtonVerticalOffsetDp,
        contentHeightDp = contentHeightDp
    )
    val onRequestHomeRole: () -> Unit = rememberHomeRoleRequest(homeRoleSource)
    val snackbarHostState: SnackbarHostState = remember { SnackbarHostState() }
    var showNotificationAccessDialog: Boolean by remember { mutableStateOf(false) }
    var showDoubleTapToSleepDialog: Boolean by remember { mutableStateOf(false) }
    val showDoubleTapToSleepDisclosure: () -> Unit = { showDoubleTapToSleepDialog = true }
    LaunchedEffect(viewModel) {
        viewModel.events.collect { event ->
            if (event == WidgetSettingsEvent.RequestNotificationAccess) {
                showNotificationAccessDialog = true
            }
        }
    }
    val selectedFolder: PopupSettingsFolder? = uiState.selectedFolder
    // Appearance is null only in the ViewModel's default state, before the stored settings load.
    val areSettingsLoaded: Boolean = settingsUiState.appearance != null
    val folderCreatedMessage: String = stringResource(R.string.folder_created)
    val editContentsLabel: String = stringResource(R.string.edit_contents)
    LaunchedEffect(viewModel, popupEditor, snackbarHostState, folderCreatedMessage, editContentsLabel) {
        showFolderSnackbars(
            folders = viewModel.createdFolders,
            snackbarHostState = snackbarHostState,
            actionLabel = editContentsLabel,
            message = { folderCreatedMessage },
            onAction = popupEditor::startEdit
        )
    }
    Box(modifier = Modifier.fillMaxSize()) {
        if (areSettingsLoaded) {
            PopupSettingsList(
                listState = listState,
                uiState = uiState,
                gestures = GestureSettings(
                    openSearchOnSwipeUp = settingsUiState.openSearchOnSwipeUp,
                    expandNotificationsOnSwipeDown = settingsUiState.expandNotificationsOnSwipeDown,
                    doubleTapToSleep = settingsUiState.doubleTapToSleep.isEnabled,
                    isDoubleTapToSleepSetupRequired = settingsUiState.doubleTapToSleep.isSetupRequired,
                    floatingButtonEnabled = settingsUiState.floatingButtonEnabled,
                    floatingButtonTapActionLabel = settingsUiState.floatingButtonTapActionLabel,
                    floatingButtonSwipeUpActionLabel = settingsUiState.floatingButtonSwipeUpActionLabel,
                    floatingButtonCorner = floatingButtonCorner(
                        chosenCorner = settingsUiState.floatingButtonCorner,
                        railSide = settingsUiState.railSide,
                        isRtl = isRtl
                    ),
                    floatingButtonVerticalOffsetDp = currentOffsetDp,
                    floatingButtonMaxOffsetDp = maxVerticalOffsetDp,
                    onOpenSearchOnSwipeUpChange = settingsViewModel::setOpenSearchOnSwipeUp,
                    onExpandNotificationsOnSwipeDownChange = settingsViewModel::setExpandNotificationsOnSwipeDown,
                    onDoubleTapToSleepChange = { enabled: Boolean ->
                        if (enabled && !settingsUiState.doubleTapToSleep.isServiceEnabled) {
                            showDoubleTapToSleepDisclosure()
                        } else {
                            settingsViewModel.setDoubleTapToSleep(enabled)
                        }
                    },
                    onDoubleTapToSleepSetupClick = showDoubleTapToSleepDisclosure,
                    onFloatingButtonEnabledChange = settingsViewModel::setFloatingButtonEnabled,
                    onFloatingButtonTapActionClick = {
                        settingsViewModel.openFloatingButtonActionPicker(slot = FloatingButtonActionSlot.Tap)
                    },
                    onFloatingButtonSwipeUpActionClick = {
                        settingsViewModel.openFloatingButtonActionPicker(slot = FloatingButtonActionSlot.SwipeUp)
                    },
                    onFloatingButtonCornerChange = settingsViewModel::setFloatingButtonCorner,
                    onFloatingButtonVerticalOffsetChange = settingsViewModel::setFloatingButtonVerticalOffset
                ),
                homeNotificationsEnabled = uiState.homeNotificationsEnabled,
                showNotificationsInAppList = uiState.showNotificationsInAppList,
                onFolderClick = viewModel::openActions,
                onCreateClick = viewModel::openNewFolderDialog,
                onNotificationsChange = viewModel::setNotificationsEnabled,
                onHomeNotificationsChange = viewModel::setHomeNotificationsEnabled,
                onShowNotificationsInAppListChange = viewModel::setShowNotificationsInAppList,
                onNotificationAccessClick = { context.openRailNotificationListenerSettings() }
            )
        }
        SettingsSnackbarHost(hostState = snackbarHostState)
    }
    SettingsSectionScrollEffect(
        listState = listState,
        section = section,
        targetSection = FLOATING_BUTTON_SETTINGS_SECTION,
        areRowsLoaded = areSettingsLoaded,
        itemIndex = if (settingsUiState.floatingButtonEnabled) FLOATING_BUTTON_SETTINGS_INDEX else FLOATING_BUTTON_SWITCH_INDEX
    )
    if (selectedFolder != null) {
        FolderActionsSheet(
            row = selectedFolder,
            onDismiss = viewModel::closeActions,
            onRenameClick = { popupFolderActions.requestRename(selectedFolder.folder) },
            onIconChange = {
                viewModel.closeActions()
                popupFolderActions.requestIconChange(selectedFolder.folder)
            },
            onEditContents = {
                viewModel.closeActions()
                popupEditor.startEdit(selectedFolder.folder)
            },
            onOnHomeChange = viewModel::setOnHome,
            onDeleteClick = { popupFolderActions.requestDeleteFolder(selectedFolder.folder) }
        )
    }
    if (uiState.isNewFolderDialogOpen) {
        NewFolderNameDialog(
            onConfirm = viewModel::createFolder,
            onDismiss = viewModel::closeNewFolderDialog
        )
    }
    FolderDeleteHost(folderActions = popupFolderActions)
    FolderRenameHost(folderActions = popupFolderActions)
    if (showNotificationAccessDialog) {
        NotificationAccessDialog(onDismiss = { showNotificationAccessDialog = false })
    }
    if (showDoubleTapToSleepDialog) {
        DoubleTapToSleepDialog(
            serviceComponent = lockScreenSource.serviceComponent,
            onConfirm = {
                settingsViewModel.setDoubleTapToSleep(true)
                showDoubleTapToSleepDialog = false
            },
            onDismiss = { showDoubleTapToSleepDialog = false }
        )
    }
    when (val shortcutPicker: FloatingButtonShortcutPickerState = floatingButtonShortcutPicker) {
        is FloatingButtonShortcutPickerState.Picking -> ShortcutPickerSheet(
            state = shortcutPicker.picker,
            onRequestHomeRole = onRequestHomeRole,
            mode = ShortcutPickerMode.Single { shortcutKey: String ->
                settingsViewModel.setFloatingButtonAction(
                    slot = shortcutPicker.slot,
                    action = TapAction.Launchable(key = shortcutKey)
                )
            },
            onDismiss = { settingsViewModel.dismissFloatingButtonShortcutPicker(slot = shortcutPicker.slot) }
        )

        FloatingButtonShortcutPickerState.Closed ->
            floatingButtonActionPicker?.let { picker: TapActionPickerState<FloatingButtonActionSlot> ->
                TapActionPickerSheet(
                    state = picker,
                    pickerUi = TapActionPickerUi(
                        selected = settingsUiState.selectFloatingButtonAction(slot = picker.target),
                        fixedChoices = createFloatingButtonFixedChoices(slot = picker.target),
                        onSelect = { action -> settingsViewModel.setFloatingButtonAction(slot = picker.target, action = action) },
                        shortcutEntry = TapActionShortcutEntry(
                            label = CoreUiR.string.shortcuts,
                            onClick = { settingsViewModel.openFloatingButtonShortcutPicker(slot = picker.target) }
                        )
                    ),
                    onQueryChange = settingsViewModel::setFloatingButtonActionQuery,
                    onDismiss = settingsViewModel::closeFloatingButtonActionPicker
                )
            }
    }
    PopupEditorHost(editor = popupEditor, picker = popupPicker, onRequestHomeRole = onRequestHomeRole)
    IconPickerHost(iconPicker = popupIconPicker)
}

private fun SettingsUiState.selectFloatingButtonAction(slot: FloatingButtonActionSlot): TapAction? {
    val storedAction: TapAction? = floatingButtonActionFor(slot = slot)
    return if (slot.isOptional && storedAction.isUnset()) TapAction.Nothing else storedAction
}

private fun createFloatingButtonFixedChoices(slot: FloatingButtonActionSlot): List<TapActionFixedChoice> {
    val fixedChoices: List<TapActionFixedChoice> = FloatingButtonFixedChoice.entries.map { choice ->
        TapActionFixedChoice(action = choice.action, label = choice.label)
    }
    return slot.select(
        tap = fixedChoices,
        swipeUp = listOf(TapActionFixedChoice(action = TapAction.Nothing, label = R.string.none)) + fixedChoices
    )
}

/** The Gesture switches and their changes. */
private data class GestureSettings(
    val openSearchOnSwipeUp: Boolean,
    val expandNotificationsOnSwipeDown: Boolean,
    val doubleTapToSleep: Boolean,
    val isDoubleTapToSleepSetupRequired: Boolean,
    val floatingButtonEnabled: Boolean,
    val floatingButtonTapActionLabel: TapActionLabel?,
    val floatingButtonSwipeUpActionLabel: TapActionLabel?,
    val floatingButtonCorner: FloatingButtonCorner,
    val floatingButtonVerticalOffsetDp: Int,
    val floatingButtonMaxOffsetDp: Int,
    val onOpenSearchOnSwipeUpChange: (Boolean) -> Unit,
    val onExpandNotificationsOnSwipeDownChange: (Boolean) -> Unit,
    val onDoubleTapToSleepChange: (Boolean) -> Unit,
    val onDoubleTapToSleepSetupClick: () -> Unit,
    val onFloatingButtonEnabledChange: (Boolean) -> Unit,
    val onFloatingButtonTapActionClick: () -> Unit,
    val onFloatingButtonSwipeUpActionClick: () -> Unit,
    val onFloatingButtonCornerChange: (FloatingButtonCorner) -> Unit,
    val onFloatingButtonVerticalOffsetChange: (Int) -> Unit
)

private fun LazyListScope.gestureSettingsRows(gestures: GestureSettings) {
    item { SettingsSectionTitle(R.string.gestures) }
    item {
        SettingsSwitchRow(
            title = stringResource(CoreUiR.string.search_swipe_up),
            checked = gestures.openSearchOnSwipeUp,
            supportingText = stringResource(CoreUiR.string.search_swipe_up_summary),
            onCheckedChange = gestures.onOpenSearchOnSwipeUpChange
        )
    }
    item {
        SettingsSwitchRow(
            title = stringResource(R.string.swipe_down_notifications),
            checked = gestures.expandNotificationsOnSwipeDown,
            supportingText = stringResource(R.string.swipe_down_notifications_summary),
            onCheckedChange = gestures.onExpandNotificationsOnSwipeDownChange
        )
    }
    item {
        SettingsSwitchRow(
            title = stringResource(R.string.double_tap_to_sleep),
            checked = gestures.doubleTapToSleep,
            supportingText = stringResource(
                if (gestures.isDoubleTapToSleepSetupRequired) {
                    R.string.double_tap_to_sleep_needs_setup
                } else {
                    R.string.double_tap_to_sleep_summary
                }
            ),
            onCheckedChange = gestures.onDoubleTapToSleepChange,
            onClick = if (gestures.isDoubleTapToSleepSetupRequired) gestures.onDoubleTapToSleepSetupClick else null
        )
    }
    item {
        SettingsSwitchRow(
            title = stringResource(R.string.floating_button),
            checked = gestures.floatingButtonEnabled,
            supportingText = stringResource(R.string.floating_button_summary),
            onCheckedChange = gestures.onFloatingButtonEnabledChange
        )
    }
    if (gestures.floatingButtonEnabled) {
        item {
            SettingsActionRow(
                title = stringResource(R.string.floating_button_tap_action),
                value = gestures.floatingButtonTapActionLabel?.resolve().orEmpty(),
                onClick = gestures.onFloatingButtonTapActionClick
            )
        }
        item {
            SettingsActionRow(
                title = stringResource(R.string.floating_button_swipe_up_action),
                value = gestures.floatingButtonSwipeUpActionLabel?.resolve().orEmpty(),
                onClick = gestures.onFloatingButtonSwipeUpActionClick
            )
        }
        item {
            SettingsSegmentedRow(
                title = stringResource(R.string.floating_button_corner),
                options = FloatingButtonCorner.entries,
                selected = gestures.floatingButtonCorner,
                onSelect = gestures.onFloatingButtonCornerChange,
                label = { corner -> stringResource(corner.labelResource()) }
            )
        }
        item {
            SettingsSliderRow(
                title = stringResource(R.string.floating_button_height),
                valueLabel = formatDpLabel(dp = gestures.floatingButtonVerticalOffsetDp),
                value = gestures.floatingButtonVerticalOffsetDp.toFloat(),
                onValueChange = { value -> gestures.onFloatingButtonVerticalOffsetChange(value.roundToInt()) },
                valueRange = 0f..gestures.floatingButtonMaxOffsetDp.coerceAtLeast(1).toFloat(),
                steps = 0,
                enabled = gestures.floatingButtonMaxOffsetDp > 0
            )
        }
    }
}

@StringRes
private fun FloatingButtonCorner.labelResource(): Int = when (this) {
    FloatingButtonCorner.BOTTOM_LEFT -> R.string.floating_button_bottom_left
    FloatingButtonCorner.BOTTOM_RIGHT -> R.string.floating_button_bottom_right
}

@Composable
private fun PopupSettingsList(
    listState: LazyListState,
    uiState: PopupSettingsUiState,
    gestures: GestureSettings,
    homeNotificationsEnabled: Boolean,
    showNotificationsInAppList: Boolean,
    onFolderClick: (Folder) -> Unit,
    onCreateClick: () -> Unit,
    onNotificationsChange: (Boolean) -> Unit,
    onHomeNotificationsChange: (Boolean) -> Unit,
    onShowNotificationsInAppListChange: (Boolean) -> Unit,
    onNotificationAccessClick: () -> Unit
) {
    LazyColumn(state = listState) {
        gestureSettingsRows(gestures = gestures)
        item { SettingsSectionTitle(R.string.notifications) }
        item {
            SettingsSwitchRow(
                title = stringResource(R.string.show_notifications_in_popups),
                checked = uiState.notificationsEnabled,
                onCheckedChange = onNotificationsChange
            )
        }
        item {
            SettingsSwitchRow(
                title = stringResource(R.string.home_notifications),
                checked = homeNotificationsEnabled,
                onCheckedChange = onHomeNotificationsChange
            )
        }
        item {
            SettingsSwitchRow(
                title = stringResource(R.string.show_notifications_in_app_list),
                checked = showNotificationsInAppList,
                dependency = SettingsSwitchDependency(
                    isMet = homeNotificationsEnabled,
                    supportingText = stringResource(R.string.show_notifications_in_app_list_summary)
                ),
                onCheckedChange = onShowNotificationsInAppListChange
            )
        }
        item {
            NotificationAccessRow(
                hasAccess = uiState.notificationAccess,
                onClick = onNotificationAccessClick
            )
        }
        item { SettingsSectionTitle(R.string.folders) }
        if (uiState.folders.isEmpty()) {
            item { EmptyFolderSettings(onCreateClick = onCreateClick) }
        } else {
            items(items = uiState.folders, key = { row -> row.folder.key }) { row: PopupSettingsFolder ->
                FolderSettingsRow(row = row, onClick = { onFolderClick(row.folder) })
            }
            item {
                Box(
                    modifier = Modifier.fillMaxWidth().padding(settingsContentPadding),
                    contentAlignment = Alignment.Center
                ) {
                    CreateFolderButton(onClick = onCreateClick)
                }
            }
        }
    }
}

@Composable
private fun EmptyFolderSettings(onCreateClick: () -> Unit) {
    Column(
        modifier = Modifier.fillMaxWidth().padding(bottom = settingsContentPadding),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        SettingsEmptyState(text = R.string.no_folders_yet)
        CreateFolderButton(onClick = onCreateClick)
    }
}

@Composable
private fun CreateFolderButton(onClick: () -> Unit) {
    FilledTonalButton(onClick = onClick) {
        Text(stringResource(R.string.create_folder))
    }
}

@Composable
private fun FolderSettingsRow(row: PopupSettingsFolder, onClick: () -> Unit) {
    val itemCountLabel: String = pluralStringResource(R.plurals.folder_item_count, row.itemCount, row.itemCount)
    ListItem(
        modifier = Modifier.clickable(onClick = onClick),
        headlineContent = { Text(text = row.folder.name, style = MaterialTheme.typography.titleMedium) },
        supportingContent = {
            Text(
                text = stringResource(R.string.folder_summary, itemCountLabel, folderLocationSummary(location = row.location)),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        },
        leadingContent = {
            AsyncImage(
                modifier = Modifier.size(folderIconSize),
                model = row.folder.icon,
                contentDescription = null
            )
        }
    )
}

@Composable
private fun folderLocationSummary(location: FolderLocation): String = when (location) {
    FolderLocation.AppList -> stringResource(R.string.in_app_list)
    FolderLocation.HomeAndAppList -> stringResource(R.string.folder_location_home_and_app_list)
}

@Composable
private fun FolderActionsSheet(
    row: PopupSettingsFolder,
    onDismiss: () -> Unit,
    onRenameClick: () -> Unit,
    onIconChange: () -> Unit,
    onEditContents: () -> Unit,
    onOnHomeChange: (Boolean) -> Unit,
    onDeleteClick: () -> Unit
) {
    RailBottomSheet(onDismissRequest = onDismiss) {
        FolderActionsContent(
            row = row,
            onRenameClick = onRenameClick,
            onIconChange = onIconChange,
            onEditContents = onEditContents,
            onOnHomeChange = onOnHomeChange,
            onDeleteClick = onDeleteClick
        )
    }
}

@Composable
internal fun FolderActionsContent(
    row: PopupSettingsFolder,
    onRenameClick: () -> Unit,
    onIconChange: () -> Unit,
    onEditContents: () -> Unit,
    onOnHomeChange: (Boolean) -> Unit,
    onDeleteClick: () -> Unit
) {
    Column {
        SheetTitle(launchable = row.folder)
        SettingsActionRow(
            title = stringResource(R.string.name),
            value = row.folder.name,
            onClick = onRenameClick,
            containerColor = sheetContainerColor
        )
        SettingsActionRow(
            title = stringResource(CoreUiR.string.change_icon),
            onClick = onIconChange,
            containerColor = sheetContainerColor
        )
        SettingsActionRow(
            title = stringResource(R.string.edit_contents),
            onClick = onEditContents,
            containerColor = sheetContainerColor
        )
        SettingsSwitchRow(
            title = stringResource(R.string.on_home),
            checked = row.isOnHome,
            onCheckedChange = onOnHomeChange,
            containerColor = sheetContainerColor
        )
        SettingsDestructiveRow(
            title = stringResource(CoreUiR.string.delete_folder),
            onClick = onDeleteClick,
            containerColor = sheetContainerColor
        )
    }
}
