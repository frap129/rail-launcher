package core.data.testing

import java.util.TimeZone

/** Runs [block] with the phone's time zone set to [zoneId]. */
inline fun <T> withDefaultTimeZone(zoneId: String, block: () -> T): T {
    val originalTimeZone: TimeZone = TimeZone.getDefault()
    TimeZone.setDefault(TimeZone.getTimeZone(zoneId))
    return try {
        block()
    } finally {
        TimeZone.setDefault(originalTimeZone)
    }
}
