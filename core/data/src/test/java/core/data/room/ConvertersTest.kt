package core.data.room

import core.data.appearance.AccentColor
import core.data.appearance.AccentColorPalette
import core.data.appearance.DimLevel
import core.data.appearance.IconSize
import core.data.appearance.TextColor
import core.data.appearance.TextSize
import core.data.appearance.ThemeMode
import core.data.icons.model.CustomIcon
import core.data.prefs.AppListOrder
import core.data.prefs.BatteryVisibility
import core.data.prefs.ClockStyle
import core.data.prefs.DateFormatPreset
import core.data.prefs.HeaderAlignment
import core.data.prefs.HeaderSize
import core.data.prefs.RailSide
import core.data.prefs.ScrubEdges
import core.data.prefs.SearchEngine
import core.data.prefs.TapAction
import core.data.prefs.TimeFormat
import core.data.testing.TimberLogRecorder
import core.data.widgets.MediaPlayerPlacement
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ConvertersTest {
    private val converters: Converters = Converters()

    @Test
    fun `round trips Header settings enums by name`() {
        ClockStyle.entries.forEach { style ->
            assertEquals(style, converters.fromStringToClockStyle(converters.fromClockStyleToString(style)))
        }
        TimeFormat.entries.forEach { format ->
            assertEquals(format, converters.fromStringToTimeFormat(converters.fromTimeFormatToString(format)))
        }
        DateFormatPreset.entries.forEach { format ->
            assertEquals(format, converters.fromStringToDateFormatPreset(converters.fromDateFormatPresetToString(format)))
        }
        HeaderAlignment.entries.forEach { alignment ->
            assertEquals(alignment, converters.fromStringToHeaderAlignment(converters.fromHeaderAlignmentToString(alignment)))
        }
        HeaderSize.entries.forEach { size ->
            assertEquals(size, converters.fromStringToHeaderSize(converters.fromHeaderSizeToString(size)))
        }
        BatteryVisibility.entries.forEach { visibility ->
            assertEquals(visibility, converters.fromStringToBatteryVisibility(converters.fromBatteryVisibilityToString(visibility)))
        }
    }

    @Test
    fun `decodes previously stored clock style names`() {
        val inputStoredStyles: Map<String, ClockStyle> = mapOf(
            "CLASSIC" to ClockStyle.CLASSIC,
            "BOLD" to ClockStyle.BOLD,
            "STACKED" to ClockStyle.STACKED,
            "COMPACT" to ClockStyle.COMPACT
        )

        inputStoredStyles.forEach { (storedName, expectedStyle) ->
            assertEquals(expectedStyle, converters.fromStringToClockStyle(storedName))
        }
    }

    @Test
    fun `falls back to defaults for unknown Header settings enum names`() {
        assertEquals(ClockStyle.CLASSIC, converters.fromStringToClockStyle("UNKNOWN"))
        assertEquals(TimeFormat.SYSTEM, converters.fromStringToTimeFormat("UNKNOWN"))
        assertEquals(DateFormatPreset.FULL, converters.fromStringToDateFormatPreset("UNKNOWN"))
        assertEquals(HeaderAlignment.START, converters.fromStringToHeaderAlignment("UNKNOWN"))
        assertEquals(HeaderSize.DEFAULT, converters.fromStringToHeaderSize("UNKNOWN"))
        assertEquals(BatteryVisibility.NEVER, converters.fromStringToBatteryVisibility("UNKNOWN"))
    }

    @Test
    fun `encodes the system default as a null Tap action`() {
        assertNull(converters.fromTapActionToString(TapAction.SystemDefault))
        assertNull(converters.fromTapActionToString(null))
        assertEquals(TapAction.SystemDefault, converters.fromStringToTapAction(null))
    }

    @Test
    fun `round trips every Tap action encoding`() {
        val inputActions: List<TapAction> = listOf(
            TapAction.Nothing,
            TapAction.OpenAgenda,
            TapAction.OpenSearch,
            TapAction.OpenAppList,
            TapAction.Launchable(key = "com.example.app_UserHandle{0}"),
            TapAction.Launchable(key = "launchable:com.example/thing:extra"),
            TapAction.Launchable(key = "rail-folder:1"),
            TapAction.Launchable(key = "shortcut:com.example.messages:new%20message:UserHandle{0}")
        )
        assertEquals("none", converters.fromTapActionToString(TapAction.Nothing))
        assertEquals("agenda", converters.fromTapActionToString(TapAction.OpenAgenda))
        assertEquals("search", converters.fromTapActionToString(TapAction.OpenSearch))
        assertEquals("app_list", converters.fromTapActionToString(TapAction.OpenAppList))
        inputActions.forEach { action ->
            assertEquals(action, converters.fromStringToTapAction(converters.fromTapActionToString(action)))
        }
    }

    @Test
    fun `decodes existing stored Tap action values`() {
        assertEquals(TapAction.Nothing, converters.fromStringToTapAction("none"))
        assertEquals(TapAction.OpenAgenda, converters.fromStringToTapAction("agenda"))
        assertEquals(TapAction.Launchable(key = "com.example.app"), converters.fromStringToTapAction("launchable:com.example.app"))
        assertEquals(
            TapAction.Launchable(key = "shortcut:com.example.messages:new%20message:UserHandle{0}"),
            converters.fromStringToTapAction("launchable:shortcut:com.example.messages:new%20message:UserHandle{0}")
        )
        assertEquals(
            TapAction.Launchable(key = "rail-folder:1"),
            converters.fromStringToTapAction("launchable:rail-folder:1")
        )
    }

    @Test
    fun `falls back to the system default for an unknown Tap action`() {
        assertEquals(TapAction.SystemDefault, converters.fromStringToTapAction("unexpected"))
    }

    @Test
    fun `round trips a set of profile-qualified calendar ids`() {
        val inputIds: Set<String> = setOf("42", "w:7", "w:103")
        assertEquals(inputIds, converters.fromStringToCalendarIdSet(converters.fromCalendarIdSetToString(inputIds)))
    }

    @Test
    fun `decodes an empty calendar id string as an empty set`() {
        assertTrue(converters.fromStringToCalendarIdSet("").isEmpty())
    }

    @Test
    fun `round trips Theme modes by name`() {
        ThemeMode.entries.forEach { mode ->
            assertEquals(mode, converters.fromStringToThemeMode(converters.fromThemeModeToString(mode)))
        }
    }

    @Test
    fun `falls back to always dark for an unknown Theme mode and logs it`() {
        val mockLogRecorder: TimberLogRecorder = TimberLogRecorder()

        mockLogRecorder.record {
            assertEquals(ThemeMode.DARK, converters.fromStringToThemeMode("UNKNOWN"))
        }

        mockLogRecorder.assertLogged(ThemeMode::class.java.simpleName)
        mockLogRecorder.assertLogged("UNKNOWN")
        mockLogRecorder.assertLogged(ThemeMode.DARK.name)
    }

    @Test
    fun `logs an unknown stored enum name only once`() {
        val mockLogRecorder: TimberLogRecorder = TimberLogRecorder()

        mockLogRecorder.record {
            converters.fromStringToThemeMode("UNKNOWN")
            converters.fromStringToThemeMode("UNKNOWN")
        }

        assertEquals(1, mockLogRecorder.countLogged("UNKNOWN"))
    }

    @Test
    fun `round trips Text colours by name`() {
        TextColor.entries.forEach { textColor ->
            assertEquals(textColor, converters.fromStringToTextColor(converters.fromTextColorToString(textColor)))
        }
    }

    @Test
    fun `falls back to automatic for an unknown Text colour`() {
        assertEquals(TextColor.AUTOMATIC, converters.fromStringToTextColor("UNKNOWN"))
    }

    @Test
    fun `round trips Text sizes and coerces a corrupt stored percentage`() {
        val inputTextSize: TextSize = TextSize(115)

        assertEquals(inputTextSize, converters.fromIntToTextSize(converters.fromTextSizeToInt(inputTextSize)))
        assertEquals(TextSize(85), converters.fromIntToTextSize(50))
        assertEquals(TextSize(130), converters.fromIntToTextSize(200))
    }

    @Test
    fun `round trips Dim levels and coerces a corrupt stored percentage`() {
        val inputDimLevel: DimLevel = DimLevel(40)

        assertEquals(inputDimLevel, converters.fromIntToDimLevel(converters.fromDimLevelToInt(inputDimLevel)))
        assertEquals(DimLevel(0), converters.fromIntToDimLevel(-20))
        assertEquals(DimLevel(60), converters.fromIntToDimLevel(200))
    }

    @Test
    fun `round trips Icon sizes by name`() {
        IconSize.entries.forEach { iconSize ->
            assertEquals(iconSize, converters.fromStringToIconSize(converters.fromIconSizeToString(iconSize)))
        }
    }

    @Test
    fun `falls back to the default Icon size for an unknown value`() {
        assertEquals(IconSize.DEFAULT, converters.fromStringToIconSize("UNKNOWN"))
    }

    @Test
    fun `round trips Accent colours and stores Material You as null`() {
        val inputCustomAccentColor: AccentColor.Custom = AccentColorPalette.blue

        assertEquals(
            inputCustomAccentColor,
            converters.fromIntToAccentColor(converters.fromAccentColorToInt(inputCustomAccentColor))
        )
        assertNull(converters.fromAccentColorToInt(AccentColor.MaterialYou))
        assertNull(converters.fromIntToAccentColor(null))
    }

    @Test
    fun `round trips Media Player placements by name`() {
        MediaPlayerPlacement.entries.forEach { placement ->
            assertEquals(placement, converters.fromStringToMediaPlayerPlacement(converters.fromMediaPlayerPlacementToString(placement)))
        }
    }

    @Test
    fun `falls back to below the Widget Area for an unknown Media Player placement`() {
        assertEquals(MediaPlayerPlacement.BELOW_WIDGET_AREA, converters.fromStringToMediaPlayerPlacement("UNKNOWN"))
    }

    @Test
    fun `round trips Scrub edges by name`() {
        ScrubEdges.entries.forEach { edges ->
            assertEquals(edges, converters.fromStringToScrubEdges(converters.fromScrubEdgesToString(edges)))
        }
    }

    @Test
    fun `falls back to both edges for an unknown Scrub edges value`() {
        assertEquals(ScrubEdges.BOTH, converters.fromStringToScrubEdges("UNKNOWN"))
    }

    @Test
    fun `round trips Rail sides by name`() {
        RailSide.entries.forEach { side ->
            assertEquals(side, converters.fromStringToRailSide(converters.fromRailSideToString(side)))
        }
    }

    @Test
    fun `falls back to the layout end for an unknown Rail side value`() {
        assertEquals(RailSide.END, converters.fromStringToRailSide("UNKNOWN"))
    }

    @Test
    fun `round trips App List orders by name`() {
        AppListOrder.entries.forEach { order ->
            assertEquals(order, converters.fromStringToAppListOrder(converters.fromAppListOrderToString(order)))
        }
    }

    @Test
    fun `falls back to Recently used for an unknown App List order value`() {
        assertEquals(AppListOrder.RECENTLY_USED, converters.fromStringToAppListOrder("UNKNOWN"))
    }

    @Test
    fun `round trips Search engines by name`() {
        SearchEngine.entries.forEach { engine ->
            assertEquals(engine, converters.fromStringToSearchEngine(converters.fromSearchEngineToString(engine)))
        }
    }

    @Test
    fun `falls back to no Search engine for an unknown value`() {
        assertEquals(SearchEngine.None, converters.fromStringToSearchEngine("UNKNOWN"))
    }

    @Test
    fun `round trips a gallery Custom icon and a null value`() {
        val inputIcon: CustomIcon.Image = CustomIcon.Image(fileName = "gallery-icon.png")

        val actualIcon: CustomIcon.Image? = converters.fromStringToCustomIconImage(converters.fromCustomIconImageToString(inputIcon))
        val actualNullIcon: CustomIcon.Image? = converters.fromStringToCustomIconImage(converters.fromCustomIconImageToString(null))

        assertEquals(inputIcon, actualIcon)
        assertNull(actualNullIcon)
    }
}
