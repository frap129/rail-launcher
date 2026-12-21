package core.data.themes

import core.data.appearance.AppearanceSettings
import core.data.icons.model.IconAppearance
import core.data.prefs.HeaderSettings
import core.data.prefs.Settings
import core.data.prefs.iconAppearance
import core.data.prefs.withVisiblePart

/** The snapshot of the current stored look in [appearanceSettings], [settings] and [headerSettings]. */
internal fun themeSnapshotFrom(appearanceSettings: AppearanceSettings, settings: Settings, headerSettings: HeaderSettings): ThemeSnapshot =
    ThemeSnapshot(
        themeMode = appearanceSettings.themeMode,
        accentColor = appearanceSettings.accentColor,
        textColor = appearanceSettings.textColor,
        textSize = appearanceSettings.textSize,
        fontId = appearanceSettings.fontId,
        twoFontMode = appearanceSettings.twoFontMode,
        decorativeFontId = appearanceSettings.decorativeFontId,
        iconSize = appearanceSettings.iconSize,
        hideStatusBar = appearanceSettings.hideStatusBar,
        dimLevel = appearanceSettings.dimLevel,
        iconPack = settings.iconPack,
        iconShape = settings.iconShape,
        reshapeOldIcons = settings.reshapeOldIcons,
        iconStyle = settings.iconStyle,
        dotColor = settings.dotColor,
        autoFill = settings.autoFill,
        clockVisible = headerSettings.clockVisible,
        dateVisible = headerSettings.dateVisible,
        clockStyle = headerSettings.clockStyle,
        timeFormat = headerSettings.timeFormat,
        showAmPm = headerSettings.showAmPm,
        dateFormat = headerSettings.dateFormat,
        alignment = headerSettings.alignment,
        headerSize = headerSettings.size,
        batteryVisibility = headerSettings.batteryVisibility
    )

/** This snapshot as the Appearance settings row AppTheme resolves. */
fun ThemeSnapshot.toAppearanceSettings(): AppearanceSettings = AppearanceSettings(
    themeMode = themeMode,
    textColor = textColor,
    textSize = textSize,
    iconSize = iconSize,
    hideStatusBar = hideStatusBar,
    dimLevel = dimLevel,
    fontId = fontId,
    twoFontMode = twoFontMode,
    decorativeFontId = decorativeFontId
).withAccentColor(accentColor = accentColor)

/** How every icon draws in this snapshot, with [accentColorArgb] the resolved Accent colour. */
fun ThemeSnapshot.iconAppearance(accentColorArgb: Int): IconAppearance =
    Settings().withThemeSnapshot(snapshot = this).iconAppearance(accentColorArgb = accentColorArgb)

/** These settings with the settings a Theme owns replaced from [snapshot], keeping every other setting. */
internal fun Settings.withThemeSnapshot(snapshot: ThemeSnapshot): Settings = copy(
    iconPack = snapshot.iconPack,
    iconShape = snapshot.iconShape,
    reshapeOldIcons = snapshot.reshapeOldIcons,
    iconStyle = snapshot.iconStyle,
    dotColor = snapshot.dotColor,
    autoFill = snapshot.autoFill
)

/** These Header settings with [snapshot]'s Header layout exactly as it stores it, keeping Tap actions. */
internal fun HeaderSettings.withThemeSnapshot(snapshot: ThemeSnapshot): HeaderSettings = copy(
    clockVisible = snapshot.clockVisible,
    dateVisible = snapshot.dateVisible,
    clockStyle = snapshot.clockStyle,
    timeFormat = snapshot.timeFormat,
    showAmPm = snapshot.showAmPm,
    dateFormat = snapshot.dateFormat,
    alignment = snapshot.alignment,
    size = snapshot.headerSize,
    batteryVisibility = snapshot.batteryVisibility
)

/** This snapshot with its Header layout normalized so it cannot hide every Header part. */
internal fun ThemeSnapshot.withValidHeaderLayout(): ThemeSnapshot = copy(dateVisible = toHeaderSettings().dateVisible)

/** This snapshot's Header layout, showing the Date when the layout hides every Header part. */
fun ThemeSnapshot.toHeaderSettings(): HeaderSettings = HeaderSettings().withThemeSnapshot(snapshot = this).withVisiblePart()
