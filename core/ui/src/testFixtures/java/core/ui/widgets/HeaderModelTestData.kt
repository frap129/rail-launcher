package core.ui.widgets

import core.data.prefs.ClockStyle
import core.data.prefs.HeaderAlignment
import core.data.prefs.HeaderSize

/** The Header time text shared by Header tests. */
const val HEADER_TIME_TEXT: String = "12:34"

fun createHeaderModel(
    id: Long,
    timeText: String,
    spokenText: String = timeText,
    tapTarget: HeaderTapTarget = HeaderTapTarget.None,
    clickLabel: Int? = null,
    date: HeaderLineModel? = null,
    battery: BatteryModel? = null,
    style: ClockStyle = ClockStyle.CLASSIC,
    alignment: HeaderAlignment = HeaderAlignment.START,
    size: HeaderSize = HeaderSize.DEFAULT
): HeaderModel = HeaderModel(
    id = id,
    time = HeaderTimeModel(
        text = timeText,
        weekdayText = null,
        hourText = null,
        minuteText = null,
        amPmText = null,
        spokenText = spokenText,
        tapTarget = tapTarget,
        clickLabel = clickLabel
    ),
    date = date,
    battery = battery,
    events = emptyList(),
    style = style,
    alignment = alignment,
    size = size
)
