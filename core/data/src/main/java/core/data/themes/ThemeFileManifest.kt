package core.data.themes

import core.data.appearance.FontId
import java.time.Instant
import org.json.JSONArray
import org.json.JSONObject

/** The versioned Manifest that begins a `.rlt` Theme file. */
internal data class ThemeFileManifest(
    val name: String,
    val snapshot: ThemeSnapshot,
    val createdAt: Instant,
    val fontIds: List<FontId>,
    val omittedFontIds: List<FontId>,
    val includesWallpaper: Boolean,
    val omitsWallpaper: Boolean
) {
    fun toJson(): String {
        val json: JSONObject = JSONObject()
            .put(ThemeFileFormat.KEY_FORMAT_VERSION, ThemeFileFormat.CURRENT_FORMAT_VERSION)
            .put(ThemeFileFormat.KEY_CREATED_AT, createdAt.toString())
            .put(ThemeFileFormat.KEY_NAME, name)
            .put(ThemeFileFormat.KEY_THEME, JSONObject(snapshot.toJson()))
            .put(ThemeFileFormat.KEY_FONTS, fontArray(fontIds = fontIds))
            .put(ThemeFileFormat.KEY_OMITTED_FONTS, omittedFontArray(fontIds = omittedFontIds))
        if (includesWallpaper) {
            json.put(
                ThemeFileFormat.KEY_WALLPAPER,
                JSONObject().put(ThemeFileFormat.KEY_ENTRY, ThemeFileFormat.WALLPAPER_ENTRY)
            )
        }
        if (omitsWallpaper) {
            json.put(ThemeFileFormat.KEY_OMITTED_WALLPAPER, true)
        }
        return json.toString()
    }

    private fun fontArray(fontIds: List<FontId>): JSONArray = JSONArray(
        fontIds.map { fontId ->
            JSONObject()
                .put(ThemeFileFormat.KEY_ID, fontId.value)
                .put(ThemeFileFormat.KEY_ENTRY, ThemeFileFormat.fontEntryName(fontId = fontId))
        }
    )

    private fun omittedFontArray(fontIds: List<FontId>): JSONArray = JSONArray(
        fontIds.map { fontId ->
            JSONObject()
                .put(ThemeFileFormat.KEY_ID, fontId.value)
                .put(ThemeFileFormat.KEY_NAME, importedFontDisplayName(fontId = fontId))
        }
    )
}
