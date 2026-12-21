package core.ui.settings

import androidx.annotation.StringRes
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import core.data.appearance.AccentColor
import core.data.appearance.AccentColorPalette
import core.data.appearance.formatAccentColorHex
import core.data.appearance.parseAccentColorHex
import core.ui.R as CoreUiR
import core.ui.composables.SettingsActionRow
import core.ui.composables.SingleChoiceRow
import core.ui.composables.settingsContentPadding
import core.ui.layout.minTouchTargetSize

private val accentColorSwatchPadding: Dp = 4.dp
private val accentColorSwatchGap: Dp = 8.dp
private val accentColorSwatchBorderWidth: Dp = 2.dp
private const val ACCENT_COLOR_SWATCHES_PER_ROW: Int = 4

private data class AccentColorSwatch(val color: AccentColor.Custom, @StringRes val label: Int)

private val accentColorSwatches: List<AccentColorSwatch> = listOf(
    AccentColorSwatch(color = AccentColorPalette.red, label = CoreUiR.string.accent_colour_red),
    AccentColorSwatch(color = AccentColorPalette.orange, label = CoreUiR.string.accent_colour_orange),
    AccentColorSwatch(color = AccentColorPalette.yellow, label = CoreUiR.string.accent_colour_yellow),
    AccentColorSwatch(color = AccentColorPalette.green, label = CoreUiR.string.accent_colour_green),
    AccentColorSwatch(color = AccentColorPalette.teal, label = CoreUiR.string.accent_colour_teal),
    AccentColorSwatch(color = AccentColorPalette.blue, label = CoreUiR.string.accent_colour_blue),
    AccentColorSwatch(color = AccentColorPalette.indigo, label = CoreUiR.string.accent_colour_indigo),
    AccentColorSwatch(color = AccentColorPalette.purple, label = CoreUiR.string.accent_colour_purple)
)

@Composable
internal fun AccentColorRow(accentColor: AccentColor, onAccentColorSelected: (AccentColor) -> Unit) {
    var showDialog: Boolean by remember { mutableStateOf(false) }
    val customAccentColor: AccentColor.Custom? = accentColor as? AccentColor.Custom
    val swatch: AccentColorSwatch? = accentColorSwatches.find { candidate -> candidate.color == customAccentColor }
    val value: String = when {
        customAccentColor == null -> stringResource(CoreUiR.string.accent_colour_material_you)
        swatch != null -> stringResource(swatch.label)
        else -> formatAccentColorHex(customAccentColor)
    }
    SettingsActionRow(
        title = stringResource(CoreUiR.string.accent_colour),
        value = value,
        onClick = { showDialog = true }
    )
    if (showDialog) {
        AccentColorDialog(
            accentColor = accentColor,
            onAccentColorSelected = onAccentColorSelected,
            onDismiss = { showDialog = false }
        )
    }
}

@Composable
private fun AccentColorDialog(accentColor: AccentColor, onAccentColorSelected: (AccentColor) -> Unit, onDismiss: () -> Unit) {
    var hexText: String by remember(accentColor) {
        mutableStateOf((accentColor as? AccentColor.Custom)?.let(::formatAccentColorHex).orEmpty())
    }
    var isHexInvalid: Boolean by remember { mutableStateOf(false) }
    val selectAccentColor: (AccentColor) -> Unit = { selectedAccentColor ->
        isHexInvalid = false
        onAccentColorSelected(selectedAccentColor)
    }
    val applyHexAndDismiss: () -> Unit = {
        val parsedAccentColor: AccentColor.Custom? = parseAccentColorHex(hexText)
        when {
            hexText.isBlank() -> onDismiss()

            parsedAccentColor == null -> isHexInvalid = true

            else -> {
                selectAccentColor(parsedAccentColor)
                onDismiss()
            }
        }
    }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(CoreUiR.string.accent_colour)) },
        text = {
            Column(modifier = Modifier.verticalScroll(rememberScrollState())) {
                MaterialYouAccentColorRow(
                    isSelected = accentColor == AccentColor.MaterialYou,
                    onClick = { selectAccentColor(AccentColor.MaterialYou) }
                )
                Text(
                    text = stringResource(CoreUiR.string.accent_colour_palette),
                    modifier = Modifier.padding(top = settingsContentPadding, bottom = accentColorSwatchGap),
                    style = MaterialTheme.typography.titleSmall
                )
                Column(verticalArrangement = Arrangement.spacedBy(accentColorSwatchGap)) {
                    accentColorSwatches.chunked(ACCENT_COLOR_SWATCHES_PER_ROW).forEach { rowSwatches ->
                        Row(horizontalArrangement = Arrangement.spacedBy(accentColorSwatchGap)) {
                            rowSwatches.forEach { swatch ->
                                AccentColorSwatchBox(
                                    swatch = swatch,
                                    isSelected = swatch.color == accentColor,
                                    onClick = { selectAccentColor(swatch.color) }
                                )
                            }
                        }
                    }
                }
                OutlinedTextField(
                    value = hexText,
                    onValueChange = { text ->
                        hexText = text
                        isHexInvalid = false
                    },
                    modifier = Modifier.fillMaxWidth().padding(top = settingsContentPadding),
                    label = { Text(stringResource(CoreUiR.string.accent_colour_hex)) },
                    isError = isHexInvalid,
                    supportingText = if (isHexInvalid) {
                        {
                            Text(
                                text = stringResource(CoreUiR.string.accent_colour_hex_invalid),
                                color = MaterialTheme.colorScheme.error
                            )
                        }
                    } else {
                        null
                    },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Ascii, imeAction = ImeAction.Done),
                    keyboardActions = KeyboardActions(onDone = { applyHexAndDismiss() })
                )
            }
        },
        confirmButton = {
            TextButton(onClick = applyHexAndDismiss) {
                Text(stringResource(CoreUiR.string.done))
            }
        }
    )
}

@Composable
private fun MaterialYouAccentColorRow(isSelected: Boolean, onClick: () -> Unit) {
    SingleChoiceRow(isSelected = isSelected, onClick = onClick) {
        Text(stringResource(CoreUiR.string.accent_colour_material_you))
        Text(
            text = stringResource(CoreUiR.string.accent_colour_material_you_summary),
            style = MaterialTheme.typography.bodySmall
        )
    }
}

@Composable
private fun AccentColorSwatchBox(swatch: AccentColorSwatch, isSelected: Boolean, onClick: () -> Unit) {
    val label: String = stringResource(swatch.label)
    val selectionModifier: Modifier = if (isSelected) {
        Modifier.border(width = accentColorSwatchBorderWidth, color = MaterialTheme.colorScheme.onSurface, shape = CircleShape)
    } else {
        Modifier
    }
    Box(
        modifier = Modifier
            .size(minTouchTargetSize)
            .selectable(selected = isSelected, role = Role.RadioButton, onClick = onClick)
            .semantics { contentDescription = label }
            .padding(accentColorSwatchPadding)
            .clip(CircleShape)
            .background(color = Color(swatch.color.argb))
            .then(selectionModifier)
    )
}
