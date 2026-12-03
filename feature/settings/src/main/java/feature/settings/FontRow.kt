package feature.settings

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.res.stringResource
import core.data.appearance.FontId
import core.ui.R as CoreUiR
import core.ui.composables.SettingsActionRow
import core.ui.composables.SingleChoiceDialog
import core.ui.composables.SingleChoiceOption
import core.ui.theme.BundledFont
import core.ui.theme.bundledFont
import core.ui.theme.bundledFonts

/** The Appearance settings row that picks the Font Rail draws its text in. */
@Composable
fun FontRow(fontId: FontId, onFontSelected: (FontId) -> Unit) {
    var showDialog: Boolean by remember { mutableStateOf(false) }
    val selectedFont: BundledFont? = bundledFont(fontId)
    SettingsActionRow(
        title = stringResource(R.string.font),
        value = selectedFont?.let { font -> stringResource(font.name) } ?: stringResource(CoreUiR.string.system_default),
        onClick = { showDialog = true }
    )
    if (showDialog) {
        SingleChoiceDialog(
            title = stringResource(R.string.font),
            options = fontOptions(),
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
private fun fontOptions(): List<SingleChoiceOption<FontId>> = buildList {
    add(SingleChoiceOption(value = FontId.SYSTEM, label = stringResource(CoreUiR.string.system_default)))
    bundledFonts.forEach { font ->
        add(SingleChoiceOption(value = font.fontId, label = stringResource(font.name)))
    }
}
