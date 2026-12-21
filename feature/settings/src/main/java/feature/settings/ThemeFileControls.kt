package feature.settings

import androidx.annotation.StringRes
import androidx.compose.runtime.Composable
import androidx.compose.ui.res.stringResource
import core.data.themes.ThemeExportState
import core.ui.composables.SettingsStatusRow

internal const val THEME_EXPORT_PROGRESS_TEST_TAG: String = "theme-export-progress"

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
                state.displayName
            )

            ThemeExportState.Failed -> stringResource(R.string.theme_export_failed)

            is ThemeExportState.ShareFailed -> leftOutStatusText(
                text = R.string.theme_export_share_failed,
                textWithLeftOut = R.string.theme_export_share_failed_with_left_out,
                leftOutFontNames = state.leftOutFontNames
            )
        },
        isFailed = state == ThemeExportState.Failed || state is ThemeExportState.ShareFailed,
        progressTestTag = if (state == ThemeExportState.Running) THEME_EXPORT_PROGRESS_TEST_TAG else null
    )
}

/** [text], or [textWithLeftOut] naming what the Theme file left out after [formatArguments]. */
@Composable
private fun leftOutStatusText(
    @StringRes text: Int,
    @StringRes textWithLeftOut: Int,
    leftOutFontNames: List<String>,
    vararg formatArguments: String
): String = if (leftOutFontNames.isEmpty()) {
    stringResource(text, *formatArguments)
} else {
    stringResource(textWithLeftOut, *formatArguments, formatFontNames(names = leftOutFontNames))
}

@Composable
private fun formatFontNames(names: List<String>): String = names.joinToString(separator = stringResource(R.string.font_name_separator))
