package core.data.prefs

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.PrimaryKey
import core.data.folders.Folder
import core.data.launchables.LaunchableState

@Entity(tableName = HeaderSettings.TABLE_NAME)
data class HeaderSettings(
    @PrimaryKey val id: Int = 0,
    @ColumnInfo(name = "clock_visible") val clockVisible: Boolean = true,
    @ColumnInfo(name = "date_visible") val dateVisible: Boolean = true,
    @ColumnInfo(name = "clock_style") val clockStyle: ClockStyle = ClockStyle.CLASSIC,
    @ColumnInfo(name = "time_format") val timeFormat: TimeFormat = TimeFormat.SYSTEM,
    @ColumnInfo(name = "show_am_pm") val showAmPm: Boolean = false,
    @ColumnInfo(name = "date_format") val dateFormat: DateFormatPreset = DateFormatPreset.FULL,
    val alignment: HeaderAlignment = HeaderAlignment.START,
    val size: HeaderSize = HeaderSize.DEFAULT,
    @ColumnInfo(name = "time_tap_target") val timeTapTarget: HeaderTapSetting? = null,
    @ColumnInfo(name = "date_tap_target") val dateTapTarget: HeaderTapSetting? = null,
    @ColumnInfo(name = "battery_visibility") val batteryVisibility: BatteryVisibility = BatteryVisibility.NEVER
) {
    val canHideClock: Boolean
        get() = !clockVisible || clockStyle.isWeekday || dateVisible || batteryVisibility == BatteryVisibility.ALWAYS

    val canHideDate: Boolean
        get() = !dateVisible || clockStyle.isWeekday || clockVisible || batteryVisibility == BatteryVisibility.ALWAYS

    val resolvedTimeTapTarget: HeaderTapSetting get() = timeTapTarget ?: HeaderTapSetting.SystemDefault

    val resolvedDateTapTarget: HeaderTapSetting get() = dateTapTarget ?: HeaderTapSetting.SystemDefault

    companion object {
        const val TABLE_NAME: String = "header_settings"
    }
}

/** What a Header line opens when tapped. A null database value stands for [SystemDefault]. */
sealed interface HeaderTapSetting {
    data object SystemDefault : HeaderTapSetting

    data object Nothing : HeaderTapSetting

    data object OpenAgenda : HeaderTapSetting

    data class Launchable(val key: String) : HeaderTapSetting
}

enum class ClockStyle {
    CLASSIC,
    BOLD,
    STACKED,
    COMPACT,
    WEEKDAY
}

/** Reports whether this style keeps the weekday visible whatever the Clock and Date switches say. */
val ClockStyle.isWeekday: Boolean get() = this == ClockStyle.WEEKDAY

enum class TimeFormat {
    SYSTEM,
    H12,
    H24
}

enum class BatteryVisibility {
    NEVER,
    ALWAYS,
    CHARGING_OR_LOW
}

fun HeaderSettings.withClockVisible(visible: Boolean): HeaderSettings =
    if (!visible && !canHideClock) this else copy(clockVisible = visible)

fun HeaderSettings.withDateVisible(visible: Boolean): HeaderSettings = if (!visible && !canHideDate) this else copy(dateVisible = visible)

/** Sets the clock style, showing the Date when the new style would hide every Header part. */
fun HeaderSettings.withClockStyle(style: ClockStyle): HeaderSettings = copy(clockStyle = style).withVisiblePart()

/** These settings with the Date shown when they hide every Header part, and unchanged otherwise. */
internal fun HeaderSettings.withVisiblePart(): HeaderSettings = copy(dateVisible = true).withDateVisible(visible = dateVisible)

/** Reports whether this Tap action points at a Launchable the Header can open now. */
fun HeaderTapSetting?.isDisplayable(state: LaunchableState): Boolean = when {
    this !is HeaderTapSetting.Launchable -> true
    !state.isAppListReady -> true
    else -> state.launchableFor(key)?.let { launchable -> launchable !is Folder } == true
}

/** Returns a copy with every Launchable Tap action whose key is in [keys] cleared. */
fun HeaderSettings.withoutTapTargets(keys: Set<String>): HeaderSettings = copy(
    timeTapTarget = timeTapTarget.withoutTapTargets(keys = keys),
    dateTapTarget = dateTapTarget.withoutTapTargets(keys = keys)
)

private fun HeaderTapSetting?.withoutTapTargets(keys: Set<String>): HeaderTapSetting? =
    takeUnless { setting -> setting is HeaderTapSetting.Launchable && setting.key in keys }

/**
 * Reports whether [visibility] can be selected without hiding the Header's last standing part.
 * A conditional battery only stands in when the Clock, Date or Weekday is visible.
 */
fun canSetBatteryVisibility(visibility: BatteryVisibility, clockVisible: Boolean, dateVisible: Boolean, clockStyle: ClockStyle): Boolean =
    visibility == BatteryVisibility.ALWAYS || clockStyle.isWeekday || clockVisible || dateVisible

/**
 * Sets the battery visibility, refusing a non-[BatteryVisibility.ALWAYS] value while the Clock, Date and Weekday are hidden.
 * Never re-enables a hidden clock.
 */
fun HeaderSettings.withBatteryVisibility(visibility: BatteryVisibility): HeaderSettings =
    if (canSetBatteryVisibility(visibility = visibility, clockVisible = clockVisible, dateVisible = dateVisible, clockStyle = clockStyle)) {
        copy(batteryVisibility = visibility)
    } else {
        this
    }

/** Reports whether [visibility] can be selected without hiding this Header's last standing part. */
fun HeaderSettings.canSetBatteryVisibility(visibility: BatteryVisibility): Boolean = canSetBatteryVisibility(
    visibility = visibility,
    clockVisible = clockVisible,
    dateVisible = dateVisible,
    clockStyle = clockStyle
)

fun TimeFormat.is24Hour(isSystem24Hour: Boolean): Boolean = when (this) {
    TimeFormat.SYSTEM -> isSystem24Hour
    TimeFormat.H12 -> false
    TimeFormat.H24 -> true
}

/** Whether Show AM/PM can apply: false in effective 24-hour time. */
fun TimeFormat.canShowAmPm(isSystem24Hour: Boolean): Boolean = !is24Hour(isSystem24Hour = isSystem24Hour)

enum class DateFormatPreset(val skeleton: String) {
    FULL("EEEEMMMMd"),
    SHORT("EEEMMMd"),
    DAY_AND_MONTH("MMMMd"),
    WEEKDAY_AND_DAY("EEEEd"),
    WEEKDAY("EEEE"),
    NUMERIC("yMd")
}

enum class HeaderAlignment {
    START,
    CENTER,
    END
}

enum class HeaderSize(val timeMultiplier: Float, val secondaryMultiplier: Float) {
    SMALL(0.75f, 0.875f),
    DEFAULT(1f, 1f),
    LARGE(1.25f, 1.125f),
    EXTRA_LARGE(1.5f, 1.25f)
}
