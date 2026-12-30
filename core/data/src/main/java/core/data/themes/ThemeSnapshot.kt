package core.data.themes

import core.data.appearance.AccentColor
import core.data.appearance.DimLevel
import core.data.appearance.FontId
import core.data.appearance.IconSize
import core.data.appearance.TextColor
import core.data.appearance.TextSize
import core.data.appearance.ThemeMode
import core.data.icons.model.DotColor
import core.data.icons.model.IconShape
import core.data.icons.model.IconStyle
import core.data.prefs.BatteryVisibility
import core.data.prefs.ClockStyle
import core.data.prefs.DateFormatPreset
import core.data.prefs.HeaderAlignment
import core.data.prefs.HeaderSize
import core.data.prefs.TimeFormat

/**
 * The versioned look a Theme owns: the Appearance settings, the Icon pack by package name, Icon
 * shape, Reshape old icons, Icon style, Dot colour, Auto-fill, the clock style and the Header
 * layout options. It never holds Tap actions, Floating button settings, Favorites, Folders,
 * Widgets or Custom icons.
 */
data class ThemeSnapshot(
    val themeMode: ThemeMode = ThemeMode.DEFAULT,
    val accentColor: AccentColor = AccentColor.MaterialYou,
    val textColor: TextColor = TextColor.DEFAULT,
    val textSize: TextSize = TextSize.DEFAULT,
    val fontId: FontId = FontId.SYSTEM,
    val twoFontMode: Boolean = false,
    val decorativeFontId: FontId? = null,
    val iconSize: IconSize = IconSize.DEFAULT,
    val hideStatusBar: Boolean = false,
    val dimLevel: DimLevel = DimLevel.DEFAULT,
    val iconPack: String? = null,
    val iconShape: IconShape = IconShape.DEFAULT,
    val reshapeOldIcons: Boolean = true,
    val iconStyle: IconStyle = IconStyle.DEFAULT,
    val dotColor: DotColor = DotColor.DEFAULT,
    val autoFill: Boolean = false,
    val clockVisible: Boolean = true,
    val dateVisible: Boolean = true,
    val clockStyle: ClockStyle = ClockStyle.CLASSIC,
    val timeFormat: TimeFormat = TimeFormat.SYSTEM,
    val showAmPm: Boolean = false,
    val dateFormat: DateFormatPreset = DateFormatPreset.FULL,
    val alignment: HeaderAlignment = HeaderAlignment.START,
    val headerSize: HeaderSize = HeaderSize.DEFAULT,
    val batteryVisibility: BatteryVisibility = BatteryVisibility.NEVER
)
