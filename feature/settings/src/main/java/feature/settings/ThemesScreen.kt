package feature.settings

import android.app.Activity
import android.content.Context
import android.content.res.Configuration
import android.net.Uri
import androidx.activity.compose.LocalActivity
import androidx.activity.compose.ManagedActivityResultLauncher
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.compose.dropUnlessResumed
import compose.icons.FontAwesomeIcons
import compose.icons.fontawesomeicons.Solid
import compose.icons.fontawesomeicons.solid.EllipsisV
import core.data.themes.ReadyMadeTheme
import core.data.themes.Theme
import core.data.themes.ThemeDuplicateNameFormatter
import core.data.themes.ThemeExportState
import core.data.themes.ThemeFileFormat
import core.data.themes.ThemeImportPreview
import core.data.themes.ThemeSnapshot
import core.data.wallpapers.IThemeWallpaperStore
import core.data.wallpapers.WallpaperTarget
import core.ui.R as CoreUiR
import core.ui.composables.SettingsActionRow
import core.ui.composables.SettingsEmptyState
import core.ui.composables.SettingsSectionTitle
import core.ui.composables.SettingsSnackbarHost
import core.ui.composables.SettingsStatusRow
import core.ui.composables.SheetRow
import core.ui.composables.settingsContentPadding
import core.ui.composables.settingsRowContainerColor
import core.ui.files.ReceiveOpenRequestEffect
import core.ui.files.ShareFileRequests
import core.ui.files.shareFile
import core.ui.model.data.createThemeImportOpenRequest
import core.util.runLogged
import kotlinx.coroutines.flow.collectLatest
import org.koin.androidx.compose.koinViewModel
import org.koin.compose.koinInject
import timber.log.Timber

internal const val READY_MADE_THEME_NAME_RESOURCE_PREFIX: String = "ready_made_theme_"
internal val themeCardVerticalPadding: Dp = 8.dp
private val themeCardContentPadding: Dp = 16.dp

/**
 * The Themes screen: Create theme, Save current look, My themes and Ready-made themes with their
 * actions and dialogs, and Undo after applying.
 */
@Composable
fun ThemesScreen(
    onCreateTheme: () -> Unit,
    onEditTheme: (Long) -> Unit,
    savedStateHandle: SavedStateHandle,
    viewModel: ThemesViewModel = koinViewModel(),
    wallpaperStore: IThemeWallpaperStore = koinInject()
) {
    val themes: List<Theme>? by viewModel.themes.collectAsState()
    val readyMadeThemes: List<ReadyMadeTheme>? by viewModel.readyMadeThemes.collectAsState()
    val themeExportState: ThemeExportState by viewModel.themeExportState.collectAsState()
    val themeImportState: ThemeImportState by viewModel.themeImportState.collectAsState()
    val themeAppliedState: ThemeAppliedEvent? by viewModel.themeAppliedState.collectAsState()
    val isApplyingTheme: Boolean by viewModel.isApplyingTheme.collectAsState()
    val hasThemeActionFailed: Boolean by viewModel.hasThemeActionFailed.collectAsState()
    val keptDraft: ThemeEditorDraft? by viewModel.keptDraft.collectAsState()
    val snackbarHostState: SnackbarHostState = remember { SnackbarHostState() }
    val activity: Activity? = LocalActivity.current
    val context: Context = LocalContext.current
    val configuration: Configuration = LocalConfiguration.current
    val themeImportPicker: ManagedActivityResultLauncher<Array<String>, Uri?> =
        rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri: Uri? ->
            uri?.let(viewModel::previewThemeImport)
        }
    ReceiveOpenRequestEffect(
        request = remember(savedStateHandle) { createThemeImportOpenRequest(savedStateHandle = savedStateHandle) },
        failureMessage = "Could not open the Theme import preview",
        onRequest = viewModel::previewThemeImport
    )
    ShareFileRequests(
        requests = viewModel.themeShareRequests,
        onShare = { request -> context.shareFile(contentUri = request.contentUri, mimeType = ThemeFileFormat.MIME_TYPE) },
        onShareFailed = viewModel::reportThemeShareFailure
    )
    val namedReadyMadeThemes: Map<ReadyMadeTheme, String>? = remember(readyMadeThemes, configuration, context) {
        readyMadeThemes?.mapNotNull { theme: ReadyMadeTheme ->
            readyMadeThemeName(context = context, id = theme.id)?.let { name: String -> theme to name }
        }?.toMap()
    }
    val isImportPreviewShown: Boolean = themeImportState.shownPreview != null
    // An import preview cancels a showing Undo Snackbar without clearing its event, so Undo returns once the preview is gone.
    LaunchedEffect(viewModel, themeAppliedState, isImportPreviewShown) {
        val event: ThemeAppliedEvent = themeAppliedState ?: return@LaunchedEffect
        if (isImportPreviewShown) return@LaunchedEffect
        runLogged(message = "Failed to handle a Theme applied event") {
            val result: SnackbarResult = snackbarHostState.showSnackbar(
                message = context.getString(event.messageResource(), event.themeName),
                actionLabel = context.getString(CoreUiR.string.undo),
                duration = SnackbarDuration.Short
            )
            if (result == SnackbarResult.ActionPerformed) {
                viewModel.undoApply(previousLook = event.previousLook)
            }
        }
        viewModel.clearThemeApplied(event = event)
    }
    DisposableEffect(viewModel) {
        onDispose {
            val isUndoWaiting: Boolean = viewModel.themeImportState.value.shownPreview != null
            if (activity?.isChangingConfigurations != true && !isUndoWaiting) {
                viewModel.themeAppliedState.value?.let(viewModel::clearThemeApplied)
            }
        }
    }
    LaunchedEffect(viewModel) {
        viewModel.openThemeEditorEvents.collectLatest { event: ThemeEditorRequestedEvent ->
            try {
                runLogged(message = "Failed to handle a Theme editor request") {
                    onEditTheme(event.themeId)
                }
            } finally {
                viewModel.finishEditingReadyMadeTheme()
            }
        }
    }
    ThemesContent(
        themes = themes,
        readyMadeThemes = namedReadyMadeThemes,
        onSaveTheme = viewModel::saveTheme,
        onApplyTheme = viewModel::applyTheme,
        onEditReadyMadeTheme = viewModel::editReadyMadeTheme,
        onRenameTheme = viewModel::renameTheme,
        onDuplicateTheme = viewModel::duplicateTheme,
        onDeleteTheme = viewModel::deleteTheme,
        onSaveThemeToFile = viewModel::saveThemeToFile,
        onShareTheme = viewModel::shareTheme,
        exportState = themeExportState,
        themeImportState = themeImportState,
        hasThemeActionFailed = hasThemeActionFailed,
        keptDraft = keptDraft,
        onDiscardKeptDraft = viewModel::discardKeptDraft,
        onImportTheme = { themeImportPicker.launch(ThemeFileFormat.MIME_TYPES.toTypedArray()) },
        onDismissThemeImport = viewModel::dismissThemeImportPreview,
        onAddThemeImport = { viewModel.addThemeImport(apply = false, wallpaperTarget = null) },
        onAddAndApplyThemeImport = { target: WallpaperTarget? ->
            viewModel.addThemeImport(apply = true, wallpaperTarget = target)
        },
        onCreateTheme = onCreateTheme,
        onEditTheme = onEditTheme,
        wallpaperStore = wallpaperStore,
        isApplyingTheme = isApplyingTheme,
        snackbarHostState = snackbarHostState
    )
}

/**
 * The Themes content: Create theme, Save current look, Import theme, My themes and Ready-made
 * themes lists, their actions dialogs, the imports preview and the Snackbar host.
 */
@Composable
internal fun ThemesContent(
    themes: List<Theme>?,
    readyMadeThemes: Map<ReadyMadeTheme, String>?,
    onSaveTheme: (String) -> Unit,
    onApplyTheme: (String, ThemeSnapshot, ThemeWallpaperApplication) -> Unit,
    onEditReadyMadeTheme: (ReadyMadeTheme, String, ThemeDuplicateNameFormatter) -> Unit,
    onRenameTheme: (Theme, String) -> Unit,
    onDuplicateTheme: (Theme, ThemeDuplicateNameFormatter) -> Unit,
    onDeleteTheme: (Theme) -> Unit,
    onSaveThemeToFile: (Theme) -> Unit,
    onShareTheme: (Theme) -> Unit,
    exportState: ThemeExportState,
    themeImportState: ThemeImportState,
    hasThemeActionFailed: Boolean,
    keptDraft: ThemeEditorDraft?,
    onDiscardKeptDraft: (ThemeEditorDraft) -> Unit,
    onImportTheme: () -> Unit,
    onDismissThemeImport: () -> Unit,
    onAddThemeImport: () -> Unit,
    onAddAndApplyThemeImport: (WallpaperTarget?) -> Unit,
    onCreateTheme: () -> Unit,
    onEditTheme: (Long) -> Unit,
    wallpaperStore: IThemeWallpaperStore,
    isApplyingTheme: Boolean,
    snackbarHostState: SnackbarHostState = remember { SnackbarHostState() }
) {
    val context: Context = LocalContext.current
    val dialogKeyState: MutableState<ThemeDialogKey?> = rememberSaveable { mutableStateOf(null) }
    val themeImportPreview: ThemeImportPreview? = themeImportState.shownPreview
    var isChoosingImportTarget: Boolean by rememberSaveable(themeImportPreview) { mutableStateOf(false) }
    Column(modifier = Modifier.fillMaxSize()) {
        ThemeExportStatusRow(state = exportState)
        ThemeImportStatusRow(state = themeImportState)
        SettingsStatusRow(text = if (hasThemeActionFailed) stringResource(R.string.theme_action_failed) else null, isFailed = true)
        Box(modifier = Modifier.weight(1f).fillMaxWidth()) {
            LazyColumn(modifier = Modifier.fillMaxSize()) {
                item {
                    SettingsActionRow(
                        title = stringResource(R.string.create_theme),
                        onClick = dropUnlessResumed(block = onCreateTheme)
                    )
                }
                item {
                    SettingsActionRow(
                        title = stringResource(R.string.save_current_look),
                        onClick = { dialogKeyState.value = ThemeDialogKey(kind = ThemeDialogKind.SAVING) }
                    )
                }
                if (keptDraft != null) {
                    formatKeptDraftTitle(context = context, draft = keptDraft, themes = themes)?.let { title: String ->
                        item {
                            KeptThemeDraftRow(
                                title = title,
                                onResume = {
                                    when (val mode: ThemeEditorMode = keptDraft.mode) {
                                        ThemeEditorMode.Create -> onCreateTheme()
                                        is ThemeEditorMode.Edit -> onEditTheme(mode.themeId)
                                    }
                                },
                                onDiscard = { onDiscardKeptDraft(keptDraft) }
                            )
                        }
                    }
                }
                item { SettingsSectionTitle(R.string.my_themes) }
                if (themes != null) {
                    if (themes.isEmpty()) {
                        item { SettingsEmptyState(text = R.string.no_themes) }
                    } else {
                        items(items = themes, key = { theme -> theme.id }) { theme ->
                            ThemeCard(
                                name = theme.name,
                                isCurrent = theme.isCurrent,
                                onShowPreview = {
                                    dialogKeyState.value = ThemeDialogKey(kind = ThemeDialogKind.PREVIEWING, savedThemeId = theme.id)
                                },
                                onShowActions = {
                                    dialogKeyState.value = ThemeDialogKey(kind = ThemeDialogKind.ACTIONS, savedThemeId = theme.id)
                                }
                            )
                        }
                    }
                }
                if (!readyMadeThemes.isNullOrEmpty()) {
                    item { SettingsSectionTitle(R.string.ready_made_themes) }
                    items(items = readyMadeThemes.toList(), key = { (theme, _) -> theme.id }) { (theme, name) ->
                        ThemeCard(
                            name = name,
                            isCurrent = theme.isCurrent,
                            onShowPreview = {
                                dialogKeyState.value = ThemeDialogKey(kind = ThemeDialogKind.PREVIEWING, readyMadeThemeId = theme.id)
                            },
                            onShowActions = {
                                dialogKeyState.value = ThemeDialogKey(kind = ThemeDialogKind.ACTIONS, readyMadeThemeId = theme.id)
                            }
                        )
                    }
                }
                item {
                    SettingsActionRow(
                        title = stringResource(R.string.import_theme),
                        supportingText = stringResource(R.string.import_theme_summary),
                        onClick = onImportTheme
                    )
                }
            }
            SettingsSnackbarHost(hostState = snackbarHostState)
        }
    }
    ThemeDialogs(
        dialogKeyState = dialogKeyState,
        themes = themes,
        readyMadeThemes = readyMadeThemes,
        onSaveTheme = onSaveTheme,
        onApplyTheme = onApplyTheme,
        onEditReadyMadeTheme = onEditReadyMadeTheme,
        onRenameTheme = onRenameTheme,
        onDuplicateTheme = onDuplicateTheme,
        onDeleteTheme = onDeleteTheme,
        onSaveThemeToFile = onSaveThemeToFile,
        onShareTheme = onShareTheme,
        onEditTheme = onEditTheme,
        wallpaperStore = wallpaperStore,
        isApplyingTheme = isApplyingTheme
    )
    if (themeImportPreview != null) {
        ThemeImportPreviewDialog(
            preview = themeImportPreview,
            isImporting = themeImportState is ThemeImportState.Importing,
            isApplyingTheme = isApplyingTheme,
            isChoosingWallpaperTarget = isChoosingImportTarget,
            onChoosingWallpaperTargetChange = { isChoosing: Boolean -> isChoosingImportTarget = isChoosing },
            onAddToMyThemes = onAddThemeImport,
            onAddAndApply = onAddAndApplyThemeImport,
            onDismiss = onDismissThemeImport
        )
    }
}

/** The Kept Theme draft's title, or null while the saved Theme it edits is not in [themes]. */
private fun formatKeptDraftTitle(context: Context, draft: ThemeEditorDraft, themes: List<Theme>?): String? = when (draft.mode) {
    ThemeEditorMode.Create -> context.getString(R.string.unsaved_theme)

    is ThemeEditorMode.Edit -> themes?.firstOrNull { theme -> theme.id == draft.themeId }?.let { theme: Theme ->
        context.getString(R.string.unsaved_theme_changes, theme.name)
    }
}

/** The Kept Theme draft with its Resume and Discard actions, each its own TalkBack stop. */
@Composable
private fun KeptThemeDraftRow(title: String, onResume: () -> Unit, onDiscard: () -> Unit) {
    SheetRow(
        headlineContent = { Text(text = title) },
        supportingContent = {
            Row {
                TextButton(onClick = dropUnlessResumed(block = onResume)) {
                    Text(text = stringResource(R.string.resume))
                }
                TextButton(onClick = onDiscard) {
                    Text(text = stringResource(R.string.discard))
                }
            }
        },
        containerColor = settingsRowContainerColor
    )
}

@Composable
private fun ThemeCard(name: String, isCurrent: Boolean, onShowPreview: () -> Unit, onShowActions: () -> Unit) {
    val description: String = stringResource(
        if (isCurrent) R.string.theme_current_description else R.string.theme_not_current_description,
        name
    )
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = settingsContentPadding, vertical = themeCardVerticalPadding),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Card(
            modifier = Modifier
                .weight(1f)
                .clickable(
                    onClickLabel = stringResource(R.string.preview_theme),
                    role = Role.Button,
                    onClick = onShowPreview
                )
                .semantics(mergeDescendants = true) { contentDescription = description }
        ) {
            Column(modifier = Modifier.padding(themeCardContentPadding).clearAndSetSemantics {}) {
                Text(text = name, style = MaterialTheme.typography.titleMedium)
                if (isCurrent) {
                    Text(
                        text = stringResource(R.string.theme_current),
                        color = MaterialTheme.colorScheme.primary,
                        style = MaterialTheme.typography.labelMedium
                    )
                }
            }
        }
        IconButton(onClick = onShowActions) {
            Icon(
                imageVector = FontAwesomeIcons.Solid.EllipsisV,
                contentDescription = stringResource(R.string.theme_actions, name)
            )
        }
    }
}

private fun ThemeAppliedEvent.messageResource(): Int = when (wallpaperOutcome) {
    ThemeWallpaperOutcome.NONE -> R.string.theme_applied
    ThemeWallpaperOutcome.APPLIED -> R.string.theme_applied_with_wallpaper
    ThemeWallpaperOutcome.UNAVAILABLE -> R.string.theme_applied_wallpaper_unavailable
    ThemeWallpaperOutcome.FAILED -> R.string.theme_applied_wallpaper_failed
}

internal fun readyMadeThemeName(context: Context, id: String): String? {
    val nameResourceId: Int = context.resources.getIdentifier(
        READY_MADE_THEME_NAME_RESOURCE_PREFIX + id,
        "string",
        context.packageName
    )
    if (nameResourceId == 0) {
        Timber.w("No name string for ready-made Theme %s", id)
        return null
    }
    return context.getString(nameResourceId)
}
