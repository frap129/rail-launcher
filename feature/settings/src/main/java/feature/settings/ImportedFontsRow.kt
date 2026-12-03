package feature.settings

import android.net.Uri
import androidx.activity.compose.ManagedActivityResultLauncher
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ListItem
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import core.data.fonts.ImportedFont
import core.data.fonts.label
import core.ui.R as CoreUiR
import core.ui.composables.RowRemoveButton
import core.ui.composables.SettingsActionRow
import core.ui.composables.SettingsErrorText
import core.ui.composables.dialogListMaxHeight

private val FONT_FILE_MIME_TYPES: Array<String> = arrayOf(
    "font/*",
    "application/font-sfnt",
    "application/octet-stream",
    "application/vnd.ms-opentype",
    "application/x-font-opentype",
    "application/x-font-ttf"
)

/** The row that imports a .ttf or .otf file, with the message shown when Rail cannot use the picked file. */
@Composable
internal fun ImportFontRow(failure: FontImportFailure?, onImportFont: (Uri) -> Unit) {
    val launcher: ManagedActivityResultLauncher<Array<String>, Uri?> =
        rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri -> uri?.let(onImportFont) }
    Column {
        SettingsActionRow(
            title = stringResource(R.string.import_font_file),
            supportingText = stringResource(R.string.import_font_file_summary),
            onClick = { launcher.launch(FONT_FILE_MIME_TYPES) }
        )
        if (failure != null) {
            SettingsErrorText(
                text = stringResource(
                    when (failure) {
                        FontImportFailure.NOT_A_FONT -> R.string.import_font_failed
                        FontImportFailure.TOO_LARGE -> R.string.import_font_too_large
                    }
                )
            )
        }
    }
}

/** The row that lists the Imported fonts and removes the one the user picks. */
@Composable
internal fun ImportedFontsRow(importedFonts: List<ImportedFont>, onRemoveFont: (ImportedFont) -> Unit) {
    var showDialog: Boolean by remember { mutableStateOf(false) }
    SettingsActionRow(
        title = stringResource(R.string.imported_fonts),
        onClick = { showDialog = true }
    )
    if (showDialog) {
        ImportedFontsDialog(
            importedFonts = importedFonts,
            onRemoveFont = { font ->
                onRemoveFont(font)
                showDialog = false
            },
            onDismiss = { showDialog = false }
        )
    }
}

@Composable
private fun ImportedFontsDialog(importedFonts: List<ImportedFont>, onRemoveFont: (ImportedFont) -> Unit, onDismiss: () -> Unit) {
    val importedFallback: String = stringResource(R.string.imported_font)
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.imported_fonts)) },
        text = {
            LazyColumn(modifier = Modifier.heightIn(max = dialogListMaxHeight)) {
                items(items = importedFonts, key = { font -> font.fontId.value }) { font ->
                    val fontName: String = font.label(fallback = importedFallback)
                    ListItem(
                        headlineContent = { Text(fontName) },
                        trailingContent = {
                            RowRemoveButton(
                                contentDescription = stringResource(CoreUiR.string.remove_item, fontName),
                                onClick = { onRemoveFont(font) }
                            )
                        }
                    )
                }
            }
        },
        confirmButton = {},
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(stringResource(CoreUiR.string.done))
            }
        }
    )
}
