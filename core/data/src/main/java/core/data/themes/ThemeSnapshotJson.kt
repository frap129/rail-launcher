package core.data.themes

import core.data.appearance.AccentColor
import core.data.appearance.DimLevel
import core.data.appearance.FontId
import core.data.appearance.IconSize
import core.data.appearance.TextColor
import core.data.appearance.TextSize
import core.data.appearance.ThemeMode
import core.data.appearance.formatAccentColorHex
import core.data.appearance.isImportedFont
import core.data.appearance.parseAccentColorHex
import core.data.icons.model.DotColor
import core.data.icons.model.IconShape
import core.data.icons.model.IconStyle
import core.data.prefs.BatteryVisibility
import core.data.prefs.ClockStyle
import core.data.prefs.DateFormatPreset
import core.data.prefs.HeaderAlignment
import core.data.prefs.HeaderSize
import core.data.prefs.TimeFormat
import org.json.JSONObject

private const val CURRENT_VERSION: Int = 1
private const val KEY_VERSION: String = "version"
private const val KEY_THEME_MODE: String = "theme_mode"
private const val KEY_ACCENT_COLOR: String = "accent_color"
private const val KEY_TEXT_COLOR: String = "text_color"
private const val KEY_TEXT_SIZE: String = "text_size"
private const val KEY_FONT_ID: String = "font_id"
private const val KEY_TWO_FONT_MODE: String = "two_font_mode"
private const val KEY_DECORATIVE_FONT_ID: String = "decorative_font_id"
private const val KEY_ICON_SIZE: String = "icon_size"
private const val KEY_HIDE_STATUS_BAR: String = "hide_status_bar"
private const val KEY_DIM_LEVEL: String = "dim_level"
private const val KEY_ICON_PACK: String = "icon_pack"
private const val KEY_ICON_SHAPE: String = "icon_shape"
private const val KEY_RESHAPE_OLD_ICONS: String = "reshape_old_icons"
private const val KEY_ICON_STYLE: String = "icon_style"
private const val KEY_DOT_COLOR: String = "dot_color"
private const val KEY_AUTO_FILL: String = "auto_fill"
private const val KEY_CLOCK_VISIBLE: String = "clock_visible"
private const val KEY_DATE_VISIBLE: String = "date_visible"
private const val KEY_CLOCK_STYLE: String = "clock_style"
private const val KEY_TIME_FORMAT: String = "time_format"
private const val KEY_SHOW_AM_PM: String = "show_am_pm"
private const val KEY_DATE_FORMAT: String = "date_format"
private const val KEY_ALIGNMENT: String = "alignment"
private const val KEY_HEADER_SIZE: String = "header_size"
private const val KEY_BATTERY_VISIBILITY: String = "battery_visibility"

/** This snapshot as the versioned JSON object stored in a Theme row and reused by `.rlt` files. */
fun ThemeSnapshot.toJson(): String {
    val json: JSONObject = JSONObject()
        .put(KEY_VERSION, CURRENT_VERSION)
        .put(KEY_THEME_MODE, themeMode.name)
        .put(KEY_TEXT_COLOR, textColor.name)
        .put(KEY_TEXT_SIZE, textSize.percent)
        .put(KEY_FONT_ID, fontId.value)
        .put(KEY_TWO_FONT_MODE, twoFontMode)
        .put(KEY_ICON_SIZE, iconSize.name)
        .put(KEY_HIDE_STATUS_BAR, hideStatusBar)
        .put(KEY_DIM_LEVEL, dimLevel.percent)
        .put(KEY_ICON_SHAPE, iconShape.name)
        .put(KEY_RESHAPE_OLD_ICONS, reshapeOldIcons)
        .put(KEY_ICON_STYLE, iconStyle.name)
        .put(KEY_DOT_COLOR, dotColor.name)
        .put(KEY_AUTO_FILL, autoFill)
        .put(KEY_CLOCK_VISIBLE, clockVisible)
        .put(KEY_DATE_VISIBLE, dateVisible)
        .put(KEY_CLOCK_STYLE, clockStyle.name)
        .put(KEY_TIME_FORMAT, timeFormat.name)
        .put(KEY_SHOW_AM_PM, showAmPm)
        .put(KEY_DATE_FORMAT, dateFormat.name)
        .put(KEY_ALIGNMENT, alignment.name)
        .put(KEY_HEADER_SIZE, headerSize.name)
        .put(KEY_BATTERY_VISIBILITY, batteryVisibility.name)
    (accentColor as? AccentColor.Custom)?.let { customAccentColor ->
        json.put(KEY_ACCENT_COLOR, formatAccentColorHex(accentColor = customAccentColor))
    }
    decorativeFontId?.let { fontIdValue -> json.put(KEY_DECORATIVE_FONT_ID, fontIdValue.value) }
    iconPack?.let { iconPackPackageName -> json.put(KEY_ICON_PACK, iconPackPackageName) }
    return json.toString()
}

/**
 * Reads a snapshot from [json], ignoring unknown fields and giving missing fields their defaults.
 * A missing `version` reads as version 1 and a newer version is read leniently the same way, so
 * newer files import into older Rail; rejecting unsupported `.rlt` versions belongs to import
 * validation. The Header layout is normalized so it cannot hide every part, and null is returned
 * when [json] is not a JSON object.
 */
fun parseThemeSnapshot(json: String): ThemeSnapshot? {
    val data: JSONObject = runCatching { JSONObject(json) }.getOrNull() ?: return null
    return parseThemeSnapshot(data = data)
}

/** Reads a snapshot from the parsed JSON [data], sharing [parseThemeSnapshot]'s lenient rules. */
internal fun parseThemeSnapshot(data: JSONObject): ThemeSnapshot? = runCatching {
    ThemeSnapshot(
        themeMode = data.enumOrDefault(key = KEY_THEME_MODE, default = ThemeMode.DEFAULT),
        accentColor = data.optionalString(key = KEY_ACCENT_COLOR)?.let(::parseAccentColorHex) ?: AccentColor.MaterialYou,
        textColor = data.enumOrDefault(key = KEY_TEXT_COLOR, default = TextColor.DEFAULT),
        textSize = TextSize.coerced(percent = data.optInt(KEY_TEXT_SIZE, TextSize.DEFAULT_PERCENT)),
        fontId = data.optionalString(key = KEY_FONT_ID)?.let(::FontId) ?: FontId.SYSTEM,
        twoFontMode = data.optBoolean(KEY_TWO_FONT_MODE, false),
        decorativeFontId = data.optionalString(key = KEY_DECORATIVE_FONT_ID)?.let(::FontId),
        iconSize = data.enumOrDefault(key = KEY_ICON_SIZE, default = IconSize.DEFAULT),
        hideStatusBar = data.optBoolean(KEY_HIDE_STATUS_BAR, false),
        dimLevel = DimLevel.coerced(percent = data.optInt(KEY_DIM_LEVEL, DimLevel.DEFAULT_PERCENT)),
        iconPack = data.optionalString(key = KEY_ICON_PACK),
        iconShape = data.enumOrDefault(key = KEY_ICON_SHAPE, default = IconShape.DEFAULT),
        reshapeOldIcons = data.optBoolean(KEY_RESHAPE_OLD_ICONS, true),
        iconStyle = data.enumOrDefault(key = KEY_ICON_STYLE, default = IconStyle.DEFAULT),
        dotColor = data.enumOrDefault(key = KEY_DOT_COLOR, default = DotColor.DEFAULT),
        autoFill = data.optBoolean(KEY_AUTO_FILL, false),
        clockVisible = data.optBoolean(KEY_CLOCK_VISIBLE, true),
        dateVisible = data.optBoolean(KEY_DATE_VISIBLE, true),
        clockStyle = data.enumOrDefault(key = KEY_CLOCK_STYLE, default = ClockStyle.CLASSIC),
        timeFormat = data.enumOrDefault(key = KEY_TIME_FORMAT, default = TimeFormat.SYSTEM),
        showAmPm = data.optBoolean(KEY_SHOW_AM_PM, false),
        dateFormat = data.enumOrDefault(key = KEY_DATE_FORMAT, default = DateFormatPreset.FULL),
        alignment = data.enumOrDefault(key = KEY_ALIGNMENT, default = HeaderAlignment.START),
        headerSize = data.enumOrDefault(key = KEY_HEADER_SIZE, default = HeaderSize.DEFAULT),
        batteryVisibility = data.enumOrDefault(key = KEY_BATTERY_VISIBILITY, default = BatteryVisibility.NEVER)
    ).withValidHeaderLayout()
}.getOrNull()

/**
 * Reads a bundled ready-made Theme manifest from [json], requiring the exact versioned shape
 * [toJson] writes: version 1, no unknown keys, every required key present, valid enum values,
 * values that survive parsing unchanged, only bundled fonts or the system font, and no Icon
 * pack. Returns null otherwise; [parseThemeSnapshot] stays lenient for stored Themes and `.rlt`
 * files.
 */
fun parseBundledThemeSnapshot(json: String): ThemeSnapshot? {
    val data: JSONObject = runCatching { JSONObject(json) }.getOrNull() ?: return null
    val snapshot: ThemeSnapshot = parseThemeSnapshot(json = json) ?: return null
    if (!snapshot.hasBundledFontsAndNoIconPack()) return null
    val canonical: JSONObject = JSONObject(snapshot.toJson())
    return snapshot.takeIf { data.matchesManifest(canonical = canonical) }
}

private fun ThemeSnapshot.hasBundledFontsAndNoIconPack(): Boolean = iconPack == null &&
    !isImportedFont(fontId = fontId) &&
    decorativeFontId.let { fontId -> fontId == null || !isImportedFont(fontId = fontId) }

private fun JSONObject.matchesManifest(canonical: JSONObject): Boolean {
    val manifestKeys: Set<String> = keys().asSequence().toSet()
    val canonicalKeys: Set<String> = canonical.keys().asSequence().toSet()
    if (manifestKeys != canonicalKeys) return false
    return manifestKeys.all { key: String -> get(key) == canonical.get(key) }
}

private fun JSONObject.optionalString(key: String): String? =
    if (has(key) && !isNull(key)) optString(key).takeIf { value -> value.isNotBlank() } else null

private inline fun <reified T : Enum<T>> JSONObject.enumOrDefault(key: String, default: T): T {
    val name: String = optionalString(key = key) ?: return default
    return enumValues<T>().firstOrNull { entry: T -> entry.name == name } ?: default
}
