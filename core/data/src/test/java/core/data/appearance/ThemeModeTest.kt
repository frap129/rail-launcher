package core.data.appearance

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ThemeModeTest {
    @Test
    fun `always dark is dark and always light is light whatever the system`() {
        assertTrue(ThemeMode.DARK.isDark(isSystemDark = true))
        assertTrue(ThemeMode.DARK.isDark(isSystemDark = false))
        assertFalse(ThemeMode.LIGHT.isDark(isSystemDark = true))
        assertFalse(ThemeMode.LIGHT.isDark(isSystemDark = false))
    }

    @Test
    fun `following the system follows the system dark state`() {
        assertTrue(ThemeMode.SYSTEM.isDark(isSystemDark = true))
        assertFalse(ThemeMode.SYSTEM.isDark(isSystemDark = false))
    }
}
