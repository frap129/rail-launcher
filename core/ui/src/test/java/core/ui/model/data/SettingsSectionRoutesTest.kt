package core.ui.model.data

import org.junit.Assert.assertEquals
import org.junit.Test

class SettingsSectionRoutesTest {
    @Test
    fun `points the Media Player settings route at its section`() {
        assertEquals("settings/widgets?section=media", WIDGETS_MEDIA_SETTINGS_ROUTE)
    }

    @Test
    fun `points the Floating button settings route at its section`() {
        assertEquals("settings/popups?section=floating_button", POPUPS_FLOATING_BUTTON_SETTINGS_ROUTE)
    }
}
