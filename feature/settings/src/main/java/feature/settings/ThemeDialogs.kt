package feature.settings

import android.content.Context
import androidx.annotation.StringRes
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.material3.Button
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.lifecycle.compose.dropUnlessResumed
import compose.icons.FontAwesomeIcons
import compose.icons.fontawesomeicons.Solid
import compose.icons.fontawesomeicons.solid.Copy
import compose.icons.fontawesomeicons.solid.PencilAlt
import compose.icons.fontawesomeicons.solid.SlidersH
import compose.icons.fontawesomeicons.solid.TrashAlt
import core.data.themes.FIRST_THEME_COPY_NUMBER
import core.data.themes.Theme
import core.data.themes.ThemeDuplicateNameFormatter
import core.ui.R as CoreUiR
import core.ui.composables.DestructiveConfirmationDialog
import core.ui.composables.FullScreenDialog
import core.ui.composables.NameDialog
import core.ui.composables.RailBottomSheet
import core.ui.composables.SaveThemeNameDialog
import core.ui.composables.SettingsDialogHeader
import core.ui.composables.SheetActionRow
import core.ui.composables.SheetTextTitle
import core.ui.composables.settingsContentPadding
import core.ui.themes.ThemePreview
import java.io.Serializable

internal sealed interface ThemeDialogState {
    data object Closed : ThemeDialogState

    data object Saving : ThemeDialogState

    data class Previewing(val theme: Theme) : ThemeDialogState

    data class Actions(val theme: Theme) : ThemeDialogState

    data class Renaming(val theme: Theme) : ThemeDialogState

    data class Deleting(val theme: Theme) : ThemeDialogState
}

/** The dialogs Themes opens on itself or on one Theme. */
internal enum class ThemeDialogKind { SAVING, PREVIEWING, ACTIONS, RENAMING, DELETING }

/** The open dialog and the id of its Theme, small enough to survive Activity recreation. */
internal data class ThemeDialogKey(val kind: ThemeDialogKind, val savedThemeId: Long? = null) : Serializable {
    /** The dialog on its Theme in [themes] as it is now, or [ThemeDialogState.Closed] when that Theme is not listed. */
    fun resolve(themes: List<Theme>?): ThemeDialogState {
        if (kind == ThemeDialogKind.SAVING) return ThemeDialogState.Saving
        return themes?.firstOrNull { theme -> theme.id == savedThemeId }?.let(::resolveSaved) ?: ThemeDialogState.Closed
    }

    private fun resolveSaved(theme: Theme): ThemeDialogState = when (kind) {
        ThemeDialogKind.SAVING -> ThemeDialogState.Saving
        ThemeDialogKind.PREVIEWING -> ThemeDialogState.Previewing(theme = theme)
        ThemeDialogKind.ACTIONS -> ThemeDialogState.Actions(theme = theme)
        ThemeDialogKind.RENAMING -> ThemeDialogState.Renaming(theme = theme)
        ThemeDialogKind.DELETING -> ThemeDialogState.Deleting(theme = theme)
    }
}

/** The dialog [dialogKeyState] opens on Themes or on one Theme, closed for good once its Theme is no longer listed. */
@Composable
internal fun ThemeDialogs(
    dialogKeyState: MutableState<ThemeDialogKey?>,
    themes: List<Theme>?,
    onSaveTheme: (String) -> Unit,
    onApplyTheme: (Theme) -> Unit,
    onRenameTheme: (Theme, String) -> Unit,
    onDuplicateTheme: (Theme, ThemeDuplicateNameFormatter) -> Unit,
    onDeleteTheme: (Theme) -> Unit,
    onEditTheme: (Long) -> Unit
) {
    val context: Context = LocalContext.current
    val formatDuplicateName: ThemeDuplicateNameFormatter = remember(context) {
        { sourceName: String, copyNumber: Int ->
            formatDuplicateThemeName(context = context, sourceName = sourceName, copyNumber = copyNumber)
        }
    }
    var dialogKey: ThemeDialogKey? by dialogKeyState
    val dialogState: ThemeDialogState = dialogKey?.resolve(themes = themes) ?: ThemeDialogState.Closed
    val isDialogThemeGone: Boolean = dialogKey != null && themes != null && dialogState == ThemeDialogState.Closed
    if (isDialogThemeGone) {
        LaunchedEffect(Unit) { dialogKey = null }
    }
    when (val currentDialog: ThemeDialogState = dialogState) {
        ThemeDialogState.Closed -> Unit

        ThemeDialogState.Saving -> SaveThemeNameDialog(
            onConfirm = { name ->
                dialogKey = null
                onSaveTheme(name)
            },
            onDismiss = { dialogKey = null }
        )

        is ThemeDialogState.Previewing -> ThemePreviewDialog(
            theme = currentDialog.theme,
            onApply = {
                dialogKey = null
                onApplyTheme(currentDialog.theme)
            },
            onDismiss = { dialogKey = null }
        )

        is ThemeDialogState.Actions -> ThemeActionsSheet(
            title = currentDialog.theme.name,
            onDismiss = { dialogKey = null },
            actions = listOf(
                ThemeAction(
                    icon = FontAwesomeIcons.Solid.SlidersH,
                    label = R.string.edit_theme,
                    onClick = dropUnlessResumed {
                        dialogKey = null
                        onEditTheme(currentDialog.theme.id)
                    }
                ),
                ThemeAction(
                    icon = FontAwesomeIcons.Solid.PencilAlt,
                    label = R.string.rename_theme,
                    onClick = { dialogKey = dialogKey?.copy(kind = ThemeDialogKind.RENAMING) }
                ),
                ThemeAction(
                    icon = FontAwesomeIcons.Solid.Copy,
                    label = R.string.duplicate_theme,
                    onClick = {
                        dialogKey = null
                        onDuplicateTheme(currentDialog.theme, formatDuplicateName)
                    }
                ),
                ThemeAction(
                    icon = FontAwesomeIcons.Solid.TrashAlt,
                    label = R.string.delete_theme,
                    onClick = { dialogKey = dialogKey?.copy(kind = ThemeDialogKind.DELETING) }
                )
            )
        )

        is ThemeDialogState.Renaming -> NameDialog(
            initialName = currentDialog.theme.name,
            title = stringResource(R.string.rename_theme),
            confirmLabel = stringResource(CoreUiR.string.done),
            isNameRequired = true,
            onConfirm = { name ->
                dialogKey = null
                onRenameTheme(currentDialog.theme, name)
            },
            onDismiss = { dialogKey = null }
        )

        is ThemeDialogState.Deleting -> DestructiveConfirmationDialog(
            title = stringResource(CoreUiR.string.delete_title, currentDialog.theme.name),
            body = stringResource(R.string.delete_theme_body),
            confirmLabel = stringResource(R.string.delete_theme),
            onConfirm = {
                dialogKey = null
                onDeleteTheme(currentDialog.theme)
            },
            onDismiss = { dialogKey = null }
        )
    }
}

@Composable
private fun ThemePreviewDialog(theme: Theme, onApply: () -> Unit, onDismiss: () -> Unit) {
    FullScreenDialog(onDismissRequest = onDismiss, modifier = Modifier.safeDrawingPadding()) {
        SettingsDialogHeader(
            title = theme.name,
            onDismiss = onDismiss,
            modifier = Modifier.fillMaxWidth().padding(end = settingsContentPadding)
        )
        ThemePreview(
            snapshot = theme.snapshot,
            contentDescription = stringResource(CoreUiR.string.preview_of, theme.name),
            modifier = Modifier.weight(1f).fillMaxWidth()
        )
        Button(
            onClick = onApply,
            modifier = Modifier.fillMaxWidth().padding(settingsContentPadding)
        ) {
            Text(text = stringResource(R.string.apply))
        }
    }
}

private fun formatDuplicateThemeName(context: Context, sourceName: String, copyNumber: Int): String =
    if (copyNumber == FIRST_THEME_COPY_NUMBER) {
        context.getString(R.string.theme_duplicate_name, sourceName)
    } else {
        context.getString(R.string.theme_duplicate_name_numbered, sourceName, copyNumber)
    }

private data class ThemeAction(val icon: ImageVector, @StringRes val label: Int, val onClick: () -> Unit)

@Composable
private fun ThemeActionsSheet(title: String, onDismiss: () -> Unit, actions: List<ThemeAction>) {
    RailBottomSheet(onDismissRequest = onDismiss) {
        Column(modifier = Modifier.fillMaxWidth()) {
            SheetTextTitle(title = title)
            actions.forEach { action: ThemeAction ->
                SheetActionRow(
                    imageVector = action.icon,
                    label = stringResource(action.label),
                    onClick = action.onClick
                )
            }
        }
    }
}
