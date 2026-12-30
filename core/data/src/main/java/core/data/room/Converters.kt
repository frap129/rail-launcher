package core.data.room

import android.content.ComponentName
import androidx.room.TypeConverter
import core.data.appearance.AccentColor
import core.data.appearance.DimLevel
import core.data.appearance.FontId
import core.data.appearance.IconSize
import core.data.appearance.TextColor
import core.data.appearance.TextSize
import core.data.appearance.ThemeMode
import core.data.icons.model.CustomIcon
import core.data.icons.model.DotColor
import core.data.icons.model.Icon
import core.data.icons.model.IconShape
import core.data.icons.model.IconStyle
import core.data.prefs.AppListOrder
import core.data.prefs.BatteryVisibility
import core.data.prefs.ClockStyle
import core.data.prefs.DateFormatPreset
import core.data.prefs.FloatingButtonCorner
import core.data.prefs.HeaderAlignment
import core.data.prefs.HeaderSize
import core.data.prefs.RailSide
import core.data.prefs.ScrubEdges
import core.data.prefs.SearchEngine
import core.data.prefs.TAP_ACTION_LAUNCHABLE_PREFIX
import core.data.prefs.TapAction
import core.data.prefs.TimeFormat
import core.data.widgets.MediaPlayerPlacement
import core.data.widgets.WidgetAreaHeightLimit
import core.data.widgets.WidgetKind
import core.data.widgets.WidgetSpacing
import core.util.WarnOnce
import timber.log.Timber

private const val TAP_ACTION_NONE: String = "none"
private const val TAP_ACTION_OPEN_AGENDA: String = "agenda"
private const val TAP_ACTION_OPEN_SEARCH: String = "search"
private const val TAP_ACTION_OPEN_APP_LIST: String = "app_list"

class Converters {
    /** Logs each unknown stored enum name once, so a query Room re-runs on every write does not log it on every read. */
    private val unknownEnumNameWarnings: WarnOnce<String> = WarnOnce()

    /** The [Enum] entry named [name], or null after logging [fallbackName] when none matches. */
    private inline fun <reified T : Enum<T>> parseStoredEnumOrNull(name: String, fallbackName: String): T? =
        enumValues<T>().firstOrNull { entry -> entry.name == name } ?: run {
            unknownEnumNameWarnings.warnOnce(key = "${T::class.java.name}.$name") {
                Timber.w("Unknown %s name %s; using %s", T::class.java.simpleName, name, fallbackName)
            }
            null
        }

    /** The [Enum] entry named [name], or [default] when a stored name no longer matches an entry. */
    private inline fun <reified T : Enum<T>> parseStoredEnum(name: String, default: T): T =
        parseStoredEnumOrNull(name = name, fallbackName = default.name) ?: default

    @TypeConverter
    fun fromComponentNameToString(componentName: ComponentName): String = componentName.flattenToString()

    @TypeConverter
    fun fromStringToComponentName(componentName: String): ComponentName = ComponentName.unflattenFromString(componentName)!!

    @TypeConverter
    fun fromApplicationIconToString(appIcon: Icon.ApplicationIcon): String = appIcon.packageName

    @TypeConverter
    fun fromStringToApplicationIcon(packageName: String): Icon.ApplicationIcon = Icon.ApplicationIcon(packageName)

    @TypeConverter
    fun fromThemeModeToString(mode: ThemeMode): String = mode.name

    @TypeConverter
    fun fromStringToThemeMode(mode: String): ThemeMode = parseStoredEnum(name = mode, default = ThemeMode.DEFAULT)

    @TypeConverter
    fun fromTextColorToString(textColor: TextColor): String = textColor.name

    @TypeConverter
    fun fromStringToTextColor(textColor: String): TextColor = parseStoredEnum(name = textColor, default = TextColor.DEFAULT)

    @TypeConverter
    fun fromFontIdToString(fontId: FontId): String = fontId.value

    @TypeConverter
    fun fromStringToFontId(value: String): FontId = FontId(value)

    @TypeConverter
    fun fromTextSizeToInt(textSize: TextSize): Int = textSize.percent

    @TypeConverter
    fun fromIntToTextSize(percent: Int): TextSize = TextSize.coerced(percent = percent)

    @TypeConverter
    fun fromDimLevelToInt(dimLevel: DimLevel): Int = dimLevel.percent

    @TypeConverter
    fun fromIntToDimLevel(percent: Int): DimLevel = DimLevel.coerced(percent = percent)

    @TypeConverter
    fun fromIconSizeToString(iconSize: IconSize): String = iconSize.name

    @TypeConverter
    fun fromStringToIconSize(iconSize: String): IconSize = parseStoredEnum(name = iconSize, default = IconSize.DEFAULT)

    @TypeConverter
    fun fromAccentColorToInt(accentColor: AccentColor?): Int? = when (accentColor) {
        null, AccentColor.MaterialYou -> null
        is AccentColor.Custom -> accentColor.argb
    }

    @TypeConverter
    fun fromIntToAccentColor(argb: Int?): AccentColor? = argb?.let(AccentColor::Custom)

    @TypeConverter
    fun fromWidgetKindToString(kind: WidgetKind): String = kind.name

    @TypeConverter
    fun fromStringToWidgetKind(kind: String): WidgetKind = parseStoredEnum(name = kind, default = WidgetKind.UNKNOWN)

    @TypeConverter
    fun fromWidgetAreaHeightLimitToString(limit: WidgetAreaHeightLimit): String = limit.name

    @TypeConverter
    fun fromStringToWidgetAreaHeightLimit(limit: String): WidgetAreaHeightLimit = WidgetAreaHeightLimit.fromName(limit)

    @TypeConverter
    fun fromWidgetSpacingToInt(spacing: WidgetSpacing): Int = spacing.dp

    @TypeConverter
    fun fromIntToWidgetSpacing(dp: Int): WidgetSpacing = WidgetSpacing.fromDp(dp)

    @TypeConverter
    fun fromClockStyleToString(style: ClockStyle): String = style.name

    @TypeConverter
    fun fromStringToClockStyle(style: String): ClockStyle = parseStoredEnum(name = style, default = ClockStyle.CLASSIC)

    @TypeConverter
    fun fromTimeFormatToString(format: TimeFormat): String = format.name

    @TypeConverter
    fun fromStringToTimeFormat(format: String): TimeFormat = parseStoredEnum(name = format, default = TimeFormat.SYSTEM)

    @TypeConverter
    fun fromDateFormatPresetToString(format: DateFormatPreset): String = format.name

    @TypeConverter
    fun fromStringToDateFormatPreset(format: String): DateFormatPreset = parseStoredEnum(name = format, default = DateFormatPreset.FULL)

    @TypeConverter
    fun fromHeaderAlignmentToString(alignment: HeaderAlignment): String = alignment.name

    @TypeConverter
    fun fromStringToHeaderAlignment(alignment: String): HeaderAlignment = parseStoredEnum(name = alignment, default = HeaderAlignment.START)

    @TypeConverter
    fun fromHeaderSizeToString(size: HeaderSize): String = size.name

    @TypeConverter
    fun fromStringToHeaderSize(size: String): HeaderSize = parseStoredEnum(name = size, default = HeaderSize.DEFAULT)

    @TypeConverter
    fun fromBatteryVisibilityToString(visibility: BatteryVisibility): String = visibility.name

    @TypeConverter
    fun fromStringToBatteryVisibility(visibility: String): BatteryVisibility =
        parseStoredEnum(name = visibility, default = BatteryVisibility.NEVER)

    @TypeConverter
    fun fromTapActionToString(setting: TapAction?): String? = when (setting) {
        null, TapAction.SystemDefault -> null
        TapAction.Nothing -> TAP_ACTION_NONE
        TapAction.OpenAgenda -> TAP_ACTION_OPEN_AGENDA
        TapAction.OpenSearch -> TAP_ACTION_OPEN_SEARCH
        TapAction.OpenAppList -> TAP_ACTION_OPEN_APP_LIST
        is TapAction.Launchable -> "$TAP_ACTION_LAUNCHABLE_PREFIX${setting.key}"
    }

    @TypeConverter
    fun fromStringToTapAction(value: String?): TapAction = when {
        value == null -> TapAction.SystemDefault
        value == TAP_ACTION_NONE -> TapAction.Nothing
        value == TAP_ACTION_OPEN_AGENDA -> TapAction.OpenAgenda
        value == TAP_ACTION_OPEN_SEARCH -> TapAction.OpenSearch
        value == TAP_ACTION_OPEN_APP_LIST -> TapAction.OpenAppList
        value.startsWith(TAP_ACTION_LAUNCHABLE_PREFIX) -> TapAction.Launchable(value.removePrefix(TAP_ACTION_LAUNCHABLE_PREFIX))
        else -> TapAction.SystemDefault
    }

    @TypeConverter
    fun fromFloatingButtonCornerToString(corner: FloatingButtonCorner?): String? = corner?.name

    @TypeConverter
    fun fromStringToFloatingButtonCorner(name: String?): FloatingButtonCorner? =
        name?.let { storedName -> parseStoredEnumOrNull<FloatingButtonCorner>(name = storedName, fallbackName = "none") }

    @TypeConverter
    fun fromMediaPlayerPlacementToString(placement: MediaPlayerPlacement): String = placement.name

    @TypeConverter
    fun fromStringToMediaPlayerPlacement(placement: String): MediaPlayerPlacement =
        parseStoredEnum(name = placement, default = MediaPlayerPlacement.BELOW_WIDGET_AREA)

    @TypeConverter
    fun fromScrubEdgesToString(edges: ScrubEdges): String = edges.name

    @TypeConverter
    fun fromStringToScrubEdges(edges: String): ScrubEdges = parseStoredEnum(name = edges, default = ScrubEdges.DEFAULT)

    @TypeConverter
    fun fromRailSideToString(side: RailSide): String = side.name

    @TypeConverter
    fun fromStringToRailSide(side: String): RailSide = parseStoredEnum(name = side, default = RailSide.DEFAULT)

    @TypeConverter
    fun fromAppListOrderToString(order: AppListOrder): String = order.name

    @TypeConverter
    fun fromStringToAppListOrder(order: String): AppListOrder = parseStoredEnum(name = order, default = AppListOrder.DEFAULT)

    @TypeConverter
    fun fromSearchEngineToString(engine: SearchEngine): String = engine.name

    @TypeConverter
    fun fromStringToSearchEngine(engine: String): SearchEngine = parseStoredEnum(name = engine, default = SearchEngine.None)

    @TypeConverter
    fun fromIconShapeToString(iconShape: IconShape): String = iconShape.name

    @TypeConverter
    fun fromStringToIconShape(iconShape: String): IconShape = parseStoredEnum(name = iconShape, default = IconShape.DEFAULT)

    @TypeConverter
    fun fromIconStyleToString(iconStyle: IconStyle): String = iconStyle.name

    @TypeConverter
    fun fromStringToIconStyle(iconStyle: String): IconStyle = parseStoredEnum(name = iconStyle, default = IconStyle.DEFAULT)

    @TypeConverter
    fun fromDotColorToString(dotColor: DotColor): String = dotColor.name

    @TypeConverter
    fun fromStringToDotColor(dotColor: String): DotColor = parseStoredEnum(name = dotColor, default = DotColor.DEFAULT)

    @TypeConverter
    fun fromCustomIconToString(icon: CustomIcon?): String? = icon?.format()

    @TypeConverter
    fun fromStringToCustomIcon(value: String?): CustomIcon? = CustomIcon.parse(value = value)

    @TypeConverter
    fun fromCustomIconImageToString(icon: CustomIcon.Image?): String? = icon?.format()

    @TypeConverter
    fun fromStringToCustomIconImage(value: String?): CustomIcon.Image? = CustomIcon.parse(value = value) as? CustomIcon.Image

    @TypeConverter
    fun fromCalendarIdSetToString(ids: Set<String>): String = ids.joinToString(separator = CALENDAR_ID_SEPARATOR)

    @TypeConverter
    fun fromStringToCalendarIdSet(value: String): Set<String> = value.split(CALENDAR_ID_SEPARATOR).filter { id -> id.isNotBlank() }.toSet()
}

private const val CALENDAR_ID_SEPARATOR: String = ","
