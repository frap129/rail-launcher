package core.data.time

import android.content.Context
import android.text.format.DateFormat

/** Whether the device's System time format is 24-hour. */
fun isSystem24Hour(context: Context): Boolean = DateFormat.is24HourFormat(context)
