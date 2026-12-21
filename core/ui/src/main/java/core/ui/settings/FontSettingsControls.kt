package core.ui.settings

import android.net.Uri
import androidx.activity.compose.ManagedActivityResultLauncher
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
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
import core.data.appearance.FontId
import core.data.appearance.canDrawFont
import core.data.fonts.FontImportResult
import core.data.fonts.ImportedFont
import core.data.fonts.label
import core.ui.R as CoreUiR
import core.ui.composables.RowRemoveButton
import core.ui.composables.SettingsActionRow
import core.ui.composables.SettingsErrorText
import core.ui.composables.SingleChoiceOption
import core.ui.composables.SingleChoiceSettingsRow
import core.ui.composables.dialogListMaxHeight
import core.ui.theme.bundledFonts

private val FONT_FILE_MIME_TYPES: Array<String> = arrayOf(
    "font/*",
    "application/font-sfnt",
    "application/octet-stream",
    "application/vnd.ms-opentype",
    "application/x-font-opentype",
    "application/x-font-ttf"
)

/** The Font the Appearance controls show as chosen: the system font when the stored one cannot be drawn. */
data class ChosenFont(val fontId: FontId, val isUnavailable: Boolean)

/** Why the last Imported font import failed, or null when it did not. */
enum class FontImportFailure { NOT_A_FONT, TOO_LARGE }

/** The Font choices the Appearance controls show once the Imported fonts load. */
data class FontsUiState(val font: ChosenFont, val decorativeFont: ChosenFont, val importedFonts: List<ImportedFont>)

/** The FontImportFailure for [result], or null when the import succeeded. */
fun FontImportResult.toFailure(): FontImportFailure? = when (this) {
    is FontImportResult.Success -> null
    FontImportResult.NotAFont -> FontImportFailure.NOT_A_FONT
    FontImportResult.TooLarge -> FontImportFailure.TOO_LARGE
}

/** This Font shown as the Appearance controls' chosen Font, or the system font when Rail cannot draw it. */
fun FontId.toChosenFont(importedFonts: List<ImportedFont>): ChosenFont {
    val isUnavailable: Boolean = !canDrawFont(fontId = this, importedFonts = importedFonts)
    return ChosenFont(fontId = if (isUnavailable) FontId.SYSTEM else this, isUnavailable = isUnavailable)
}

/** The Font choices for [fontId] and [decorativeFontId] over [importedFonts]. */
fun createFontsUiState(fontId: FontId, decorativeFontId: FontId?, importedFonts: List<ImportedFont>): FontsUiState = FontsUiState(
    font = fontId.toChosenFont(importedFonts = importedFonts),
    decorativeFont = (decorativeFontId ?: fontId).toChosenFont(importedFonts = importedFonts),
    importedFonts = importedFonts
)

/** Adds the Font, Import font file and, when [onRemoveImportedFont] is given, Imported fonts rows to this LazyColumn. */
internal fun LazyListScope.fontItems(
    fonts: FontsUiState,
    fontImportFailure: FontImportFailure?,
    onFontSelected: (FontId) -> Unit,
    onImportFont: (Uri) -> Unit,
    onRemoveImportedFont: ((ImportedFont) -> Unit)?
) {
    item {
        FontRow(
            title = stringResource(CoreUiR.string.font),
            fontId = fonts.font.fontId,
            isUnavailable = fonts.font.isUnavailable,
            importedFonts = fonts.importedFonts,
            onFontSelected = onFontSelected
        )
    }
    item {
        ImportFontRow(
            failure = fontImportFailure,
            onImportFont = onImportFont
        )
    }
    if (onRemoveImportedFont != null && fonts.importedFonts.isNotEmpty()) {
        item {
            ImportedFontsRow(
                importedFonts = fonts.importedFonts,
                onRemoveFont = onRemoveImportedFont
            )
        }
    }
}

/** The Appearance settings row that picks a Font, with a message when that Font cannot be drawn. */
@Composable
fun FontRow(title: String, fontId: FontId, isUnavailable: Boolean, importedFonts: List<ImportedFont>, onFontSelected: (FontId) -> Unit) {
    val importedFallback: String = stringResource(CoreUiR.string.imported_font)
    val options: List<SingleChoiceOption<FontId>> = fontOptions(importedFonts = importedFonts, importedFallback = importedFallback)
    val selectedFontName: String =
        options.firstOrNull { option -> option.value == fontId }?.label ?: stringResource(CoreUiR.string.system_default)
    Column {
        SingleChoiceSettingsRow(
            title = title,
            value = selectedFontName,
            selected = fontId,
            options = options,
            onSelect = onFontSelected
        )
        if (isUnavailable) {
            SettingsErrorText(text = stringResource(CoreUiR.string.font_unavailable))
        }
    }
}

@Composable
private fun fontOptions(importedFonts: List<ImportedFont>, importedFallback: String): List<SingleChoiceOption<FontId>> = buildList {
    add(SingleChoiceOption(value = FontId.SYSTEM, label = stringResource(CoreUiR.string.system_default)))
    bundledFonts.forEach { font ->
        add(SingleChoiceOption(value = font.fontId, label = stringResource(font.name)))
    }
    importedFonts.forEach { font ->
        add(SingleChoiceOption(value = font.fontId, label = font.label(fallback = importedFallback)))
    }
}

/** The row that imports a .ttf or .otf file, with the message shown when Rail cannot use the picked file. */
@Composable
fun ImportFontRow(failure: FontImportFailure?, onImportFont: (Uri) -> Unit) {
    val launcher: ManagedActivityResultLauncher<Array<String>, Uri?> =
        rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri -> uri?.let(onImportFont) }
    Column {
        SettingsActionRow(
            title = stringResource(CoreUiR.string.import_font_file),
            supportingText = stringResource(CoreUiR.string.import_font_file_summary),
            onClick = { launcher.launch(FONT_FILE_MIME_TYPES) }
        )
        if (failure != null) {
            SettingsErrorText(
                text = stringResource(
                    when (failure) {
                        FontImportFailure.NOT_A_FONT -> CoreUiR.string.import_font_failed
                        FontImportFailure.TOO_LARGE -> CoreUiR.string.import_font_too_large
                    }
                )
            )
        }
    }
}

/** The row that lists the Imported fonts and removes the one the user picks. */
@Composable
fun ImportedFontsRow(importedFonts: List<ImportedFont>, onRemoveFont: (ImportedFont) -> Unit) {
    var showDialog: Boolean by remember { mutableStateOf(false) }
    SettingsActionRow(
        title = stringResource(CoreUiR.string.imported_fonts),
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
    val importedFallback: String = stringResource(CoreUiR.string.imported_font)
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(CoreUiR.string.imported_fonts)) },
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
