package feature.settings

import android.content.Context
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Card
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import core.data.themes.Theme
import core.ui.R as CoreUiR
import core.ui.composables.NameDialog
import core.ui.composables.SettingsActionRow
import core.ui.composables.SettingsEmptyState
import core.ui.composables.SettingsSectionTitle
import core.ui.composables.SettingsSnackbarHost
import core.ui.composables.SettingsStatusRow
import core.ui.composables.settingsContentPadding
import kotlinx.coroutines.flow.collectLatest
import org.koin.androidx.compose.koinViewModel

private val themeCardVerticalPadding: Dp = 8.dp
private val themeCardContentPadding: Dp = 16.dp

/** The Themes screen: Save current look, My themes with the current one pinned first, and Undo after applying. */
@Composable
fun ThemesScreen(viewModel: ThemesViewModel = koinViewModel()) {
    val themes: List<Theme>? by viewModel.themes.collectAsState()
    val hasThemeActionFailed: Boolean by viewModel.hasThemeActionFailed.collectAsState()
    val snackbarHostState: SnackbarHostState = remember { SnackbarHostState() }
    val context: Context = LocalContext.current
    LaunchedEffect(viewModel) {
        viewModel.themeAppliedEvents.collectLatest { event: ThemeAppliedEvent ->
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
    ThemesContent(
        themes = themes,
        onSaveTheme = viewModel::saveTheme,
        onApplyTheme = viewModel::applyTheme,
        hasThemeActionFailed = hasThemeActionFailed,
        snackbarHostState = snackbarHostState
    )
}

/** The Themes content: the Save current look row, My themes list and the Snackbar host. */
@Composable
internal fun ThemesContent(
    themes: List<Theme>?,
    onSaveTheme: (String) -> Unit,
    onApplyTheme: (Theme) -> Unit,
    hasThemeActionFailed: Boolean,
    snackbarHostState: SnackbarHostState = remember { SnackbarHostState() }
) {
    var showSaveDialog: Boolean by remember { mutableStateOf(false) }
    Column(modifier = Modifier.fillMaxSize()) {
        SettingsStatusRow(text = if (hasThemeActionFailed) stringResource(R.string.theme_action_failed) else null, isFailed = true)
        Box(modifier = Modifier.weight(1f).fillMaxWidth()) {
            LazyColumn(modifier = Modifier.fillMaxSize()) {
                item {
                    SettingsActionRow(
                        title = stringResource(R.string.save_current_look),
                        onClick = { showSaveDialog = true }
                    )
                }
                item { SettingsSectionTitle(R.string.my_themes) }
                if (themes != null) {
                    if (themes.isEmpty()) {
                        item { SettingsEmptyState(text = R.string.no_themes) }
                    } else {
                        items(items = themes, key = { theme -> theme.id }) { theme ->
                            ThemeCard(theme = theme, onApplyTheme = onApplyTheme)
                        }
                    }
                }
            }
            SettingsSnackbarHost(hostState = snackbarHostState)
        }
    }
    if (showSaveDialog) {
        NameDialog(
            title = stringResource(R.string.save_theme_title),
            confirmLabel = stringResource(R.string.save),
            isNameRequired = true,
            onConfirm = { name ->
                showSaveDialog = false
                onSaveTheme(name)
            },
            onDismiss = { showSaveDialog = false }
        )
    }
}

@Composable
private fun ThemeCard(theme: Theme, onApplyTheme: (Theme) -> Unit) {
    val description: String = stringResource(
        if (theme.isCurrent) R.string.theme_current_description else R.string.theme_not_current_description,
        theme.name
    )
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = settingsContentPadding, vertical = themeCardVerticalPadding)
            .clickable(role = Role.Button, onClick = { onApplyTheme(theme) })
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
}
