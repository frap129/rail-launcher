package feature.settings

import android.content.Context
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.dropUnlessResumed
import compose.icons.FontAwesomeIcons
import compose.icons.fontawesomeicons.Solid
import compose.icons.fontawesomeicons.solid.EllipsisV
import core.data.themes.Theme
import core.data.themes.ThemeDuplicateNameFormatter
import core.ui.R as CoreUiR
import core.ui.composables.SettingsActionRow
import core.ui.composables.SettingsEmptyState
import core.ui.composables.SettingsSectionTitle
import core.ui.composables.SettingsSnackbarHost
import core.ui.composables.SettingsStatusRow
import core.ui.composables.SheetRow
import core.ui.composables.settingsContentPadding
import core.ui.composables.settingsRowContainerColor
import core.util.runLogged
import kotlinx.coroutines.flow.collectLatest
import org.koin.androidx.compose.koinViewModel

private val themeCardVerticalPadding: Dp = 8.dp
private val themeCardContentPadding: Dp = 16.dp

/** The Themes screen: Create theme, Save current look, My themes with each theme's actions and dialogs, and Undo after applying. */
@Composable
fun ThemesScreen(onCreateTheme: () -> Unit, onEditTheme: (Long) -> Unit, viewModel: ThemesViewModel = koinViewModel()) {
    val themes: List<Theme>? by viewModel.themes.collectAsState()
    val hasThemeActionFailed: Boolean by viewModel.hasThemeActionFailed.collectAsState()
    val keptDraft: ThemeEditorDraft? by viewModel.keptDraft.collectAsState()
    val snackbarHostState: SnackbarHostState = remember { SnackbarHostState() }
    val context: Context = LocalContext.current
    LaunchedEffect(viewModel) {
        viewModel.themeAppliedEvents.collectLatest { event: ThemeAppliedEvent ->
            runLogged(message = "Failed to handle a Theme applied event") {
                val result: SnackbarResult = snackbarHostState.showSnackbar(
                    message = context.getString(R.string.theme_applied, event.themeName),
                    actionLabel = context.getString(CoreUiR.string.undo),
                    duration = SnackbarDuration.Short
                )
                if (result == SnackbarResult.ActionPerformed) {
                    viewModel.undoApply(previousLook = event.previousLook)
                }
            }
        }
    }
    ThemesContent(
        themes = themes,
        onSaveTheme = viewModel::saveTheme,
        onApplyTheme = viewModel::applyTheme,
        onRenameTheme = viewModel::renameTheme,
        onDuplicateTheme = viewModel::duplicateTheme,
        onDeleteTheme = viewModel::deleteTheme,
        hasThemeActionFailed = hasThemeActionFailed,
        keptDraft = keptDraft,
        onDiscardKeptDraft = viewModel::discardKeptDraft,
        onCreateTheme = onCreateTheme,
        onEditTheme = onEditTheme,
        snackbarHostState = snackbarHostState
    )
}

/** The Themes content: Create theme, Save current look, My themes list, its actions dialogs and the Snackbar host. */
@Composable
internal fun ThemesContent(
    themes: List<Theme>?,
    onSaveTheme: (String) -> Unit,
    onApplyTheme: (Theme) -> Unit,
    onRenameTheme: (Theme, String) -> Unit,
    onDuplicateTheme: (Theme, ThemeDuplicateNameFormatter) -> Unit,
    onDeleteTheme: (Theme) -> Unit,
    hasThemeActionFailed: Boolean,
    keptDraft: ThemeEditorDraft?,
    onDiscardKeptDraft: (ThemeEditorDraft) -> Unit,
    onCreateTheme: () -> Unit,
    onEditTheme: (Long) -> Unit,
    snackbarHostState: SnackbarHostState = remember { SnackbarHostState() }
) {
    val context: Context = LocalContext.current
    val dialogKeyState: MutableState<ThemeDialogKey?> = rememberSaveable { mutableStateOf(null) }
    Column(modifier = Modifier.fillMaxSize()) {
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
                                theme = theme,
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
            }
            SettingsSnackbarHost(hostState = snackbarHostState)
        }
    }
    ThemeDialogs(
        dialogKeyState = dialogKeyState,
        themes = themes,
        onSaveTheme = onSaveTheme,
        onApplyTheme = onApplyTheme,
        onRenameTheme = onRenameTheme,
        onDuplicateTheme = onDuplicateTheme,
        onDeleteTheme = onDeleteTheme,
        onEditTheme = onEditTheme
    )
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
private fun ThemeCard(theme: Theme, onShowPreview: () -> Unit, onShowActions: () -> Unit) {
    val description: String = stringResource(
        if (theme.isCurrent) R.string.theme_current_description else R.string.theme_not_current_description,
        theme.name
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
                Text(text = theme.name, style = MaterialTheme.typography.titleMedium)
                if (theme.isCurrent) {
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
                contentDescription = stringResource(R.string.theme_actions, theme.name)
            )
        }
    }
}
