package core.ui.composables

import androidx.annotation.StringRes
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.selection.selectable
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.RadioButton
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import compose.icons.FontAwesomeIcons
import compose.icons.fontawesomeicons.Solid
import compose.icons.fontawesomeicons.solid.TrashAlt
import core.data.appearance.BoundedPercent
import core.ui.R as CoreUiR
import kotlin.math.roundToInt

private val navigationIconSize: Dp = 64.dp
private val settingsSectionTitleBottomPadding: Dp = 8.dp
private val settingsErrorVerticalPadding: Dp = 4.dp
private val singleChoiceRowVerticalPadding: Dp = 12.dp

/** The vertical padding around a Settings row that holds a control under its title, such as a slider or segmented buttons. */
private val controlRowVerticalPadding: Dp = 8.dp
private val controlRowTitleSpacing: Dp = 8.dp

/** The padding around Settings content that is not a row, such as an empty state or a search field. */
val settingsContentPadding: Dp = 16.dp

/** The text a Settings list shows when it has no rows. */
@Composable
fun SettingsEmptyState(@StringRes text: Int, modifier: Modifier = Modifier, style: TextStyle = MaterialTheme.typography.bodyLarge) {
    Text(
        text = stringResource(text),
        modifier = modifier.padding(settingsContentPadding),
        style = style
    )
}

/** The section title above a group of settings rows. */
@Composable
fun SettingsSectionTitle(@StringRes title: Int) {
    Text(
        text = stringResource(title),
        modifier = Modifier.padding(
            start = settingsContentPadding,
            top = settingsContentPadding,
            end = settingsContentPadding,
            bottom = settingsSectionTitleBottomPadding
        ),
        color = MaterialTheme.colorScheme.primary,
        style = MaterialTheme.typography.titleSmall
    )
}

/** A Main-screen row that opens another Settings screen. */
@Composable
fun SettingsNavigationRow(@StringRes title: Int, @StringRes summary: Int, icon: ImageVector, onClick: () -> Unit) {
    ListItem(
        modifier = Modifier.clickable(onClick = onClick),
        headlineContent = { Text(stringResource(title)) },
        supportingContent = { Text(stringResource(summary)) },
        leadingContent = {
            Icon(
                modifier = Modifier.size(navigationIconSize).padding(settingsContentPadding),
                imageVector = icon,
                contentDescription = stringResource(title)
            )
        }
    )
}

@Composable
fun SettingsActionRow(
    title: String,
    value: String = "",
    onClick: () -> Unit,
    enabled: Boolean = true,
    supportingText: String? = null,
    containerColor: Color = settingsRowContainerColor
) {
    SheetRow(
        modifier = Modifier.clickable(enabled = enabled, onClick = onClick),
        headlineContent = { Text(title) },
        supportingContent = if (value.isNotEmpty() || supportingText != null) {
            { Text(value.ifEmpty { supportingText.orEmpty() }) }
        } else {
            null
        },
        containerColor = containerColor
    )
}

@Composable
fun SettingsDestructiveRow(title: String, onClick: () -> Unit, containerColor: Color = settingsRowContainerColor) {
    SheetRow(
        modifier = Modifier.clickable(onClick = onClick),
        headlineContent = { Text(text = title, color = MaterialTheme.colorScheme.error) },
        containerColor = containerColor
    )
}

/**
 * A Settings slider row showing [title] and [valueLabel] above a [LabelledSlider]. Both labels
 * are announced to accessibility services.
 */
@Composable
fun SettingsSliderRow(
    title: String,
    valueLabel: String,
    value: Float,
    onValueChange: (Float) -> Unit,
    valueRange: ClosedFloatingPointRange<Float>,
    steps: Int,
    enabled: Boolean
) {
    Column(modifier = Modifier.padding(horizontal = settingsContentPadding, vertical = controlRowVerticalPadding)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(text = title, style = MaterialTheme.typography.bodyLarge)
            Spacer(modifier = Modifier.weight(1f))
            Text(text = valueLabel, style = MaterialTheme.typography.bodyLarge)
        }
        LabelledSlider(
            value = value,
            onValueChange = onValueChange,
            modifier = Modifier.fillMaxWidth(),
            valueRange = valueRange,
            steps = steps,
            enabled = enabled,
            valueLabel = valueLabel,
            label = title
        )
    }
}

/** A Settings slider row for a bounded percentage [setting]. */
@Composable
fun <T : BoundedPercent> PercentSettingsRow(
    title: String,
    valueLabel: String,
    setting: T,
    onSettingChange: (T) -> Unit,
    settingFromPercent: (Int) -> T
) {
    SettingsSliderRow(
        title = title,
        valueLabel = valueLabel,
        value = setting.percent.toFloat(),
        onValueChange = { percent -> onSettingChange(settingFromPercent(percent.roundToInt())) },
        valueRange = setting.minPercent.toFloat()..setting.maxPercent.toFloat(),
        steps = (setting.maxPercent - setting.minPercent) / BoundedPercent.STEP_PERCENT - 1,
        enabled = true
    )
}

/** A Settings segmented row showing [title], an optional [supportingText] and one segment per option. */
@Composable
fun <T> SettingsSegmentedRow(
    title: String,
    options: List<T>,
    selected: T,
    onSelect: (T) -> Unit,
    label: @Composable (T) -> String,
    supportingText: String? = null,
    enabled: Boolean = true
) {
    Column(modifier = Modifier.padding(horizontal = settingsContentPadding, vertical = controlRowVerticalPadding)) {
        Text(text = title, style = MaterialTheme.typography.bodyLarge)
        if (supportingText != null) {
            Text(
                text = supportingText,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                style = MaterialTheme.typography.bodyMedium
            )
        }
        Spacer(modifier = Modifier.height(controlRowTitleSpacing))
        SingleChoiceSegmentedButtonRow(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = ButtonDefaults.MinHeight)
                .height(IntrinsicSize.Min)
        ) {
            options.forEachIndexed { index, option ->
                SegmentedButton(
                    selected = selected == option,
                    onClick = { onSelect(option) },
                    shape = SegmentedButtonDefaults.itemShape(index = index, count = options.size),
                    modifier = Modifier.fillMaxHeight(),
                    enabled = enabled
                ) {
                    Text(text = label(option), textAlign = TextAlign.Center)
                }
            }
        }
    }
}

/** A [SettingsDestructiveRow] that runs [onConfirm] only after the user confirms the [DestructiveConfirmationDialog]. */
@Composable
fun SettingsConfirmedDestructiveRow(title: String, dialogTitle: String, dialogBody: String, onConfirm: () -> Unit) {
    var showConfirmation: Boolean by remember { mutableStateOf(false) }
    SettingsDestructiveRow(title = title, onClick = { showConfirmation = true })
    if (showConfirmation) {
        DestructiveConfirmationDialog(
            title = dialogTitle,
            body = dialogBody,
            confirmLabel = title,
            onConfirm = {
                onConfirm()
                showConfirmation = false
            },
            onDismiss = { showConfirmation = false }
        )
    }
}

/** The bottom-centred Snackbar host every Settings screen shows in its content Box. */
@Composable
fun BoxScope.SettingsSnackbarHost(hostState: SnackbarHostState) {
    SnackbarHost(
        hostState = hostState,
        modifier = Modifier.align(Alignment.BottomCenter).padding(settingsContentPadding)
    )
}

data class SingleChoiceOption<T>(val value: T, val label: String, val enabled: Boolean = true)

/** A Settings single-choice row: [title] with the chosen option and every option in a dialog. */
@Composable
internal fun <T> SettingsChoiceRow(
    title: String,
    selected: T,
    options: List<T>,
    label: @Composable (T) -> String,
    onSelect: (T) -> Unit,
    enabled: Boolean = true
) {
    SingleChoiceSettingsRow(
        title = title,
        value = label(selected),
        selected = selected,
        options = options.map { option -> SingleChoiceOption(value = option, label = label(option)) },
        onSelect = onSelect,
        enabled = enabled
    )
}

/** A Settings action row that shows [value] and opens a single-choice dialog of [options]. */
@Composable
fun <T> SingleChoiceSettingsRow(
    title: String,
    value: String,
    selected: T,
    options: List<SingleChoiceOption<T>>,
    onSelect: (T) -> Unit,
    enabled: Boolean = true
) {
    var showDialog: Boolean by remember { mutableStateOf(false) }
    SettingsActionRow(
        title = title,
        value = value,
        enabled = enabled,
        onClick = { showDialog = true }
    )
    if (showDialog) {
        SingleChoiceDialog(
            title = title,
            options = options,
            selected = selected,
            onSelect = { option ->
                onSelect(option)
                showDialog = false
            },
            onDismiss = { showDialog = false }
        )
    }
}

/** One selectable row in a single-choice dialog, with a RadioButton before [content]. */
@Composable
fun SingleChoiceRow(
    isSelected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    content: @Composable ColumnScope.() -> Unit
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .selectable(selected = isSelected, enabled = enabled, role = Role.RadioButton, onClick = onClick)
            .padding(vertical = singleChoiceRowVerticalPadding),
        verticalAlignment = Alignment.CenterVertically
    ) {
        RadioButton(selected = isSelected, onClick = null, enabled = enabled)
        Column(modifier = Modifier.padding(start = settingsContentPadding), content = content)
    }
}

@Composable
fun <T> SingleChoiceDialog(title: String, options: List<SingleChoiceOption<T>>, selected: T, onSelect: (T) -> Unit, onDismiss: () -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = {
            Column {
                options.forEach { option ->
                    SingleChoiceRow(
                        isSelected = option.value == selected,
                        enabled = option.enabled,
                        onClick = { onSelect(option.value) }
                    ) {
                        Text(text = option.label)
                    }
                }
            }
        },
        confirmButton = {},
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(stringResource(CoreUiR.string.cancel))
            }
        }
    )
}

/** The error line under a Settings row, such as an import failure or a value Rail cannot use. */
@Composable
fun SettingsErrorText(text: String) {
    Text(
        text = text,
        modifier = Modifier.padding(horizontal = settingsContentPadding, vertical = settingsErrorVerticalPadding),
        color = MaterialTheme.colorScheme.error,
        style = MaterialTheme.typography.bodySmall
    )
}

/** The trailing remove button shared by Settings rows that delete a stored thing. */
@Composable
fun RowRemoveButton(contentDescription: String, onClick: () -> Unit) {
    IconButton(onClick = onClick) {
        Icon(
            imageVector = FontAwesomeIcons.Solid.TrashAlt,
            contentDescription = contentDescription
        )
    }
}
