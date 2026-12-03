package feature.settings

import androidx.compose.foundation.layout.Column
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.res.stringResource
import core.data.appearance.FontId
import core.data.fonts.ImportedFont
import core.data.fonts.label
import core.ui.R as CoreUiR
import core.ui.composables.SettingsActionRow
import core.ui.composables.SettingsErrorText
import core.ui.composables.SingleChoiceDialog
import core.ui.composables.SingleChoiceOption
import core.ui.theme.bundledFonts

/** The Appearance settings row that picks the Font Rail draws its text in, with a message when that Font cannot be drawn. */
@Composable
internal fun FontRow(fontId: FontId, isUnavailable: Boolean, importedFonts: List<ImportedFont>, onFontSelected: (FontId) -> Unit) {
    var showDialog: Boolean by remember { mutableStateOf(false) }
    val importedFallback: String = stringResource(R.string.imported_font)
    val options: List<SingleChoiceOption<FontId>> = fontOptions(importedFonts = importedFonts, importedFallback = importedFallback)
    val selectedFontName: String =
        options.firstOrNull { option -> option.value == fontId }?.label ?: stringResource(CoreUiR.string.system_default)
    Column {
        SettingsActionRow(
            title = stringResource(R.string.font),
            value = selectedFontName,
            onClick = { showDialog = true }
        )
        if (isUnavailable) {
            SettingsErrorText(text = stringResource(R.string.font_unavailable))
        }
    }
    if (showDialog) {
        SingleChoiceDialog(
            title = stringResource(R.string.font),
            options = options,
            selected = fontId,
            onSelect = { font ->
                onFontSelected(font)
                showDialog = false
            },
            onDismiss = { showDialog = false }
        )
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
