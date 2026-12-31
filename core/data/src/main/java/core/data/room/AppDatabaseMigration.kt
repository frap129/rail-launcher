package core.data.room

import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase
import core.data.appearance.AppearanceSettings
import core.data.appearance.DimLevel
import core.data.appearance.FontId
import core.data.appearance.IconSize
import core.data.appearance.TextColor
import core.data.appearance.TextSize
import core.data.appearance.ThemeMode
import core.data.folders.FolderRecord
import core.data.icons.model.CustomIcon
import core.data.icons.model.DotColor
import core.data.icons.model.IconShape
import core.data.icons.model.IconStyle
import core.data.icons.model.SYSTEM_ICON_PACK_KEY
import core.data.launches.LaunchCountRecord
import core.data.prefs.AppListOrder
import core.data.prefs.FloatingButtonSettings
import core.data.prefs.LaunchableCustomization
import core.data.prefs.LaunchablePackCustomIconRecord
import core.data.prefs.RailSide
import core.data.prefs.ScrubEdges
import core.data.prefs.SearchEngine
import core.data.prefs.Settings
import core.data.search.SearchHistoryRecord
import core.data.search.StoppedSuggestionRecord
import core.data.shortcuts.ShortcutPlaceholderMark
import core.data.shortcuts.StandaloneShortcutRecord
import core.data.themes.ThemeRecord
import core.data.widgets.PendingAppWidgetRecord
import core.data.widgets.WidgetRecord

private const val REBUILT_FOLDERS_TABLE: String = "folders_rebuilt"

/** Removes the retired App List placement flag while keeping every Folder. */
val MIGRATION_11_12: Migration = object : Migration(11, 12) {
    override fun migrate(db: SupportSQLiteDatabase) {
        db.execSQL("CREATE TABLE $REBUILT_FOLDERS_TABLE (id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL)")
        db.execSQL("INSERT INTO $REBUILT_FOLDERS_TABLE (id) SELECT id FROM ${FolderRecord.TABLE_NAME}")
        db.execSQL("DROP TABLE ${FolderRecord.TABLE_NAME}")
        db.execSQL("ALTER TABLE $REBUILT_FOLDERS_TABLE RENAME TO ${FolderRecord.TABLE_NAME}")
    }
}

/** Adds the switch that hides a Locked Private Space, leaving every other setting in place. */
val MIGRATION_12_13: Migration = object : Migration(12, 13) {
    override fun migrate(db: SupportSQLiteDatabase) {
        db.addBooleanSetting(column = Settings.COLUMN_HIDE_PRIVATE_SPACE_WHEN_LOCKED, isEnabledByDefault = false)
    }
}

/** Adds the table that stores Standalone shortcut keys and when each was added. */
val MIGRATION_13_14: Migration = object : Migration(13, 14) {
    override fun migrate(db: SupportSQLiteDatabase) {
        db.execSQL(
            "CREATE TABLE IF NOT EXISTS ${StandaloneShortcutRecord.TABLE_NAME} " +
                "(key TEXT NOT NULL, added_at INTEGER NOT NULL, PRIMARY KEY(key))"
        )
    }
}

/** Adds the Scrub edges setting, defaulting to both edges, and keeps every other setting. */
val MIGRATION_14_15: Migration = object : Migration(14, 15) {
    override fun migrate(db: SupportSQLiteDatabase) {
        db.execSQL(
            "ALTER TABLE ${Settings.TABLE_NAME} ADD COLUMN ${Settings.COLUMN_SCRUB_EDGES} TEXT NOT NULL DEFAULT '${ScrubEdges.DEFAULT.name}'"
        )
    }
}

/** Adds the Rail side setting, defaulting to the layout end, and keeps every other setting. */
val MIGRATION_15_16: Migration = object : Migration(15, 16) {
    override fun migrate(db: SupportSQLiteDatabase) {
        db.execSQL(
            "ALTER TABLE ${Settings.TABLE_NAME} ADD COLUMN ${Settings.COLUMN_RAIL_SIDE} TEXT NOT NULL DEFAULT '${RailSide.DEFAULT.name}'"
        )
    }
}

/** Adds the nullable Custom icon to every stored Launchable customization. */
val MIGRATION_16_17: Migration = object : Migration(16, 17) {
    override fun migrate(db: SupportSQLiteDatabase) {
        db.execSQL("ALTER TABLE ${LaunchableCustomization.TABLE_NAME} ADD COLUMN icon TEXT")
    }
}

/**
 * Adds the two Search entry switches, defaulting to a swipe up opening Search and a Home press
 * not, and keeps every other setting.
 */
val MIGRATION_17_18: Migration = object : Migration(17, 18) {
    override fun migrate(db: SupportSQLiteDatabase) {
        db.addBooleanSetting(column = Settings.COLUMN_OPEN_SEARCH_ON_SWIPE_UP, isEnabledByDefault = true)
        db.addBooleanSetting(column = Settings.COLUMN_OPEN_SEARCH_ON_HOME_PRESS, isEnabledByDefault = false)
    }
}

/**
 * Adds the Search suggestions switch, defaulting to on, and the table that stores Search history,
 * keeping every other setting.
 */
val MIGRATION_18_19: Migration = object : Migration(18, 19) {
    override fun migrate(db: SupportSQLiteDatabase) {
        db.addBooleanSetting(column = Settings.COLUMN_SEARCH_SUGGESTIONS, isEnabledByDefault = true)
        db.execSQL(
            "CREATE TABLE IF NOT EXISTS ${SearchHistoryRecord.TABLE_NAME} " +
                "(key TEXT NOT NULL, launch_count INTEGER NOT NULL, last_launched_at INTEGER NOT NULL, " +
                "removed INTEGER NOT NULL, PRIMARY KEY(key))"
        )
    }
}

/**
 * Adds the Calculator and web row switches, defaulting to on, the Play Store row switch,
 * defaulting to off, and the Search engine choice, defaulting to no engine, keeping every other
 * setting.
 */
val MIGRATION_19_20: Migration = object : Migration(19, 20) {
    override fun migrate(db: SupportSQLiteDatabase) {
        db.addBooleanSetting(column = Settings.COLUMN_SEARCH_CALCULATOR_ROW, isEnabledByDefault = true)
        db.addBooleanSetting(column = Settings.COLUMN_SEARCH_WEB_ROW, isEnabledByDefault = true)
        db.addBooleanSetting(column = Settings.COLUMN_SEARCH_PLAY_STORE_ROW, isEnabledByDefault = false)
        db.execSQL(
            "ALTER TABLE ${Settings.TABLE_NAME} ADD COLUMN ${Settings.COLUMN_SEARCH_ENGINE} TEXT NOT NULL " +
                "DEFAULT '${SearchEngine.None.name}'"
        )
        db.execSQL("ALTER TABLE ${Settings.TABLE_NAME} ADD COLUMN ${Settings.COLUMN_SEARCH_ENGINE_TEMPLATE} TEXT")
    }
}

/**
 * Adds the Auto-launch and Bottom-anchored results switches, both defaulting to off, and keeps
 * every other setting.
 */
val MIGRATION_20_21: Migration = object : Migration(20, 21) {
    override fun migrate(db: SupportSQLiteDatabase) {
        db.addBooleanSetting(column = Settings.COLUMN_SEARCH_AUTO_LAUNCH, isEnabledByDefault = false)
        db.addBooleanSetting(column = Settings.COLUMN_SEARCH_BOTTOM_ANCHORED_RESULTS, isEnabledByDefault = false)
    }
}

/**
 * Adds the Contact results switch, defaulting to off so Search never asks for the Contacts
 * permission on its own, and keeps every other setting.
 */
val MIGRATION_21_22: Migration = object : Migration(21, 22) {
    override fun migrate(db: SupportSQLiteDatabase) {
        db.addBooleanSetting(column = Settings.COLUMN_SEARCH_CONTACTS, isEnabledByDefault = false)
    }
}

/**
 * Adds the Live web suggestions switch, defaulting to off so Search never contacts the Search
 * engine on its own, and keeps every other setting.
 */
val MIGRATION_22_23: Migration = object : Migration(22, 23) {
    override fun migrate(db: SupportSQLiteDatabase) {
        db.addBooleanSetting(column = Settings.COLUMN_SEARCH_WEB_SUGGESTIONS, isEnabledByDefault = false)
    }
}

/**
 * Adds the Swipe down on Home switch, defaulting to on, and keeps every other setting.
 */
val MIGRATION_23_24: Migration = object : Migration(23, 24) {
    override fun migrate(db: SupportSQLiteDatabase) {
        db.addBooleanSetting(column = Settings.COLUMN_EXPAND_NOTIFICATIONS_ON_SWIPE_DOWN, isEnabledByDefault = true)
    }
}

/**
 * Adds the table that stores Launch counts and the App List order setting, defaulting to Recently
 * used. Adds the Rank Folders by use setting, defaulting to on so Folders rank like the other
 * Launchables, and keeps every other setting.
 */
val MIGRATION_24_25: Migration = object : Migration(24, 25) {
    override fun migrate(db: SupportSQLiteDatabase) {
        db.execSQL(
            "CREATE TABLE IF NOT EXISTS ${LaunchCountRecord.TABLE_NAME} " +
                "(key TEXT NOT NULL, launch_count INTEGER NOT NULL, recent_use_score REAL NOT NULL, " +
                "score_updated_at INTEGER NOT NULL, PRIMARY KEY(key))"
        )
        db.execSQL(
            "ALTER TABLE ${Settings.TABLE_NAME} ADD COLUMN ${Settings.COLUMN_APP_LIST_ORDER} TEXT NOT NULL " +
                "DEFAULT '${AppListOrder.DEFAULT.name}'"
        )
        db.addBooleanSetting(column = Settings.COLUMN_RANK_FOLDERS_BY_USE, isEnabledByDefault = true)
    }
}

/**
 * Adds the Hidden flag to every stored Launchable customization, defaulting to not hidden, and the
 * Show hidden apps Search setting, defaulting to on so Hidden apps stay searchable, keeping every
 * custom name, Custom icon and other setting.
 */
val MIGRATION_25_26: Migration = object : Migration(25, 26) {
    override fun migrate(db: SupportSQLiteDatabase) {
        db.execSQL(
            "ALTER TABLE ${LaunchableCustomization.TABLE_NAME} ADD COLUMN ${LaunchableCustomization.COLUMN_HIDDEN} " +
                "INTEGER NOT NULL DEFAULT 0"
        )
        db.addBooleanSetting(column = Settings.COLUMN_SEARCH_SHOW_HIDDEN_APPS, isEnabledByDefault = true)
    }
}

/**
 * Adds the Show Recently installed setting, defaulting to off so the App List ends where the user
 * expects, and keeps every other setting.
 */
val MIGRATION_26_27: Migration = object : Migration(26, 27) {
    override fun migrate(db: SupportSQLiteDatabase) {
        db.addBooleanSetting(column = Settings.COLUMN_SHOW_RECENTLY_INSTALLED, isEnabledByDefault = false)
    }
}

/**
 * Adds the Rail haptics setting, defaulting on so scrubbing keeps its tick haptics, and keeps
 * every other setting.
 */
val MIGRATION_27_28: Migration = object : Migration(27, 28) {
    override fun migrate(db: SupportSQLiteDatabase) {
        db.addBooleanSetting(column = Settings.COLUMN_RAIL_HAPTICS, isEnabledByDefault = true)
    }
}

/**
 * Adds the Show Rail setting, defaulting on so the Rail draws its marks, and keeps every other
 * setting.
 */
val MIGRATION_28_29: Migration = object : Migration(28, 29) {
    override fun migrate(db: SupportSQLiteDatabase) {
        db.addBooleanSetting(column = Settings.COLUMN_SHOW_RAIL, isEnabledByDefault = true)
    }
}

/**
 * Adds the Suggest often-used Apps setting, defaulting on so Home shows its suggestions, and keeps
 * every other setting.
 */
val MIGRATION_29_30: Migration = object : Migration(29, 30) {
    override fun migrate(db: SupportSQLiteDatabase) {
        db.addBooleanSetting(column = Settings.COLUMN_SUGGEST_OFTEN_USED_APPS, isEnabledByDefault = true)
    }
}

/** Adds the table that stores the keys the user chose Stop suggesting for, and keeps every other table. */
val MIGRATION_30_31: Migration = object : Migration(30, 31) {
    override fun migrate(db: SupportSQLiteDatabase) {
        db.execSQL("CREATE TABLE IF NOT EXISTS ${StoppedSuggestionRecord.TABLE_NAME} (key TEXT NOT NULL, PRIMARY KEY(key))")
    }
}

/** Adds the nullable Rotate Home preference, leaving the screen-size default in effect until the user chooses. */
val MIGRATION_31_32: Migration = object : Migration(31, 32) {
    override fun migrate(db: SupportSQLiteDatabase) {
        db.execSQL("ALTER TABLE ${Settings.TABLE_NAME} ADD COLUMN ${Settings.COLUMN_ROTATE_HOME} INTEGER")
    }
}

/** Adds the default launcher prompt preference, enabled by default, and keeps every other setting. */
val MIGRATION_32_33: Migration = object : Migration(32, 33) {
    override fun migrate(db: SupportSQLiteDatabase) {
        db.addBooleanSetting(column = Settings.COLUMN_DEFAULT_LAUNCHER_PROMPT_ENABLED, isEnabledByDefault = true)
    }
}

/** Marks existing installs onboarded while keeping the fresh-install default off. */
val MIGRATION_33_34: Migration = object : Migration(33, 34) {
    override fun migrate(db: SupportSQLiteDatabase) {
        db.addBooleanSetting(column = Settings.COLUMN_ONBOARDING_COMPLETED, isEnabledByDefault = false)
        db.execSQL("UPDATE ${Settings.TABLE_NAME} SET ${Settings.COLUMN_ONBOARDING_COMPLETED} = 1")
        db.execSQL(
            "INSERT OR IGNORE INTO ${Settings.TABLE_NAME} (id, ${Settings.COLUMN_ONBOARDING_COMPLETED}) VALUES (0, 1)"
        )
    }
}

/** Adds the Home Notifications preference, defaulting on, and keeps every other setting. */
val MIGRATION_34_35: Migration = object : Migration(34, 35) {
    override fun migrate(db: SupportSQLiteDatabase) {
        db.addBooleanSetting(column = Settings.COLUMN_HOME_NOTIFICATIONS_ENABLED, isEnabledByDefault = true)
    }
}

/** Adds the Show notifications in the App List preference, defaulting off, and keeps every other setting. */
val MIGRATION_35_36: Migration = object : Migration(35, 36) {
    override fun migrate(db: SupportSQLiteDatabase) {
        db.addBooleanSetting(column = Settings.COLUMN_SHOW_NOTIFICATIONS_IN_APP_LIST, isEnabledByDefault = false)
    }
}

/** Adds the table that stores Appearance settings, with the Theme mode defaulting to always dark. */
val MIGRATION_36_37: Migration = object : Migration(36, 37) {
    override fun migrate(db: SupportSQLiteDatabase) {
        db.execSQL(
            "CREATE TABLE IF NOT EXISTS ${AppearanceSettings.TABLE_NAME} " +
                "(id INTEGER NOT NULL, ${AppearanceSettings.COLUMN_THEME_MODE} TEXT NOT NULL " +
                "DEFAULT '${ThemeMode.DEFAULT_NAME}', PRIMARY KEY(id))"
        )
    }
}

/** Adds the Accent colour to the Appearance settings, leaving it unset so Material You follows the wallpaper. */
val MIGRATION_37_38: Migration = object : Migration(37, 38) {
    override fun migrate(db: SupportSQLiteDatabase) {
        db.addColumn(
            table = AppearanceSettings.TABLE_NAME,
            column = AppearanceSettings.COLUMN_ACCENT_COLOR,
            definition = "INTEGER"
        )
    }
}

/** Adds the Text colour to the Appearance settings, defaulting to automatic legibility. */
val MIGRATION_38_39: Migration = object : Migration(38, 39) {
    override fun migrate(db: SupportSQLiteDatabase) {
        db.addColumn(
            table = AppearanceSettings.TABLE_NAME,
            column = AppearanceSettings.COLUMN_TEXT_COLOR,
            definition = "TEXT NOT NULL DEFAULT '${TextColor.DEFAULT_NAME}'"
        )
    }
}

/** Adds the Text size to the Appearance settings, defaulting to the system font size. */
val MIGRATION_39_40: Migration = object : Migration(39, 40) {
    override fun migrate(db: SupportSQLiteDatabase) {
        db.addColumn(
            table = AppearanceSettings.TABLE_NAME,
            column = AppearanceSettings.COLUMN_TEXT_SIZE,
            definition = "INTEGER NOT NULL DEFAULT ${TextSize.DEFAULT_PERCENT}"
        )
    }
}

/** Adds the Font to the Appearance settings, defaulting to the system font. */
val MIGRATION_40_41: Migration = object : Migration(40, 41) {
    override fun migrate(db: SupportSQLiteDatabase) {
        db.addColumn(
            table = AppearanceSettings.TABLE_NAME,
            column = AppearanceSettings.COLUMN_FONT_ID,
            definition = "TEXT NOT NULL DEFAULT '${FontId.DEFAULT_NAME}'"
        )
    }
}

/**
 * Adds Two-font mode, defaulting to off, and its Decorative font, left unset so it follows the
 * main Font, keeping the other Appearance settings.
 */
val MIGRATION_41_42: Migration = object : Migration(41, 42) {
    override fun migrate(db: SupportSQLiteDatabase) {
        db.addBooleanColumn(
            table = AppearanceSettings.TABLE_NAME,
            column = AppearanceSettings.COLUMN_TWO_FONT_MODE,
            isEnabledByDefault = false
        )
        db.addColumn(
            table = AppearanceSettings.TABLE_NAME,
            column = AppearanceSettings.COLUMN_DECORATIVE_FONT_ID,
            definition = "TEXT"
        )
    }
}

/**
 * Adds the Icon size to the Appearance settings, defaulting to the default Icon size and keeping
 * the other Appearance settings.
 */
val MIGRATION_42_43: Migration = object : Migration(42, 43) {
    override fun migrate(db: SupportSQLiteDatabase) {
        db.addColumn(
            table = AppearanceSettings.TABLE_NAME,
            column = AppearanceSettings.COLUMN_ICON_SIZE,
            definition = "TEXT NOT NULL DEFAULT '${IconSize.DEFAULT_NAME}'"
        )
    }
}

/**
 * Adds the Hide status bar setting to the Appearance settings, defaulting to off and keeping the
 * other Appearance settings.
 */
val MIGRATION_43_44: Migration = object : Migration(43, 44) {
    override fun migrate(db: SupportSQLiteDatabase) {
        db.addBooleanColumn(
            table = AppearanceSettings.TABLE_NAME,
            column = AppearanceSettings.COLUMN_HIDE_STATUS_BAR,
            isEnabledByDefault = false
        )
    }
}

/**
 * Adds the Dim level to the Appearance settings, defaulting to none and keeping the other
 * Appearance settings.
 */
val MIGRATION_44_45: Migration = object : Migration(44, 45) {
    override fun migrate(db: SupportSQLiteDatabase) {
        db.addColumn(
            table = AppearanceSettings.TABLE_NAME,
            column = AppearanceSettings.COLUMN_DIM_LEVEL,
            definition = "INTEGER NOT NULL DEFAULT ${DimLevel.DEFAULT_PERCENT_NAME}"
        )
    }
}

/**
 * Adds the needs-configuration and needs-binding marks to every stored Widget and the
 * rebind mark to every pending App Widget id, all defaulting to off and keeping the rows.
 */
val MIGRATION_45_46: Migration = object : Migration(45, 46) {
    override fun migrate(db: SupportSQLiteDatabase) {
        db.addBooleanColumn(
            table = WidgetRecord.TABLE_NAME,
            column = WidgetRecord.COLUMN_NEEDS_CONFIGURATION,
            isEnabledByDefault = false
        )
        db.addBooleanColumn(
            table = WidgetRecord.TABLE_NAME,
            column = WidgetRecord.COLUMN_NEEDS_BINDING,
            isEnabledByDefault = false
        )
        db.addBooleanColumn(
            table = PendingAppWidgetRecord.TABLE_NAME,
            column = PendingAppWidgetRecord.COLUMN_IS_REBIND,
            isEnabledByDefault = false
        )
    }
}

/** Adds the table that records which stored Shortcuts a Restore marked, keeping every stored row. */
val MIGRATION_46_47: Migration = object : Migration(46, 47) {
    override fun migrate(db: SupportSQLiteDatabase) {
        db.execSQL(
            "CREATE TABLE IF NOT EXISTS ${ShortcutPlaceholderMark.TABLE_NAME} " +
                "(${ShortcutPlaceholderMark.COLUMN_KEY} TEXT NOT NULL, " +
                "PRIMARY KEY(${ShortcutPlaceholderMark.COLUMN_KEY}))"
        )
    }
}

/** Adds the Double-tap to sleep preference, defaulting off so nothing locks until the user turns it on. */
val MIGRATION_47_48: Migration = object : Migration(47, 48) {
    override fun migrate(db: SupportSQLiteDatabase) {
        db.addBooleanSetting(column = Settings.COLUMN_DOUBLE_TAP_TO_SLEEP, isEnabledByDefault = false)
    }
}

/** Adds the Icon shape setting, defaulting to the system default so every icon keeps today's look. */
val MIGRATION_48_49: Migration = object : Migration(48, 49) {
    override fun migrate(db: SupportSQLiteDatabase) {
        db.addColumn(
            table = Settings.TABLE_NAME,
            column = Settings.COLUMN_ICON_SHAPE,
            definition = "TEXT NOT NULL DEFAULT '${IconShape.DEFAULT_NAME}'"
        )
    }
}

/** Adds the Reshape old icons setting, on by default so non-adaptive icons fit the Icon shape. */
val MIGRATION_49_50: Migration = object : Migration(49, 50) {
    override fun migrate(db: SupportSQLiteDatabase) {
        db.addBooleanSetting(column = Settings.COLUMN_RESHAPE_OLD_ICONS, isEnabledByDefault = true)
    }
}

/** Adds the Icon style and Dot colour settings, defaulting to Icons in the dominant colour so every icon keeps today's look. */
val MIGRATION_50_51: Migration = object : Migration(50, 51) {
    override fun migrate(db: SupportSQLiteDatabase) {
        db.addColumn(
            table = Settings.TABLE_NAME,
            column = Settings.COLUMN_ICON_STYLE,
            definition = "TEXT NOT NULL DEFAULT '${IconStyle.DEFAULT_NAME}'"
        )
        db.addColumn(
            table = Settings.TABLE_NAME,
            column = Settings.COLUMN_DOT_COLOR,
            definition = "TEXT NOT NULL DEFAULT '${DotColor.DEFAULT_NAME}'"
        )
    }
}

/**
 * Adds per-Icon-pack Custom icons. Every existing pack Custom icon that parses becomes a row under
 * the Icon pack active in the settings row, or under the System pack when the System pack is
 * active or the settings row is absent, so it draws exactly where it drew before; values that do
 * not parse are skipped, so a corrupt value cannot break reads of the new table. A row that then
 * holds no name, gallery icon or Hidden mark is removed. Gallery Custom icons stay on their
 * Launchable customization, so they keep drawing under every Icon pack.
 */
val MIGRATION_51_52: Migration = object : Migration(51, 52) {
    override fun migrate(db: SupportSQLiteDatabase) {
        db.execSQL(
            "CREATE TABLE ${LaunchablePackCustomIconRecord.TABLE_NAME} " +
                "(key TEXT NOT NULL, ${LaunchablePackCustomIconRecord.COLUMN_ICON_PACK} TEXT NOT NULL, icon TEXT NOT NULL, " +
                "PRIMARY KEY(key, ${LaunchablePackCustomIconRecord.COLUMN_ICON_PACK}))"
        )
        val packIconPrefix: String = CustomIcon.PackDrawable.ENCODING_PREFIX
        val packIconRemainder: String = "substr(icon, ${packIconPrefix.length + 1})"
        val packIconSeparatorIndex: String =
            "instr($packIconRemainder, '${CustomIcon.PackDrawable.ENCODING_SEPARATOR}')"
        // Mirrors CustomIcon.parse: the exact prefix, then a non-empty pack, separator and drawable.
        val packIconCondition: String = "substr(icon, 1, ${packIconPrefix.length}) = '$packIconPrefix' AND " +
            "$packIconSeparatorIndex > 1 AND length(icon) > ${packIconPrefix.length} + $packIconSeparatorIndex"
        db.execSQL(
            "INSERT INTO ${LaunchablePackCustomIconRecord.TABLE_NAME} " +
                "(key, ${LaunchablePackCustomIconRecord.COLUMN_ICON_PACK}, icon) " +
                "SELECT key, COALESCE((SELECT ${Settings.COLUMN_ICON_PACK} FROM ${Settings.TABLE_NAME} LIMIT 1), " +
                "'$SYSTEM_ICON_PACK_KEY'), icon " +
                "FROM ${LaunchableCustomization.TABLE_NAME} WHERE $packIconCondition"
        )
        db.execSQL(
            "UPDATE ${LaunchableCustomization.TABLE_NAME} SET icon = NULL WHERE $packIconCondition"
        )
        db.execSQL(
            "DELETE FROM ${LaunchableCustomization.TABLE_NAME} " +
                "WHERE name IS NULL AND icon IS NULL AND ${LaunchableCustomization.COLUMN_HIDDEN} = 0"
        )
    }
}

/** Adds the Auto-fill setting, defaulting to off so uncovered Apps keep their system icons. */
val MIGRATION_52_53: Migration = object : Migration(52, 53) {
    override fun migrate(db: SupportSQLiteDatabase) {
        db.addBooleanSetting(column = Settings.COLUMN_AUTO_FILL, isEnabledByDefault = false)
    }
}

/** Adds the table that stores saved Themes as versioned JSON snapshots, keeping every other row. */
val MIGRATION_53_54: Migration = object : Migration(53, 54) {
    override fun migrate(db: SupportSQLiteDatabase) {
        db.execSQL(
            "CREATE TABLE IF NOT EXISTS ${ThemeRecord.TABLE_NAME} " +
                "(id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, name TEXT NOT NULL, snapshot TEXT NOT NULL)"
        )
    }
}

/** Adds a Theme's stored wallpaper file reference, keeping every saved Theme without one. */
val MIGRATION_54_55: Migration = object : Migration(54, 55) {
    override fun migrate(db: SupportSQLiteDatabase) {
        db.execSQL(
            "ALTER TABLE ${ThemeRecord.TABLE_NAME} ADD COLUMN ${ThemeRecord.COLUMN_WALLPAPER} TEXT"
        )
    }
}

/**
 * Adds the Floating button settings table, defaulting to off with no Tap action so Home looks
 * the same until the user turns the button on.
 */
val MIGRATION_55_56: Migration = object : Migration(55, 56) {
    override fun migrate(db: SupportSQLiteDatabase) {
        db.execSQL(
            "CREATE TABLE IF NOT EXISTS ${FloatingButtonSettings.TABLE_NAME} " +
                "(id INTEGER NOT NULL, " +
                "${FloatingButtonSettings.COLUMN_ENABLED} INTEGER NOT NULL DEFAULT ${BooleanColumnDefault.FALSE}, " +
                "${FloatingButtonSettings.COLUMN_TAP_ACTION} TEXT, PRIMARY KEY(id))"
        )
    }
}

/** Adds the Floating button's Swipe-up action column, keeping every row with no Swipe-up action. */
val MIGRATION_56_57: Migration = object : Migration(56, 57) {
    override fun migrate(db: SupportSQLiteDatabase) {
        db.addColumn(
            table = FloatingButtonSettings.TABLE_NAME,
            column = FloatingButtonSettings.COLUMN_SWIPE_UP_ACTION,
            definition = "TEXT"
        )
    }
}

/** Adds the Floating button's corner and vertical offset columns, keeping every row on the default corner and vertical offset. */
val MIGRATION_57_58: Migration = object : Migration(57, 58) {
    override fun migrate(db: SupportSQLiteDatabase) {
        db.addColumn(
            table = FloatingButtonSettings.TABLE_NAME,
            column = FloatingButtonSettings.COLUMN_CORNER,
            definition = "TEXT"
        )
        db.addColumn(
            table = FloatingButtonSettings.TABLE_NAME,
            column = FloatingButtonSettings.COLUMN_VERTICAL_OFFSET_DP,
            definition = "INTEGER NOT NULL DEFAULT 0"
        )
    }
}

/** Every migration Rail applies, so [core.data.room.AppDatabase] can open any database Rail shipped. */
val APP_DATABASE_MIGRATIONS: Array<Migration> = arrayOf(
    MIGRATION_11_12,
    MIGRATION_12_13,
    MIGRATION_13_14,
    MIGRATION_14_15,
    MIGRATION_15_16,
    MIGRATION_16_17,
    MIGRATION_17_18,
    MIGRATION_18_19,
    MIGRATION_19_20,
    MIGRATION_20_21,
    MIGRATION_21_22,
    MIGRATION_22_23,
    MIGRATION_23_24,
    MIGRATION_24_25,
    MIGRATION_25_26,
    MIGRATION_26_27,
    MIGRATION_27_28,
    MIGRATION_28_29,
    MIGRATION_29_30,
    MIGRATION_30_31,
    MIGRATION_31_32,
    MIGRATION_32_33,
    MIGRATION_33_34,
    MIGRATION_34_35,
    MIGRATION_35_36,
    MIGRATION_36_37,
    MIGRATION_37_38,
    MIGRATION_38_39,
    MIGRATION_39_40,
    MIGRATION_40_41,
    MIGRATION_41_42,
    MIGRATION_42_43,
    MIGRATION_43_44,
    MIGRATION_44_45,
    MIGRATION_45_46,
    MIGRATION_46_47,
    MIGRATION_47_48,
    MIGRATION_48_49,
    MIGRATION_49_50,
    MIGRATION_50_51,
    MIGRATION_51_52,
    MIGRATION_52_53,
    MIGRATION_53_54,
    MIGRATION_54_55,
    MIGRATION_55_56,
    MIGRATION_56_57,
    MIGRATION_57_58
)

/** Adds [column] to [table] with [definition], keeping every other column. */
private fun SupportSQLiteDatabase.addColumn(table: String, column: String, definition: String) {
    execSQL("ALTER TABLE $table ADD COLUMN $column $definition")
}

/** Adds the Boolean settings [column], defaulting to [isEnabledByDefault], keeping every other setting. */
private fun SupportSQLiteDatabase.addBooleanSetting(column: String, isEnabledByDefault: Boolean) {
    addBooleanColumn(table = Settings.TABLE_NAME, column = column, isEnabledByDefault = isEnabledByDefault)
}

/** Adds the Boolean [column] to [table], defaulting to [isEnabledByDefault], keeping every other column. */
private fun SupportSQLiteDatabase.addBooleanColumn(table: String, column: String, isEnabledByDefault: Boolean) {
    val defaultValue: String = if (isEnabledByDefault) BooleanColumnDefault.TRUE else BooleanColumnDefault.FALSE
    addColumn(table = table, column = column, definition = "INTEGER NOT NULL DEFAULT $defaultValue")
}
