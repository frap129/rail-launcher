package core.data.themes

import core.data.appearance.AccentColor
import core.data.appearance.TextSize
import core.data.appearance.ThemeMode
import core.data.icons.model.IconShape
import core.data.testing.TEST_SDK
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(manifest = Config.NONE, sdk = [TEST_SDK])
class ThemeSnapshotJsonTest {
    @Test
    fun `strictly reads a bundled manifest written by toJson`() {
        val inputSnapshot: ThemeSnapshot = ThemeSnapshot(
            themeMode = ThemeMode.LIGHT,
            accentColor = AccentColor.Custom(argb = 0xFF2196F3.toInt()),
            textSize = TextSize(115),
            iconShape = IconShape.SQUIRCLE
        )

        val actualSnapshot: ThemeSnapshot? = parseBundledThemeSnapshot(json = inputSnapshot.toJson())

        assertEquals(inputSnapshot, actualSnapshot)
    }

    @Test
    fun `rejects a manifest with a misspelled key`() {
        assertRejectedAfterChangingDefault { json ->
            json.put("theme_modee", json.remove("theme_mode"))
        }
    }

    @Test
    fun `rejects a manifest with an unknown key`() {
        assertRejectedAfterChangingDefault { json -> json.put("unknown_field", true) }
    }

    @Test
    fun `rejects a manifest with a missing field`() {
        assertRejectedAfterChangingDefault { json -> json.remove("font_id") }
    }

    @Test
    fun `rejects a manifest with a non-bundled font`() {
        assertRejectedAfterChangingDefault { json -> json.put("font_id", "custom-font.ttf") }
    }

    @Test
    fun `rejects a manifest with a non-bundled decorative font`() {
        assertRejectedAfterChangingDefault { json ->
            json.put("two_font_mode", true)
            json.put("decorative_font_id", "custom-font.ttf")
        }
    }

    @Test
    fun `rejects a manifest with an Icon pack`() {
        assertRejectedAfterChangingDefault { json -> json.put("icon_pack", "com.example.iconpack") }
    }

    @Test
    fun `rejects a manifest with a bad enum value`() {
        assertRejectedAfterChangingDefault { json -> json.put("theme_mode", "NOT_A_THEME_MODE") }
    }

    @Test
    fun `rejects a manifest with a bad boolean value`() {
        assertRejectedAfterChangingDefault { json -> json.put("auto_fill", "yes") }
    }

    @Test
    fun `rejects a manifest with an out of range number`() {
        assertRejectedAfterChangingDefault { json -> json.put("text_size", 999) }
    }

    @Test
    fun `rejects a manifest with a number written as a string`() {
        assertRejectedAfterChangingDefault { json -> json.put("text_size", "115") }
    }

    @Test
    fun `rejects a manifest with a Header layout that hides every part`() {
        assertRejectedAfterChangingDefault { json ->
            json.put("clock_visible", false)
            json.put("date_visible", false)
        }
    }

    @Test
    fun `rejects a manifest with an unsupported version`() {
        assertRejectedAfterChangingDefault { json -> json.put("version", 2) }
    }

    @Test
    fun `rejects invalid JSON`() {
        assertNull(parseBundledThemeSnapshot(json = """{"version":1,"theme_mode":"""))
    }

    private fun assertRejectedAfterChangingDefault(change: (JSONObject) -> Unit) {
        val json: JSONObject = JSONObject(ThemeSnapshot().toJson())
        change(json)

        assertNull(parseBundledThemeSnapshot(json = json.toString()))
    }
}
