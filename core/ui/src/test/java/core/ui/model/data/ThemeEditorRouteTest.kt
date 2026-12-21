package core.ui.model.data

import org.junit.Assert.assertEquals
import org.junit.Test

class ThemeEditorRouteTest {
    @Test
    fun `builds the Theme editor route for a saved Theme`() {
        assertEquals("theme_editor?themeId=7", themeEditorRoute(themeId = 7L))
    }
}
