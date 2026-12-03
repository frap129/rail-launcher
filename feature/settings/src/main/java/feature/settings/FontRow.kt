package feature.settings

import androidx.compose.foundation.layout.Column
import androidx.compose.runtime.Composable
import androidx.compose.ui.res.stringResource
import core.data.appearance.FontId
import core.data.fonts.ImportedFont
import core.data.fonts.label
import core.ui.R as CoreUiR
import core.ui.composables.SettingsErrorText
import core.ui.composables.SingleChoiceOption
import core.ui.composables.SingleChoiceSettingsRow
import core.ui.theme.bundledFonts

/** The Appearance settings row that picks a Font, with a message when that Font cannot be drawn. */
@Composable
internal fun FontRow(
    title: String,
    fontId: FontId,
    isUnavailable: Boolean,
    importedFonts: List<ImportedFont>,
    onFontSelected: (FontId) -> Unit
) {
    val importedFallback: String = stringResource(R.string.imported_font)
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
            SettingsErrorText(text = stringResource(R.string.font_unavailable))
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
