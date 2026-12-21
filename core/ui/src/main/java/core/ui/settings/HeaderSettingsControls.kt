package core.ui.settings

import androidx.annotation.StringRes
import androidx.compose.foundation.layout.Column
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.res.stringResource
import core.data.prefs.BatteryVisibility
import core.data.prefs.ClockStyle
import core.data.prefs.DateFormatPreset
import core.data.prefs.HeaderAlignment
import core.data.prefs.HeaderSize
import core.data.prefs.TimeFormat
import core.data.prefs.canSetBatteryVisibility
import core.data.time.ClockReading
import core.ui.R as CoreUiR
import core.ui.composables.SettingsActionRow
import core.ui.composables.SettingsChoiceRow
import core.ui.composables.SettingsSegmentedRow
import core.ui.composables.SettingsSwitchDependency
import core.ui.composables.SettingsSwitchRow
import core.ui.composables.SingleChoiceOption
import core.ui.composables.SingleChoiceSettingsRow
import core.ui.widgets.HeaderClockStyleChooser
import core.ui.widgets.HeaderFormatter
import core.ui.widgets.HeaderModel
import core.ui.widgets.labelResource

/** A Date format choice with the label the live clock reading formats it as. */
data class DateFormatOption(val preset: DateFormatPreset, val label: String)

/** The Date format choices [reading] formats each DateFormatPreset as. */
fun HeaderFormatter.dateFormatOptions(reading: ClockReading): List<DateFormatOption> = DateFormatPreset.entries.map { preset ->
    DateFormatOption(preset = preset, label = formatDate(preset = preset, reading = reading))
}

/** The Header settings a host changes. */
interface IHeaderActions {
    fun setClockVisible(visible: Boolean)
    fun setDateVisible(visible: Boolean)
    fun setClockStyle(clockStyle: ClockStyle)
    fun setTimeFormat(timeFormat: TimeFormat)
    fun setShowAmPm(showAmPm: Boolean)
    fun setDateFormat(dateFormat: DateFormatPreset)
    fun setAlignment(alignment: HeaderAlignment)
    fun setHeaderSize(headerSize: HeaderSize)
    fun setBatteryVisibility(visibility: BatteryVisibility)
}

@StringRes
fun TimeFormat.labelResource(): Int = when (this) {
    TimeFormat.SYSTEM -> CoreUiR.string.time_format_system
    TimeFormat.H12 -> CoreUiR.string.time_format_12_hour
    TimeFormat.H24 -> CoreUiR.string.time_format_24_hour
}

@StringRes
fun HeaderAlignment.labelResource(): Int = when (this) {
    HeaderAlignment.START -> CoreUiR.string.align_start
    HeaderAlignment.CENTER -> CoreUiR.string.align_center
    HeaderAlignment.END -> CoreUiR.string.align_end
}

@StringRes
fun HeaderSize.labelResource(): Int = when (this) {
    HeaderSize.SMALL -> CoreUiR.string.size_small
    HeaderSize.DEFAULT -> CoreUiR.string.size_default
    HeaderSize.LARGE -> CoreUiR.string.size_large
    HeaderSize.EXTRA_LARGE -> CoreUiR.string.size_extra_large
}

/** The Clock and Date visibility switches, refusing to hide the last visible Header part. */
@Composable
fun HeaderPartVisibilityRows(
    clockVisible: Boolean,
    dateVisible: Boolean,
    canHideClock: Boolean,
    canHideDate: Boolean,
    enabled: Boolean,
    actions: IHeaderActions,
    lastPartSupportingText: String = stringResource(CoreUiR.string.header_last_part_supporting_text)
) {
    Column {
        SettingsSwitchRow(
            title = stringResource(CoreUiR.string.widget_clock),
            checked = clockVisible,
            enabled = enabled,
            dependency = SettingsSwitchDependency(
                isMet = canHideClock,
                supportingText = lastPartSupportingText
            ),
            onCheckedChange = actions::setClockVisible
        )
        SettingsSwitchRow(
            title = stringResource(CoreUiR.string.widget_date),
            checked = dateVisible,
            enabled = enabled,
            dependency = SettingsSwitchDependency(
                isMet = canHideDate,
                supportingText = lastPartSupportingText
            ),
            onCheckedChange = actions::setDateVisible
        )
    }
}

/** The Clock Style, Time format, Show AM/PM and Battery rows. */
@Composable
fun HeaderFormatRows(
    clockStyle: ClockStyle,
    clockStylePreviews: List<HeaderModel>,
    timeFormat: TimeFormat,
    showAmPm: Boolean,
    canShowAmPm: Boolean,
    batteryVisibility: BatteryVisibility,
    clockVisible: Boolean,
    dateVisible: Boolean,
    enabled: Boolean,
    actions: IHeaderActions
) {
    Column {
        ClockStyleRow(
            clockStyle = clockStyle,
            clockStylePreviews = clockStylePreviews,
            enabled = enabled,
            onClockStyleSelected = actions::setClockStyle
        )
        SettingsChoiceRow(
            title = stringResource(CoreUiR.string.time_format),
            selected = timeFormat,
            options = TimeFormat.entries,
            label = { format -> stringResource(format.labelResource()) },
            onSelect = actions::setTimeFormat,
            enabled = enabled
        )
        SettingsSwitchRow(
            title = stringResource(CoreUiR.string.show_am_pm),
            checked = showAmPm,
            enabled = enabled,
            dependency = SettingsSwitchDependency(
                isMet = canShowAmPm,
                supportingText = stringResource(CoreUiR.string.only_in_12_hour)
            ),
            onCheckedChange = actions::setShowAmPm
        )
        SingleChoiceSettingsRow(
            title = stringResource(CoreUiR.string.battery),
            value = stringResource(batteryVisibility.labelResource()),
            selected = batteryVisibility,
            options = BatteryVisibility.entries.map { visibility ->
                SingleChoiceOption(
                    value = visibility,
                    label = stringResource(visibility.labelResource()),
                    enabled = canSetBatteryVisibility(
                        visibility = visibility,
                        clockVisible = clockVisible,
                        dateVisible = dateVisible,
                        clockStyle = clockStyle
                    )
                )
            },
            onSelect = actions::setBatteryVisibility,
            enabled = enabled
        )
    }
}

/** The Date format, Alignment and Size rows. */
@Composable
fun HeaderLayoutRows(
    dateFormatOptions: List<DateFormatOption>,
    dateFormat: DateFormatPreset,
    alignment: HeaderAlignment,
    headerSize: HeaderSize,
    enabled: Boolean,
    actions: IHeaderActions
) {
    val dateFormatLabel: String = dateFormatOptions
        .firstOrNull { option -> option.preset == dateFormat }
        ?.label
        .orEmpty()
    Column {
        SingleChoiceSettingsRow(
            title = stringResource(CoreUiR.string.date_format),
            value = dateFormatLabel,
            selected = dateFormat,
            options = dateFormatOptions.map { option ->
                SingleChoiceOption(value = option.preset, label = option.label)
            },
            onSelect = actions::setDateFormat,
            enabled = enabled
        )
        SettingsSegmentedRow(
            title = stringResource(CoreUiR.string.alignment),
            options = HeaderAlignment.entries,
            selected = alignment,
            onSelect = actions::setAlignment,
            label = { option -> stringResource(option.labelResource()) },
            enabled = enabled
        )
        SettingsChoiceRow(
            title = stringResource(CoreUiR.string.size),
            selected = headerSize,
            options = HeaderSize.entries,
            label = { size -> stringResource(size.labelResource()) },
            onSelect = actions::setHeaderSize,
            enabled = enabled
        )
    }
}

@Composable
private fun ClockStyleRow(
    clockStyle: ClockStyle,
    clockStylePreviews: List<HeaderModel>,
    enabled: Boolean,
    onClockStyleSelected: (ClockStyle) -> Unit
) {
    var showChooser: Boolean by remember { mutableStateOf(false) }
    SettingsActionRow(
        title = stringResource(CoreUiR.string.clock_style_title),
        value = stringResource(clockStyle.labelResource()),
        enabled = enabled,
        onClick = { showChooser = true }
    )
    if (showChooser) {
        ClockStyleChooserSheet(
            selected = clockStyle,
            previews = clockStylePreviews,
            onSelect = { style ->
                onClockStyleSelected(style)
                showChooser = false
            },
            onDismiss = { showChooser = false }
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun ClockStyleChooserSheet(
    selected: ClockStyle,
    previews: List<HeaderModel>,
    onSelect: (ClockStyle) -> Unit,
    onDismiss: () -> Unit
) {
    ModalBottomSheet(onDismissRequest = onDismiss) {
        HeaderClockStyleChooser(
            selected = selected,
            previews = previews,
            onSelect = onSelect
        )
    }
}
