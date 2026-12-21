package feature.settings

import android.content.Context
import androidx.annotation.StringRes
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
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
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.lifecycle.compose.dropUnlessResumed
import compose.icons.FontAwesomeIcons
import compose.icons.fontawesomeicons.Solid
import compose.icons.fontawesomeicons.solid.Copy
import compose.icons.fontawesomeicons.solid.FileDownload
import compose.icons.fontawesomeicons.solid.PencilAlt
import compose.icons.fontawesomeicons.solid.ShareAlt
import compose.icons.fontawesomeicons.solid.SlidersH
import compose.icons.fontawesomeicons.solid.TrashAlt
import core.data.appearance.FontId
import core.data.themes.FIRST_THEME_COPY_NUMBER
import core.data.themes.ReadyMadeTheme
import core.data.themes.Theme
import core.data.themes.ThemeDuplicateNameFormatter
import core.data.themes.ThemeSnapshot
import core.data.themes.ThemeWallpaper
import core.data.wallpapers.IThemeWallpaperStore
import core.data.wallpapers.WallpaperTarget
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
import core.ui.themes.ThemeWallpaperPreview
import core.ui.themes.rememberThemeWallpaperPreview
import java.io.File
import java.io.Serializable

internal sealed interface ThemeDialogState {
    data object Closed : ThemeDialogState

    data object Saving : ThemeDialogState

    data class Previewing(val name: String, val snapshot: ThemeSnapshot, val wallpaper: ThemeWallpaper.Stored?) : ThemeDialogState

    data class ChoosingWallpaperTarget(val name: String, val snapshot: ThemeSnapshot, val wallpaper: ThemeWallpaper.Stored) :
        ThemeDialogState

    data class Actions(val theme: Theme) : ThemeDialogState

    data class Renaming(val theme: Theme) : ThemeDialogState

    data class Deleting(val theme: Theme) : ThemeDialogState

    data class ActionsReadyMade(val theme: ReadyMadeTheme, val name: String) : ThemeDialogState
}

/** The dialogs Themes opens on itself or on one Theme. */
internal enum class ThemeDialogKind { SAVING, PREVIEWING, CHOOSING_WALLPAPER_TARGET, ACTIONS, RENAMING, DELETING }

/** The open dialog and the id of its saved or ready-made Theme, small enough to survive Activity recreation. */
internal data class ThemeDialogKey(val kind: ThemeDialogKind, val savedThemeId: Long? = null, val readyMadeThemeId: String? = null) :
    Serializable {
    /** Whether this dialog's Theme cannot be looked up yet because its list is still loading. */
    fun isLoading(themes: List<Theme>?, readyMadeThemes: Map<ReadyMadeTheme, String>?): Boolean =
        (savedThemeId != null && themes == null) || (readyMadeThemeId != null && readyMadeThemes == null)

    /** The dialog on its Theme as it is now, or [ThemeDialogState.Closed] when that Theme is not listed. */
    fun resolve(themes: List<Theme>?, readyMadeThemes: Map<ReadyMadeTheme, String>?): ThemeDialogState {
        if (kind == ThemeDialogKind.SAVING) return ThemeDialogState.Saving
        themes?.firstOrNull { theme -> theme.id == savedThemeId }?.let { theme: Theme -> return resolveSaved(theme = theme) }
        return readyMadeThemes?.entries?.firstOrNull { (theme, _) -> theme.id == readyMadeThemeId }
            ?.let { (theme, name) -> resolveReadyMade(theme = theme, name = name) }
            ?: ThemeDialogState.Closed
    }

    private fun resolveSaved(theme: Theme): ThemeDialogState = when (kind) {
        ThemeDialogKind.SAVING -> ThemeDialogState.Saving

        ThemeDialogKind.PREVIEWING ->
            ThemeDialogState.Previewing(name = theme.name, snapshot = theme.snapshot, wallpaper = theme.wallpaper)

        ThemeDialogKind.CHOOSING_WALLPAPER_TARGET -> theme.wallpaper?.let { wallpaper: ThemeWallpaper.Stored ->
            ThemeDialogState.ChoosingWallpaperTarget(name = theme.name, snapshot = theme.snapshot, wallpaper = wallpaper)
        } ?: ThemeDialogState.Closed

        ThemeDialogKind.ACTIONS -> ThemeDialogState.Actions(theme = theme)

        ThemeDialogKind.RENAMING -> ThemeDialogState.Renaming(theme = theme)

        ThemeDialogKind.DELETING -> ThemeDialogState.Deleting(theme = theme)
    }

    private fun resolveReadyMade(theme: ReadyMadeTheme, name: String): ThemeDialogState = when (kind) {
        ThemeDialogKind.PREVIEWING -> ThemeDialogState.Previewing(name = name, snapshot = theme.snapshot, wallpaper = null)
        ThemeDialogKind.ACTIONS -> ThemeDialogState.ActionsReadyMade(theme = theme, name = name)
        else -> ThemeDialogState.Closed
    }
}

/** The dialog [dialogKeyState] opens on Themes or on one Theme, closed for good once its Theme is no longer listed. */
@Composable
internal fun ThemeDialogs(
    dialogKeyState: MutableState<ThemeDialogKey?>,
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
    onEditTheme: (Long) -> Unit,
    wallpaperStore: IThemeWallpaperStore,
    isApplyingTheme: Boolean
) {
    val context: Context = LocalContext.current
    val formatDuplicateName: ThemeDuplicateNameFormatter = remember(context) {
        { sourceName: String, copyNumber: Int ->
            formatDuplicateThemeName(context = context, sourceName = sourceName, copyNumber = copyNumber)
        }
    }
    var dialogKey: ThemeDialogKey? by dialogKeyState
    val dialogState: ThemeDialogState = dialogKey?.resolve(themes = themes, readyMadeThemes = readyMadeThemes) ?: ThemeDialogState.Closed
    val isDialogThemeGone: Boolean = dialogState == ThemeDialogState.Closed &&
        dialogKey?.isLoading(themes = themes, readyMadeThemes = readyMadeThemes) == false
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

        is ThemeDialogState.Previewing -> {
            val wallpaperFile: File? = remember(currentDialog.wallpaper, wallpaperStore) {
                currentDialog.wallpaper?.let(wallpaperStore::file)
            }
            val wallpaperPreview: ThemeWallpaperPreview = rememberThemeWallpaperPreview(
                file = wallpaperFile,
                hasWallpaper = currentDialog.wallpaper != null
            )
            ThemePreviewDialog(
                name = currentDialog.name,
                snapshot = currentDialog.snapshot,
                wallpaperPreview = wallpaperPreview,
                onDismiss = { dialogKey = null },
                actions = {
                    Button(
                        onClick = {
                            val wallpaper: ThemeWallpaper.Stored? = currentDialog.wallpaper
                            when {
                                wallpaper == null -> {
                                    dialogKey = null
                                    onApplyTheme(currentDialog.name, currentDialog.snapshot, ThemeWallpaperApplication.None)
                                }

                                wallpaperPreview == ThemeWallpaperPreview.Unavailable -> {
                                    dialogKey = null
                                    onApplyTheme(currentDialog.name, currentDialog.snapshot, ThemeWallpaperApplication.Unavailable)
                                }

                                else -> {
                                    dialogKey = dialogKey?.copy(kind = ThemeDialogKind.CHOOSING_WALLPAPER_TARGET)
                                }
                            }
                        },
                        enabled = !isApplyingTheme,
                        modifier = Modifier.fillMaxWidth().padding(settingsContentPadding)
                    ) {
                        Text(text = stringResource(R.string.apply))
                    }
                }
            )
        }

        is ThemeDialogState.ChoosingWallpaperTarget -> WallpaperTargetDialog(
            enabled = !isApplyingTheme,
            onTargetSelected = { target: WallpaperTarget ->
                dialogKey = null
                onApplyTheme(
                    currentDialog.name,
                    currentDialog.snapshot,
                    ThemeWallpaperApplication.ToTarget(wallpaper = currentDialog.wallpaper, target = target)
                )
            },
            onDismiss = { dialogKey = dialogKey?.copy(kind = ThemeDialogKind.PREVIEWING) }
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
                    icon = FontAwesomeIcons.Solid.FileDownload,
                    label = R.string.save_theme_to_file,
                    onClick = {
                        dialogKey = null
                        onSaveThemeToFile(currentDialog.theme)
                    }
                ),
                ThemeAction(
                    icon = FontAwesomeIcons.Solid.ShareAlt,
                    label = R.string.share_theme,
                    onClick = {
                        dialogKey = null
                        onShareTheme(currentDialog.theme)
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

        is ThemeDialogState.ActionsReadyMade -> ThemeActionsSheet(
            title = currentDialog.name,
            onDismiss = { dialogKey = null },
            actions = listOf(
                ThemeAction(
                    icon = FontAwesomeIcons.Solid.SlidersH,
                    label = R.string.edit_theme,
                    onClick = {
                        dialogKey = null
                        onEditReadyMadeTheme(currentDialog.theme, currentDialog.name, formatDuplicateName)
                    }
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
internal fun ThemePreviewDialog(
    name: String,
    snapshot: ThemeSnapshot,
    wallpaperPreview: ThemeWallpaperPreview,
    onDismiss: () -> Unit,
    previewFontFiles: Map<FontId, File> = emptyMap(),
    notices: (@Composable () -> Unit)? = null,
    actions: @Composable () -> Unit
) {
    FullScreenDialog(onDismissRequest = onDismiss, modifier = Modifier.safeDrawingPadding()) {
        SettingsDialogHeader(
            title = name,
            onDismiss = onDismiss,
            modifier = Modifier.fillMaxWidth().padding(end = settingsContentPadding)
        )
        ThemePreview(
            snapshot = snapshot,
            contentDescription = stringResource(CoreUiR.string.preview_of, name),
            wallpaperPreview = wallpaperPreview,
            previewFontFiles = previewFontFiles,
            modifier = Modifier.weight(1f).fillMaxWidth()
        )
        notices?.invoke()
        if (wallpaperPreview == ThemeWallpaperPreview.Unavailable) {
            ThemePreviewNotice(text = stringResource(R.string.theme_wallpaper_unavailable))
        }
        actions()
    }
}

@Composable
private fun ThemePreviewNotice(text: String) {
    Text(
        text = text,
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = settingsContentPadding, vertical = themeCardVerticalPadding)
            .semantics { liveRegion = LiveRegionMode.Polite },
        style = MaterialTheme.typography.bodyMedium,
        color = MaterialTheme.colorScheme.error
    )
}

@Composable
internal fun WallpaperTargetDialog(enabled: Boolean, onTargetSelected: (WallpaperTarget) -> Unit, onDismiss: () -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(text = stringResource(R.string.wallpaper_target_title)) },
        text = { Text(text = stringResource(R.string.wallpaper_target_body)) },
        confirmButton = {
            Row {
                TextButton(onClick = { onTargetSelected(WallpaperTarget.HOME) }, enabled = enabled) {
                    Text(text = stringResource(R.string.wallpaper_target_home_only))
                }
                TextButton(onClick = { onTargetSelected(WallpaperTarget.BOTH) }, enabled = enabled) {
                    Text(text = stringResource(R.string.both))
                }
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(text = stringResource(CoreUiR.string.cancel))
            }
        }
    )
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
