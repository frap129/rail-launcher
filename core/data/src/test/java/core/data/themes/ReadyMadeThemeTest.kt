package core.data.themes

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class ReadyMadeThemeTest {
    @Test
    fun `readyMadeThemeId returns the manifest file name without its suffix`() {
        assertEquals("sunset", readyMadeThemeId(fileName = "sunset.json"))
    }

    @Test
    fun `readyMadeThemeId rejects a file that is not a manifest`() {
        assertNull(readyMadeThemeId(fileName = "sunset.txt"))
    }

    @Test
    fun `readyMadeThemeId rejects an empty id`() {
        assertNull(readyMadeThemeId(fileName = ".json"))
    }

    @Test
    fun `readyMadeThemeManifestPath builds the bundled manifest asset path`() {
        assertEquals("ready_made_themes/sunset.json", readyMadeThemeManifestPath(id = "sunset"))
    }
}
