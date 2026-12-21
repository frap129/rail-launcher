package feature.settings

import androidx.annotation.StringRes
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import core.data.themes.ThemeExportState
import core.data.themes.ThemeImportPreview
import core.data.themes.ThemeImportRejection
import core.data.wallpapers.WallpaperTarget
import core.ui.composables.SettingsStatusRow
import core.ui.composables.settingsContentPadding
import core.ui.themes.ThemeWallpaperPreview
import core.ui.themes.rememberThemeWallpaperPreview

internal const val THEME_EXPORT_PROGRESS_TEST_TAG: String = "theme-export-progress"
internal const val THEME_IMPORT_PROGRESS_TEST_TAG: String = "theme-import-progress"
private val importNoticesMaxHeight: Dp = 96.dp
private val importActionSpacing: Dp = 8.dp

@Composable
internal fun ThemeImportPreviewDialog(
    preview: ThemeImportPreview,
    isImporting: Boolean,
    isApplyingTheme: Boolean,
    isChoosingWallpaperTarget: Boolean,
    onChoosingWallpaperTargetChange: (Boolean) -> Unit,
    onAddToMyThemes: () -> Unit,
    onAddAndApply: (WallpaperTarget?) -> Unit,
    onDismiss: () -> Unit
) {
    val wallpaperPreview: ThemeWallpaperPreview = rememberThemeWallpaperPreview(
        file = preview.previewWallpaperFile,
        hasWallpaper = preview.previewWallpaperFile != null
    )
    ThemePreviewDialog(
        name = preview.name,
        snapshot = preview.snapshot,
        wallpaperPreview = wallpaperPreview,
        previewFontFiles = preview.previewFontFiles,
        notices = { ThemeImportNotices(preview = preview) },
        onDismiss = onDismiss,
        actions = {
            Column(
                modifier = Modifier.fillMaxWidth().padding(settingsContentPadding),
                verticalArrangement = Arrangement.spacedBy(importActionSpacing)
            ) {
                OutlinedButton(
                    onClick = onAddToMyThemes,
                    enabled = !isImporting,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(text = stringResource(R.string.theme_import_add_to_my_themes))
                }
                Button(
                    onClick = {
                        if (preview.previewWallpaperFile == null ||
                            wallpaperPreview == ThemeWallpaperPreview.Unavailable
                        ) {
                            onAddAndApply(null)
                        } else {
                            onChoosingWallpaperTargetChange(true)
                        }
                    },
                    enabled = !isImporting && !isApplyingTheme,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(text = stringResource(R.string.theme_import_add_and_apply))
                }
            }
        }
    )
    if (isChoosingWallpaperTarget) {
        WallpaperTargetDialog(
            enabled = !isApplyingTheme,
            onTargetSelected = { target: WallpaperTarget ->
                onChoosingWallpaperTargetChange(false)
                onAddAndApply(target)
            },
            onDismiss = { onChoosingWallpaperTargetChange(false) }
        )
    }
}

/** What the Theme file lacks, scrolling within a bounded height so the Add actions below stay on screen. */
@Composable
private fun ThemeImportNotices(preview: ThemeImportPreview) {
    val missingIconPackPackage: String? = preview.missingIconPackPackage
    if (missingIconPackPackage == null && preview.missingFontNames.isEmpty() && !preview.hasOmittedWallpaper) return
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = settingsContentPadding, vertical = themeCardVerticalPadding)
            .heightIn(max = importNoticesMaxHeight)
            .verticalScroll(rememberScrollState())
            .semantics(mergeDescendants = true) { liveRegion = LiveRegionMode.Polite }
    ) {
        if (missingIconPackPackage != null) {
            Text(
                text = stringResource(R.string.theme_import_missing_icon_pack, missingIconPackPackage),
                style = MaterialTheme.typography.bodyMedium
            )
        }
        if (preview.missingFontNames.isNotEmpty()) {
            Text(
                text = stringResource(
                    R.string.theme_import_missing_fonts,
                    formatFontNames(names = preview.missingFontNames)
                ),
                style = MaterialTheme.typography.bodyMedium
            )
        }
        if (preview.hasOmittedWallpaper) {
            Text(
                text = stringResource(R.string.theme_import_omitted_wallpaper),
                style = MaterialTheme.typography.bodyMedium
            )
        }
    }
}

/** The progress, success or failure of the last Theme file write or share, announced to accessibility services as it changes. */
@Composable
internal fun ThemeExportStatusRow(state: ThemeExportState) {
    SettingsStatusRow(
        text = when (state) {
            ThemeExportState.Idle -> null

            ThemeExportState.Running -> stringResource(R.string.theme_export_saving)

            is ThemeExportState.Written -> leftOutStatusText(
                text = R.string.saved_to_downloads,
                textWithLeftOut = R.string.theme_export_saved_with_left_out,
                leftOutFontNames = state.leftOutFontNames,
                isWallpaperLeftOut = state.isWallpaperLeftOut,
                state.displayName
            )

            ThemeExportState.Failed -> stringResource(R.string.theme_save_failed)

            is ThemeExportState.ShareFailed -> leftOutStatusText(
                text = R.string.theme_export_share_failed,
                textWithLeftOut = R.string.theme_export_share_failed_with_left_out,
                leftOutFontNames = state.leftOutFontNames,
                isWallpaperLeftOut = state.isWallpaperLeftOut
            )
        },
        isFailed = state == ThemeExportState.Failed || state is ThemeExportState.ShareFailed,
        progressTestTag = if (state == ThemeExportState.Running) THEME_EXPORT_PROGRESS_TEST_TAG else null
    )
}

/** The progress, success, refusal or failure of the last Theme import, announced as it changes. */
@Composable
internal fun ThemeImportStatusRow(state: ThemeImportState) {
    SettingsStatusRow(
        text = when (state) {
            ThemeImportState.Idle -> null
            ThemeImportState.Reading -> stringResource(R.string.theme_import_checking)
            is ThemeImportState.Previewing -> null
            is ThemeImportState.Importing -> stringResource(R.string.theme_import_adding)
            is ThemeImportState.Added -> stringResource(R.string.theme_import_added, state.themeName)
            is ThemeImportState.Rejected -> stringResource(state.rejection.messageResource())
            ThemeImportState.Failed -> stringResource(R.string.theme_import_failed)
        },
        isFailed = state is ThemeImportState.Rejected || state == ThemeImportState.Failed,
        progressTestTag = if (state == ThemeImportState.Reading || state is ThemeImportState.Importing) {
            THEME_IMPORT_PROGRESS_TEST_TAG
        } else {
            null
        }
    )
}

@StringRes
private fun ThemeImportRejection.messageResource(): Int = when (this) {
    ThemeImportRejection.NOT_A_THEME_FILE -> R.string.theme_import_rejected_not_a_theme
    ThemeImportRejection.MALFORMED_MANIFEST -> R.string.theme_import_rejected_malformed_manifest
    ThemeImportRejection.UNSUPPORTED_VERSION -> R.string.theme_import_rejected_unsupported_version
    ThemeImportRejection.MADE_BY_NEWER_RAIL -> R.string.theme_import_rejected_made_by_newer_rail
    ThemeImportRejection.UNSAFE_PATH -> R.string.theme_import_rejected_unsafe_path
    ThemeImportRejection.ENTRY_TOO_LARGE -> R.string.theme_import_rejected_entry_too_large
    ThemeImportRejection.TOO_LARGE -> R.string.theme_import_rejected_too_large
    ThemeImportRejection.TRUNCATED -> R.string.theme_import_rejected_truncated
    ThemeImportRejection.UNLOADABLE_FONT -> R.string.theme_import_rejected_unloadable_font
    ThemeImportRejection.UNLOADABLE_WALLPAPER -> R.string.theme_import_rejected_unloadable_wallpaper
    ThemeImportRejection.READ_FAILED -> R.string.theme_import_rejected_read_failed
}

/** [text], or [textWithLeftOut] naming what the Theme file left out after [formatArguments]. */
@Composable
private fun leftOutStatusText(
    @StringRes text: Int,
    @StringRes textWithLeftOut: Int,
    leftOutFontNames: List<String>,
    isWallpaperLeftOut: Boolean,
    vararg formatArguments: String
): String {
    val leftOut: String = leftOutDescription(leftOutFontNames = leftOutFontNames, isWallpaperLeftOut = isWallpaperLeftOut)
    return if (leftOut.isEmpty()) {
        stringResource(text, *formatArguments)
    } else {
        stringResource(textWithLeftOut, *formatArguments, leftOut)
    }
}

@Composable
private fun leftOutDescription(leftOutFontNames: List<String>, isWallpaperLeftOut: Boolean): String {
    val parts: List<String> = buildList {
        if (leftOutFontNames.isNotEmpty()) {
            add(
                stringResource(R.string.theme_export_left_out_fonts, formatFontNames(names = leftOutFontNames))
            )
        }
        if (isWallpaperLeftOut) add(stringResource(R.string.theme_export_left_out_wallpaper))
    }
    return parts.joinToString(separator = stringResource(R.string.theme_export_left_out_separator))
}

@Composable
private fun formatFontNames(names: List<String>): String = names.joinToString(separator = stringResource(R.string.font_name_separator))
