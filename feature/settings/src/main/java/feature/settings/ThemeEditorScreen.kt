package feature.settings

import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.activity.compose.ManagedActivityResultLauncher
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.annotation.StringRes
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.lifecycle.compose.dropUnlessResumed
import androidx.navigation.NavType
import androidx.navigation.navArgument
import core.data.themes.toAppearanceSettings
import core.data.wallpapers.IThemeWallpaperStore
import core.data.wallpapers.WallpaperImportFailure
import core.ui.R as CoreUiR
import core.ui.composables.DestructiveConfirmationDialog
import core.ui.composables.SaveThemeNameDialog
import core.ui.composables.SettingsActionRow
import core.ui.composables.SettingsDialogHeader
import core.ui.composables.SettingsErrorText
import core.ui.composables.SettingsSectionTitle
import core.ui.composables.settingsContentPadding
import core.ui.model.data.Destination
import core.ui.model.data.NO_THEME_ID
import core.ui.model.data.THEME_EDITOR_ROUTE_PATTERN
import core.ui.model.data.THEME_EDITOR_THEME_ID_ARGUMENT
import core.ui.settings.HeaderFormatRows
import core.ui.settings.HeaderLayoutRows
import core.ui.settings.HeaderPartVisibilityRows
import core.ui.settings.IconsSectionSettings
import core.ui.settings.themeAppearanceItems
import core.ui.settings.themeIconItems
import core.ui.themes.ThemePreview
import core.ui.themes.ThemeWallpaperPreview
import core.ui.themes.rememberThemeWallpaperPreview
import core.util.runLogged
import java.io.File
import kotlinx.coroutines.flow.collectLatest
import org.koin.androidx.compose.koinViewModel
import org.koin.compose.koinInject

private const val PREVIEW_WEIGHT: Float = 0.4f
private const val CONTROLS_WEIGHT: Float = 0.6f

/** The Theme editor destination route. */
val themeEditorDestination: Destination = Destination(
    route = THEME_EDITOR_ROUTE_PATTERN,
    content = { navController, _ ->
        ThemeEditorScreen(onClose = { navController.navigateUp() })
    },
    arguments = listOf(
        navArgument(THEME_EDITOR_THEME_ID_ARGUMENT) {
            type = NavType.LongType
            defaultValue = NO_THEME_ID
        }
    )
)

/** The Theme editor: a live Home preview above the shared Appearance, Icon and Header controls, saving a draft. */
@Composable
fun ThemeEditorScreen(
    onClose: () -> Unit,
    viewModel: ThemeEditorViewModel = koinViewModel(),
    wallpaperStore: IThemeWallpaperStore = koinInject()
) {
    val state: ThemeEditorUiState? = viewModel.uiState.collectAsState().value
    val wallpaperFile: File? = remember(state?.wallpaper, wallpaperStore) { state?.wallpaper?.let(wallpaperStore::file) }
    val wallpaperPreview: ThemeWallpaperPreview = rememberThemeWallpaperPreview(
        file = wallpaperFile,
        hasWallpaper = state?.wallpaper != null
    )
    val wallpaperPicker: ManagedActivityResultLauncher<PickVisualMediaRequest, Uri?> =
        rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri: Uri? ->
            uri?.let(viewModel::importWallpaper)
        }
    var showDiscardDialog: Boolean by rememberSaveable { mutableStateOf(false) }
    var showNameDialog: Boolean by rememberSaveable { mutableStateOf(false) }
    LaunchedEffect(viewModel) {
        viewModel.events.collectLatest { event: ThemeEditorEvent ->
            runLogged(message = "Failed to handle a Theme editor event") {
                when (event) {
                    ThemeEditorEvent.Saved, ThemeEditorEvent.ThemeNotFound -> onClose()
                }
            }
        }
    }
    val requestClose: () -> Unit = {
        if (state?.isSaving != true) {
            if (state?.isDirty == true) {
                showDiscardDialog = true
            } else {
                onClose()
            }
        }
    }
    BackHandler(enabled = state?.isDirty == true || state?.isSaving == true, onBack = requestClose)
    SettingsBackground {
        if (state != null) {
            val title: String = when (val mode = state.mode) {
                ThemeEditorMode.Create -> stringResource(R.string.create_theme)
                is ThemeEditorMode.Edit -> mode.name
            }
            Column(modifier = Modifier.fillMaxSize().safeDrawingPadding()) {
                SettingsDialogHeader(
                    title = title,
                    onDismiss = dropUnlessResumed(block = requestClose),
                    modifier = Modifier.fillMaxWidth(),
                    trailingContent = {
                        TextButton(
                            onClick = {
                                if (state.mode is ThemeEditorMode.Create) {
                                    showNameDialog = true
                                } else {
                                    viewModel.saveEditedTheme()
                                }
                            },
                            enabled = !state.isSaving,
                            modifier = Modifier.padding(end = settingsContentPadding)
                        ) {
                            Text(stringResource(CoreUiR.string.save))
                        }
                    }
                )
                state.saveFailure?.let { failure: ThemeEditorSaveFailure ->
                    SettingsErrorText(text = stringResource(failure.messageResource()))
                }
                ThemePreview(
                    snapshot = state.draft,
                    contentDescription = stringResource(CoreUiR.string.preview_of, title),
                    modifier = Modifier.fillMaxWidth().weight(PREVIEW_WEIGHT),
                    wallpaperPreview = wallpaperPreview
                )
                LazyColumn(modifier = Modifier.fillMaxWidth().weight(CONTROLS_WEIGHT)) {
                    item { SettingsSectionTitle(R.string.wallpaper) }
                    item {
                        SettingsActionRow(
                            title = stringResource(
                                if (state.wallpaper == null) R.string.add_wallpaper else R.string.replace_wallpaper
                            ),
                            onClick = {
                                wallpaperPicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
                            },
                            enabled = !state.isSaving
                        )
                    }
                    if (state.wallpaper != null) {
                        item {
                            SettingsActionRow(
                                title = stringResource(R.string.remove_wallpaper),
                                onClick = viewModel::removeWallpaper,
                                enabled = !state.isSaving
                            )
                        }
                    }
                    state.wallpaperImportFailure?.let { failure: WallpaperImportFailure ->
                        item { SettingsErrorText(text = stringResource(failure.messageResource())) }
                    }
                    if (wallpaperPreview == ThemeWallpaperPreview.Unavailable) {
                        item { SettingsErrorText(text = stringResource(R.string.theme_wallpaper_unavailable)) }
                    }
                    item { SettingsSectionTitle(R.string.appearance) }
                    themeAppearanceItems(
                        settings = state.draft.toAppearanceSettings(),
                        fonts = state.fonts,
                        fontImportFailure = state.fontImportFailure,
                        actions = viewModel
                    )
                    item { SettingsSectionTitle(R.string.icons) }
                    themeIconItems(
                        iconPacks = state.iconPacks,
                        selectedIconPack = state.selectedIconPack,
                        settings = IconsSectionSettings(
                            iconShape = state.draft.iconShape,
                            reshapeOldIcons = state.draft.reshapeOldIcons,
                            iconStyle = state.draft.iconStyle,
                            dotColor = state.draft.dotColor,
                            autoFill = state.draft.autoFill
                        ),
                        actions = viewModel,
                        isSelectedIconPackUnavailable = state.isIconPackUnavailable == true
                    )
                    item { SettingsSectionTitle(R.string.header) }
                    item {
                        HeaderPartVisibilityRows(
                            clockVisible = state.draft.clockVisible,
                            dateVisible = state.draft.dateVisible,
                            canHideClock = state.canHideClock,
                            canHideDate = state.canHideDate,
                            enabled = true,
                            actions = viewModel,
                            lastPartSupportingText = stringResource(R.string.theme_editor_header_last_part_supporting_text)
                        )
                    }
                    item {
                        HeaderFormatRows(
                            clockStyle = state.draft.clockStyle,
                            clockStylePreviews = state.clockStylePreviews,
                            timeFormat = state.draft.timeFormat,
                            showAmPm = state.draft.showAmPm,
                            canShowAmPm = state.canShowAmPm,
                            batteryVisibility = state.draft.batteryVisibility,
                            clockVisible = state.draft.clockVisible,
                            dateVisible = state.draft.dateVisible,
                            enabled = true,
                            actions = viewModel
                        )
                    }
                    item {
                        HeaderLayoutRows(
                            dateFormatOptions = state.dateFormatOptions,
                            dateFormat = state.draft.dateFormat,
                            alignment = state.draft.alignment,
                            headerSize = state.draft.headerSize,
                            enabled = true,
                            actions = viewModel
                        )
                    }
                }
            }
        }
    }
    if (showDiscardDialog) {
        DestructiveConfirmationDialog(
            title = stringResource(R.string.discard_theme_changes_title),
            body = stringResource(R.string.discard_theme_changes_body),
            confirmLabel = stringResource(R.string.discard),
            onConfirm = dropUnlessResumed {
                showDiscardDialog = false
                viewModel.discardDraft()
                onClose()
            },
            onDismiss = { showDiscardDialog = false }
        )
    }
    if (showNameDialog) {
        SaveThemeNameDialog(
            onConfirm = { name ->
                showNameDialog = false
                viewModel.saveNewTheme(name = name)
            },
            onDismiss = { showNameDialog = false }
        )
    }
}

@StringRes
private fun WallpaperImportFailure.messageResource(): Int = when (this) {
    WallpaperImportFailure.TOO_LARGE -> R.string.wallpaper_import_too_large
    WallpaperImportFailure.NOT_AN_IMAGE -> R.string.wallpaper_import_not_an_image
    WallpaperImportFailure.READ_FAILED -> R.string.wallpaper_import_read_failed
    WallpaperImportFailure.SAVE_FAILED -> R.string.wallpaper_import_save_failed
}

@StringRes
private fun ThemeEditorSaveFailure.messageResource(): Int = when (this) {
    ThemeEditorSaveFailure.WALLPAPER -> R.string.theme_editor_save_failed_wallpaper
    ThemeEditorSaveFailure.GENERAL -> R.string.theme_save_failed
}
