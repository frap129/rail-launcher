package core.data.themes

import core.data.prefs.BatteryVisibility
import core.data.prefs.ClockStyle
import core.data.prefs.HeaderSettings
import core.data.prefs.withClockStyle
import org.junit.Assert.assertEquals
import org.junit.Test

class ThemeSnapshotHeaderTest {
    @Test
    fun `withClockVisible refuses hiding the last visible Header part`() {
        val inputSnapshot: ThemeSnapshot = ThemeSnapshot(
            clockVisible = true,
            dateVisible = false,
            batteryVisibility = BatteryVisibility.CHARGING_OR_LOW
        )

        val actualSnapshot: ThemeSnapshot = inputSnapshot.withClockVisible(visible = false)

        assertEquals(
            ThemeSnapshot(
                clockVisible = true,
                dateVisible = false,
                batteryVisibility = BatteryVisibility.CHARGING_OR_LOW
            ),
            actualSnapshot
        )
    }

    @Test
    fun `withClockVisible hides the clock while the battery is always visible`() {
        val inputSnapshot: ThemeSnapshot = ThemeSnapshot(
            clockVisible = true,
            dateVisible = true,
            batteryVisibility = BatteryVisibility.ALWAYS
        )

        val actualSnapshot: ThemeSnapshot = inputSnapshot.withClockVisible(visible = false)

        assertEquals(
            ThemeSnapshot(
                clockVisible = false,
                dateVisible = true,
                batteryVisibility = BatteryVisibility.ALWAYS
            ),
            actualSnapshot
        )
    }

    @Test
    fun `withDateVisible refuses hiding the last visible Header part`() {
        val inputSnapshot: ThemeSnapshot = ThemeSnapshot(
            clockVisible = false,
            dateVisible = true,
            batteryVisibility = BatteryVisibility.CHARGING_OR_LOW
        )

        val actualSnapshot: ThemeSnapshot = inputSnapshot.withDateVisible(visible = false)

        assertEquals(
            ThemeSnapshot(
                clockVisible = false,
                dateVisible = true,
                batteryVisibility = BatteryVisibility.CHARGING_OR_LOW
            ),
            actualSnapshot
        )
    }

    @Test
    fun `withDateVisible hides the date under the Weekday style`() {
        val inputSnapshot: ThemeSnapshot = ThemeSnapshot(
            clockVisible = false,
            dateVisible = true,
            clockStyle = ClockStyle.WEEKDAY
        )

        val actualSnapshot: ThemeSnapshot = inputSnapshot.withDateVisible(visible = false)

        assertEquals(
            ThemeSnapshot(
                clockVisible = false,
                dateVisible = false,
                clockStyle = ClockStyle.WEEKDAY
            ),
            actualSnapshot
        )
    }

    @Test
    fun `withClockStyle keeps the date visible when leaving the Weekday style hides every other part`() {
        val inputSnapshot: ThemeSnapshot = ThemeSnapshot(
            clockVisible = false,
            dateVisible = false,
            clockStyle = ClockStyle.WEEKDAY
        )

        val actualSnapshot: ThemeSnapshot = inputSnapshot.withClockStyle(style = ClockStyle.STACKED)

        assertEquals(
            ThemeSnapshot(
                clockVisible = false,
                dateVisible = true,
                clockStyle = ClockStyle.STACKED
            ),
            actualSnapshot
        )
    }

    @Test
    fun `withClockStyle agrees with how an all-hidden snapshot's Header draws`() {
        ClockStyle.entries.forEach { inputStyle: ClockStyle ->
            BatteryVisibility.entries.forEach { inputVisibility: BatteryVisibility ->
                val inputHeader: HeaderSettings = HeaderSettings(
                    clockVisible = false,
                    dateVisible = false,
                    clockStyle = ClockStyle.WEEKDAY,
                    batteryVisibility = inputVisibility
                )
                val inputSnapshot: ThemeSnapshot = ThemeSnapshot(
                    clockVisible = false,
                    dateVisible = false,
                    clockStyle = inputStyle,
                    batteryVisibility = inputVisibility
                )

                assertEquals(inputSnapshot.toHeaderSettings(), inputHeader.withClockStyle(style = inputStyle))
            }
        }
    }

    @Test
    fun `withBatteryVisibility refuses hiding the last visible Header part`() {
        val inputSnapshot: ThemeSnapshot = ThemeSnapshot(
            clockVisible = false,
            dateVisible = false,
            batteryVisibility = BatteryVisibility.ALWAYS
        )

        val actualSnapshot: ThemeSnapshot = inputSnapshot.withBatteryVisibility(visibility = BatteryVisibility.NEVER)

        assertEquals(
            ThemeSnapshot(
                clockVisible = false,
                dateVisible = false,
                batteryVisibility = BatteryVisibility.ALWAYS
            ),
            actualSnapshot
        )
    }

    @Test
    fun `withBatteryVisibility allows a conditional battery under the Weekday style`() {
        val inputSnapshot: ThemeSnapshot = ThemeSnapshot(
            clockVisible = false,
            dateVisible = false,
            clockStyle = ClockStyle.WEEKDAY,
            batteryVisibility = BatteryVisibility.NEVER
        )

        val actualSnapshot: ThemeSnapshot = inputSnapshot.withBatteryVisibility(visibility = BatteryVisibility.CHARGING_OR_LOW)

        assertEquals(
            ThemeSnapshot(
                clockVisible = false,
                dateVisible = false,
                clockStyle = ClockStyle.WEEKDAY,
                batteryVisibility = BatteryVisibility.CHARGING_OR_LOW
            ),
            actualSnapshot
        )
    }
}
