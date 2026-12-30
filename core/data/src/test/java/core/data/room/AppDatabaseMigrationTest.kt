package core.data.room

import android.content.Context
import android.database.Cursor
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase
import core.data.appearance.AppearanceSettings
import core.data.appearance.IconSize
import core.data.appearance.TextColor
import core.data.appearance.ThemeMode
import core.data.favorites.FavoriteRecord
import core.data.folders.FolderRecord
import core.data.icons.model.CustomIcon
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
import core.data.testing.TEST_ACCENT_COLOR
import core.data.testing.TEST_CUSTOM_SEARCH_ENGINE_TEMPLATE
import core.data.testing.TEST_FAVORITE_KEY
import core.data.testing.TEST_ICON_PACK_PACKAGE
import core.data.testing.TEST_SDK
import core.data.testing.createAppDatabaseFromSchema
import core.data.testing.createVersionedDatabase
import core.data.testing.withAppDatabaseFromSchema
import core.data.themes.ThemeRecord
import core.data.widgets.PendingAppWidgetRecord
import core.data.widgets.WidgetRecord
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

private const val FOLDER_DATABASE_NAME: String = "folder-migration-test"
private const val MIGRATION_START_DATABASE_VERSION: Int = 11
private const val SETTINGS_DATABASE_NAME: String = "settings-migration-test"
private const val SETTINGS_DATABASE_VERSION: Int = 12
private const val STANDALONE_SHORTCUTS_DATABASE_NAME: String = "standalone-shortcuts-migration-test"
private const val STANDALONE_SHORTCUTS_DATABASE_VERSION: Int = 13
private const val SCRUB_EDGES_DATABASE_NAME: String = "scrub-edges-migration-test"
private const val SCRUB_EDGES_DATABASE_VERSION: Int = 14
private const val RAIL_SIDE_DATABASE_NAME: String = "rail-side-migration-test"
private const val RAIL_SIDE_DATABASE_VERSION: Int = 15
private const val LAUNCHABLE_CUSTOMIZATIONS_DATABASE_NAME: String = "launchable-customizations-migration-test"
private const val LAUNCHABLE_CUSTOMIZATIONS_DATABASE_VERSION: Int = 16
private const val SEARCH_ENTRIES_DATABASE_NAME: String = "search-entries-migration-test"
private const val SEARCH_ENTRIES_DATABASE_VERSION: Int = 17
private const val SEARCH_SUGGESTIONS_DATABASE_NAME: String = "search-suggestions-migration-test"
private const val SEARCH_SUGGESTIONS_DATABASE_VERSION: Int = 18
private const val SEARCH_ROWS_DATABASE_NAME: String = "search-rows-migration-test"
private const val SEARCH_ROWS_DATABASE_VERSION: Int = 19
private const val AUTO_LAUNCH_DATABASE_NAME: String = "auto-launch-migration-test"
private const val AUTO_LAUNCH_DATABASE_VERSION: Int = 20
private const val CONTACTS_DATABASE_NAME: String = "contacts-migration-test"
private const val CONTACTS_DATABASE_VERSION: Int = 21
private const val WEB_SUGGESTIONS_DATABASE_NAME: String = "web-suggestions-migration-test"
private const val WEB_SUGGESTIONS_DATABASE_VERSION: Int = 22
private const val SWIPE_DOWN_DATABASE_NAME: String = "swipe-down-migration-test"
private const val SWIPE_DOWN_DATABASE_VERSION: Int = 23
private const val MIGRATION_24_25_DATABASE_NAME: String = "migration-24-25-test"
private const val MIGRATION_24_25_DATABASE_VERSION: Int = 24
private const val MIGRATION_25_26_DATABASE_NAME: String = "migration-25-26-test"
private const val MIGRATION_25_26_DATABASE_VERSION: Int = 25
private const val ROOM_OPEN_DATABASE_NAME: String = "room-open-migration-test"
private const val NEEDS_CONFIGURATION_DATABASE_NAME: String = "needs-configuration-migration-test"
private const val SHORTCUT_PLACEHOLDER_DATABASE_NAME: String = "shortcut-placeholder-migration-test"
private const val SHORTCUT_PLACEHOLDER_DATABASE_VERSION: Int = 46
private const val FIRST_FOLDER_ID: Long = 1L
private const val SECOND_FOLDER_ID: Long = 2L
private const val STANDALONE_SHORTCUT_KEY: String = "shortcut:com.example.app:action:UserHandle{0}"

@RunWith(RobolectricTestRunner::class)
@Config(manifest = Config.NONE, sdk = [TEST_SDK])
class AppDatabaseMigrationTest {
    @Test
    fun `removes the App List flag and keeps every Folder`() {
        withDatabase(
            name = FOLDER_DATABASE_NAME,
            version = MIGRATION_START_DATABASE_VERSION,
            createTables = { db: SupportSQLiteDatabase ->
                db.execSQL(
                    "CREATE TABLE ${FolderRecord.TABLE_NAME} (id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, show_in_app_list INTEGER NOT NULL)"
                )
                db.execSQL("INSERT INTO ${FolderRecord.TABLE_NAME} (id, show_in_app_list) VALUES ($FIRST_FOLDER_ID, 1)")
                db.execSQL("INSERT INTO ${FolderRecord.TABLE_NAME} (id, show_in_app_list) VALUES ($SECOND_FOLDER_ID, 0)")
            }
        ) { db ->
            MIGRATION_11_12.migrate(db)

            val actualColumns: List<String> = db.columnNames(table = FolderRecord.TABLE_NAME)
            val actualIds: List<Long> = db.folderIds()

            assertEquals(listOf("id"), actualColumns)
            assertEquals(listOf(FIRST_FOLDER_ID, SECOND_FOLDER_ID), actualIds)
        }
    }

    @Test
    fun `adds the Private Space switch and keeps the settings row`() {
        withDatabase(
            name = SETTINGS_DATABASE_NAME,
            version = SETTINGS_DATABASE_VERSION,
            createTables = { db: SupportSQLiteDatabase ->
                db.createSettingsRow(iconPack = TEST_ICON_PACK_PACKAGE)
            }
        ) { db ->
            MIGRATION_12_13.migrate(db)

            val actualColumns: List<String> = db.columnNames(table = Settings.TABLE_NAME)
            val actualSwitch: Boolean = db.hidePrivateSpaceWhenLocked()
            val actualIconPack: String? = db.iconPack()

            assertEquals(listOf("id", "icon_pack", Settings.COLUMN_HIDE_PRIVATE_SPACE_WHEN_LOCKED), actualColumns)
            assertEquals(false, actualSwitch)
            assertEquals(TEST_ICON_PACK_PACKAGE, actualIconPack)
        }
    }

    @Test
    fun `adds the Standalone shortcut table and keeps the Favorites`() {
        withDatabase(
            name = STANDALONE_SHORTCUTS_DATABASE_NAME,
            version = STANDALONE_SHORTCUTS_DATABASE_VERSION,
            createTables = { db: SupportSQLiteDatabase ->
                db.execSQL(
                    "CREATE TABLE ${FavoriteRecord.TABLE_NAME} (key TEXT NOT NULL, position INTEGER NOT NULL, PRIMARY KEY(key))"
                )
                db.execSQL("INSERT INTO ${FavoriteRecord.TABLE_NAME} (key, position) VALUES ('$TEST_FAVORITE_KEY', 0)")
            }
        ) { db ->
            MIGRATION_13_14.migrate(db)

            assertEquals(listOf("key", "added_at"), db.columnNames(table = StandaloneShortcutRecord.TABLE_NAME))
            assertEquals(listOf(TEST_FAVORITE_KEY), db.favoriteKeys())
        }
    }

    @Test
    fun `adds Scrub edges defaulting to both edges and keeps the settings row`() {
        withDatabase(
            name = SCRUB_EDGES_DATABASE_NAME,
            version = SCRUB_EDGES_DATABASE_VERSION,
            createTables = { db: SupportSQLiteDatabase ->
                db.createSettingsRow(iconPack = TEST_ICON_PACK_PACKAGE, hidePrivateSpaceWhenLocked = true)
            }
        ) { db ->
            MIGRATION_14_15.migrate(db)

            val actualColumns: List<String> = db.columnNames(table = Settings.TABLE_NAME)
            val actualScrubEdges: String = db.scrubEdges()
            val actualIconPack: String? = db.iconPack()
            val actualSwitch: Boolean = db.hidePrivateSpaceWhenLocked()

            assertEquals(
                listOf("id", "icon_pack", Settings.COLUMN_HIDE_PRIVATE_SPACE_WHEN_LOCKED, Settings.COLUMN_SCRUB_EDGES),
                actualColumns
            )
            assertEquals("BOTH", actualScrubEdges)
            assertEquals(TEST_ICON_PACK_PACKAGE, actualIconPack)
            assertEquals(true, actualSwitch)
        }
    }

    @Test
    fun `adds the nullable Custom icon and keeps every Launchable customization`() {
        withDatabase(
            name = LAUNCHABLE_CUSTOMIZATIONS_DATABASE_NAME,
            version = LAUNCHABLE_CUSTOMIZATIONS_DATABASE_VERSION,
            createTables = { db: SupportSQLiteDatabase ->
                db.execSQL("CREATE TABLE ${LaunchableCustomization.TABLE_NAME} (key TEXT NOT NULL, name TEXT, PRIMARY KEY(key))")
                db.execSQL("INSERT INTO ${LaunchableCustomization.TABLE_NAME} (key, name) VALUES ('$TEST_FAVORITE_KEY', 'Renamed')")
            }
        ) { db ->
            MIGRATION_16_17.migrate(db)

            assertEquals(listOf("key", "name", "icon"), db.columnNames(table = LaunchableCustomization.TABLE_NAME))
            assertEquals("Renamed", db.launchableCustomizationName())
            assertEquals(null, db.launchableCustomizationIcon())
        }
    }

    @Test
    fun `adds the Search entries defaulting swipe up on and Home press off and keeps the settings row`() {
        withDatabase(
            name = SEARCH_ENTRIES_DATABASE_NAME,
            version = SEARCH_ENTRIES_DATABASE_VERSION,
            createTables = { db: SupportSQLiteDatabase ->
                db.createSettingsRow(
                    iconPack = TEST_ICON_PACK_PACKAGE,
                    hidePrivateSpaceWhenLocked = true,
                    scrubEdges = ScrubEdges.START,
                    railSide = RailSide.START
                )
            }
        ) { db ->
            MIGRATION_17_18.migrate(db)

            val actualColumns: List<String> = db.columnNames(table = Settings.TABLE_NAME)
            val actualSwipeUp: Boolean = db.openSearchOnSwipeUp()
            val actualHomePress: Boolean = db.openSearchOnHomePress()

            assertEquals(
                listOf(
                    "id",
                    "icon_pack",
                    Settings.COLUMN_HIDE_PRIVATE_SPACE_WHEN_LOCKED,
                    Settings.COLUMN_SCRUB_EDGES,
                    Settings.COLUMN_RAIL_SIDE,
                    Settings.COLUMN_OPEN_SEARCH_ON_SWIPE_UP,
                    Settings.COLUMN_OPEN_SEARCH_ON_HOME_PRESS
                ),
                actualColumns
            )
            assertEquals(true, actualSwipeUp)
            assertEquals(false, actualHomePress)
            assertEquals(TEST_ICON_PACK_PACKAGE, db.iconPack())
            assertEquals(true, db.hidePrivateSpaceWhenLocked())
            assertEquals("START", db.scrubEdges())
            assertEquals("START", db.railSide())
        }
    }

    @Test
    fun `adds the Search suggestions switch defaulting on and the Search history table keeps the settings row`() {
        withDatabase(
            name = SEARCH_SUGGESTIONS_DATABASE_NAME,
            version = SEARCH_SUGGESTIONS_DATABASE_VERSION,
            createTables = { db: SupportSQLiteDatabase ->
                db.createSettingsRow(
                    iconPack = TEST_ICON_PACK_PACKAGE,
                    hidePrivateSpaceWhenLocked = true,
                    scrubEdges = ScrubEdges.START,
                    railSide = RailSide.START,
                    openSearchOnSwipeUp = false,
                    openSearchOnHomePress = true
                )
            }
        ) { db ->
            MIGRATION_18_19.migrate(db)

            assertEquals(
                listOf(
                    "id",
                    "icon_pack",
                    Settings.COLUMN_HIDE_PRIVATE_SPACE_WHEN_LOCKED,
                    Settings.COLUMN_SCRUB_EDGES,
                    Settings.COLUMN_RAIL_SIDE,
                    Settings.COLUMN_OPEN_SEARCH_ON_SWIPE_UP,
                    Settings.COLUMN_OPEN_SEARCH_ON_HOME_PRESS,
                    Settings.COLUMN_SEARCH_SUGGESTIONS
                ),
                db.columnNames(table = Settings.TABLE_NAME)
            )
            assertEquals(true, db.searchSuggestions())
            assertEquals(false, db.openSearchOnSwipeUp())
            assertEquals(true, db.openSearchOnHomePress())
            assertEquals(TEST_ICON_PACK_PACKAGE, db.iconPack())
            assertEquals(true, db.hidePrivateSpaceWhenLocked())
            assertEquals("START", db.scrubEdges())
            assertEquals("START", db.railSide())
            assertEquals(
                listOf("key", "launch_count", "last_launched_at", "removed"),
                db.columnNames(table = SearchHistoryRecord.TABLE_NAME)
            )
        }
    }

    @Test
    fun `adds the Calculator and web rows on, the Play Store row off and no Search engine, and keeps the settings row`() {
        withDatabase(
            name = SEARCH_ROWS_DATABASE_NAME,
            version = SEARCH_ROWS_DATABASE_VERSION,
            createTables = { db: SupportSQLiteDatabase ->
                db.createSettingsRow(
                    iconPack = TEST_ICON_PACK_PACKAGE,
                    hidePrivateSpaceWhenLocked = true,
                    scrubEdges = ScrubEdges.START,
                    railSide = RailSide.START,
                    openSearchOnSwipeUp = false,
                    openSearchOnHomePress = true,
                    searchSuggestions = false
                )
            }
        ) { db ->
            MIGRATION_19_20.migrate(db)

            assertEquals(
                listOf(
                    "id",
                    "icon_pack",
                    Settings.COLUMN_HIDE_PRIVATE_SPACE_WHEN_LOCKED,
                    Settings.COLUMN_SCRUB_EDGES,
                    Settings.COLUMN_RAIL_SIDE,
                    Settings.COLUMN_OPEN_SEARCH_ON_SWIPE_UP,
                    Settings.COLUMN_OPEN_SEARCH_ON_HOME_PRESS,
                    Settings.COLUMN_SEARCH_SUGGESTIONS,
                    Settings.COLUMN_SEARCH_CALCULATOR_ROW,
                    Settings.COLUMN_SEARCH_WEB_ROW,
                    Settings.COLUMN_SEARCH_PLAY_STORE_ROW,
                    Settings.COLUMN_SEARCH_ENGINE,
                    Settings.COLUMN_SEARCH_ENGINE_TEMPLATE
                ),
                db.columnNames(table = Settings.TABLE_NAME)
            )
            assertEquals(true, db.searchCalculatorRow())
            assertEquals(true, db.searchWebRow())
            assertEquals(false, db.searchPlayStoreRow())
            assertEquals(SearchEngine.None.name, db.searchEngine())
            assertNull(db.searchEngineTemplate())
            assertEquals(false, db.searchSuggestions())
            assertEquals(false, db.openSearchOnSwipeUp())
            assertEquals(true, db.openSearchOnHomePress())
            assertEquals(TEST_ICON_PACK_PACKAGE, db.iconPack())
            assertEquals(true, db.hidePrivateSpaceWhenLocked())
            assertEquals("START", db.scrubEdges())
            assertEquals("START", db.railSide())
        }
    }

    @Test
    fun `adds Auto-launch and Bottom-anchored results defaulting off and keeps the settings row`() {
        withDatabase(
            name = AUTO_LAUNCH_DATABASE_NAME,
            version = AUTO_LAUNCH_DATABASE_VERSION,
            createTables = { db: SupportSQLiteDatabase ->
                db.createSettingsRow(
                    iconPack = TEST_ICON_PACK_PACKAGE,
                    hidePrivateSpaceWhenLocked = true,
                    scrubEdges = ScrubEdges.START,
                    railSide = RailSide.START,
                    openSearchOnSwipeUp = false,
                    openSearchOnHomePress = true,
                    searchSuggestions = false,
                    searchCalculatorRow = false,
                    searchWebRow = false,
                    searchPlayStoreRow = false,
                    searchEngine = SearchEngine.Kagi,
                    searchEngineTemplate = TEST_CUSTOM_SEARCH_ENGINE_TEMPLATE
                )
            }
        ) { db ->
            MIGRATION_20_21.migrate(db)

            assertEquals(
                listOf(
                    "id",
                    "icon_pack",
                    Settings.COLUMN_HIDE_PRIVATE_SPACE_WHEN_LOCKED,
                    Settings.COLUMN_SCRUB_EDGES,
                    Settings.COLUMN_RAIL_SIDE,
                    Settings.COLUMN_OPEN_SEARCH_ON_SWIPE_UP,
                    Settings.COLUMN_OPEN_SEARCH_ON_HOME_PRESS,
                    Settings.COLUMN_SEARCH_SUGGESTIONS,
                    Settings.COLUMN_SEARCH_CALCULATOR_ROW,
                    Settings.COLUMN_SEARCH_WEB_ROW,
                    Settings.COLUMN_SEARCH_PLAY_STORE_ROW,
                    Settings.COLUMN_SEARCH_ENGINE,
                    Settings.COLUMN_SEARCH_ENGINE_TEMPLATE,
                    Settings.COLUMN_SEARCH_AUTO_LAUNCH,
                    Settings.COLUMN_SEARCH_BOTTOM_ANCHORED_RESULTS
                ),
                db.columnNames(table = Settings.TABLE_NAME)
            )
            assertEquals(false, db.searchAutoLaunch())
            assertEquals(false, db.searchBottomAnchoredResults())
            assertEquals(false, db.searchCalculatorRow())
            assertEquals(false, db.searchWebRow())
            assertEquals(false, db.searchPlayStoreRow())
            assertEquals(SearchEngine.Kagi.name, db.searchEngine())
            assertEquals(TEST_CUSTOM_SEARCH_ENGINE_TEMPLATE, db.searchEngineTemplate())
            assertEquals(false, db.searchSuggestions())
            assertEquals(false, db.openSearchOnSwipeUp())
            assertEquals(true, db.openSearchOnHomePress())
            assertEquals(TEST_ICON_PACK_PACKAGE, db.iconPack())
            assertEquals(true, db.hidePrivateSpaceWhenLocked())
            assertEquals("START", db.scrubEdges())
            assertEquals("START", db.railSide())
        }
    }

    @Test
    fun `adds the Contact results switch defaulting off and keeps the settings row`() {
        withDatabase(
            name = CONTACTS_DATABASE_NAME,
            version = CONTACTS_DATABASE_VERSION,
            createTables = { db: SupportSQLiteDatabase ->
                db.createSettingsRow(
                    iconPack = TEST_ICON_PACK_PACKAGE,
                    hidePrivateSpaceWhenLocked = true,
                    scrubEdges = ScrubEdges.START,
                    railSide = RailSide.START,
                    openSearchOnSwipeUp = false,
                    openSearchOnHomePress = true,
                    searchSuggestions = false,
                    searchCalculatorRow = false,
                    searchWebRow = false,
                    searchPlayStoreRow = false,
                    searchAutoLaunch = true,
                    searchBottomAnchoredResults = true,
                    searchEngine = SearchEngine.Kagi,
                    searchEngineTemplate = TEST_CUSTOM_SEARCH_ENGINE_TEMPLATE
                )
            }
        ) { db ->
            MIGRATION_21_22.migrate(db)

            assertEquals(
                listOf(
                    "id",
                    "icon_pack",
                    Settings.COLUMN_HIDE_PRIVATE_SPACE_WHEN_LOCKED,
                    Settings.COLUMN_SCRUB_EDGES,
                    Settings.COLUMN_RAIL_SIDE,
                    Settings.COLUMN_OPEN_SEARCH_ON_SWIPE_UP,
                    Settings.COLUMN_OPEN_SEARCH_ON_HOME_PRESS,
                    Settings.COLUMN_SEARCH_SUGGESTIONS,
                    Settings.COLUMN_SEARCH_CALCULATOR_ROW,
                    Settings.COLUMN_SEARCH_WEB_ROW,
                    Settings.COLUMN_SEARCH_PLAY_STORE_ROW,
                    Settings.COLUMN_SEARCH_ENGINE,
                    Settings.COLUMN_SEARCH_ENGINE_TEMPLATE,
                    Settings.COLUMN_SEARCH_AUTO_LAUNCH,
                    Settings.COLUMN_SEARCH_BOTTOM_ANCHORED_RESULTS,
                    Settings.COLUMN_SEARCH_CONTACTS
                ),
                db.columnNames(table = Settings.TABLE_NAME)
            )
            assertEquals(false, db.searchContacts())
            assertEquals(true, db.searchAutoLaunch())
            assertEquals(true, db.searchBottomAnchoredResults())
            assertEquals(false, db.searchCalculatorRow())
            assertEquals(false, db.searchWebRow())
            assertEquals(false, db.searchPlayStoreRow())
            assertEquals(SearchEngine.Kagi.name, db.searchEngine())
            assertEquals(TEST_CUSTOM_SEARCH_ENGINE_TEMPLATE, db.searchEngineTemplate())
            assertEquals(false, db.searchSuggestions())
            assertEquals(false, db.openSearchOnSwipeUp())
            assertEquals(true, db.openSearchOnHomePress())
            assertEquals(TEST_ICON_PACK_PACKAGE, db.iconPack())
            assertEquals(true, db.hidePrivateSpaceWhenLocked())
            assertEquals("START", db.scrubEdges())
            assertEquals("START", db.railSide())
        }
    }

    @Test
    fun `adds the Live web suggestions switch defaulting off and keeps the settings row`() {
        withDatabase(
            name = WEB_SUGGESTIONS_DATABASE_NAME,
            version = WEB_SUGGESTIONS_DATABASE_VERSION,
            createTables = { db: SupportSQLiteDatabase ->
                db.createSettingsRow(
                    iconPack = TEST_ICON_PACK_PACKAGE,
                    hidePrivateSpaceWhenLocked = true,
                    scrubEdges = ScrubEdges.START,
                    railSide = RailSide.START,
                    openSearchOnSwipeUp = false,
                    openSearchOnHomePress = true,
                    searchSuggestions = false,
                    searchCalculatorRow = false,
                    searchWebRow = false,
                    searchPlayStoreRow = false,
                    searchAutoLaunch = true,
                    searchBottomAnchoredResults = true,
                    searchContacts = true,
                    searchEngine = SearchEngine.Kagi,
                    searchEngineTemplate = TEST_CUSTOM_SEARCH_ENGINE_TEMPLATE
                )
            }
        ) { db ->
            MIGRATION_22_23.migrate(db)

            assertEquals(
                listOf(
                    "id",
                    "icon_pack",
                    Settings.COLUMN_HIDE_PRIVATE_SPACE_WHEN_LOCKED,
                    Settings.COLUMN_SCRUB_EDGES,
                    Settings.COLUMN_RAIL_SIDE,
                    Settings.COLUMN_OPEN_SEARCH_ON_SWIPE_UP,
                    Settings.COLUMN_OPEN_SEARCH_ON_HOME_PRESS,
                    Settings.COLUMN_SEARCH_SUGGESTIONS,
                    Settings.COLUMN_SEARCH_CALCULATOR_ROW,
                    Settings.COLUMN_SEARCH_WEB_ROW,
                    Settings.COLUMN_SEARCH_PLAY_STORE_ROW,
                    Settings.COLUMN_SEARCH_ENGINE,
                    Settings.COLUMN_SEARCH_ENGINE_TEMPLATE,
                    Settings.COLUMN_SEARCH_AUTO_LAUNCH,
                    Settings.COLUMN_SEARCH_BOTTOM_ANCHORED_RESULTS,
                    Settings.COLUMN_SEARCH_CONTACTS,
                    Settings.COLUMN_SEARCH_WEB_SUGGESTIONS
                ),
                db.columnNames(table = Settings.TABLE_NAME)
            )
            assertEquals(false, db.searchWebSuggestions())
            assertEquals(true, db.searchContacts())
            assertEquals(true, db.searchAutoLaunch())
            assertEquals(true, db.searchBottomAnchoredResults())
            assertEquals(false, db.searchCalculatorRow())
            assertEquals(false, db.searchWebRow())
            assertEquals(false, db.searchPlayStoreRow())
            assertEquals(SearchEngine.Kagi.name, db.searchEngine())
            assertEquals(TEST_CUSTOM_SEARCH_ENGINE_TEMPLATE, db.searchEngineTemplate())
            assertEquals(false, db.searchSuggestions())
            assertEquals(false, db.openSearchOnSwipeUp())
            assertEquals(true, db.openSearchOnHomePress())
            assertEquals(TEST_ICON_PACK_PACKAGE, db.iconPack())
            assertEquals(true, db.hidePrivateSpaceWhenLocked())
            assertEquals("START", db.scrubEdges())
            assertEquals("START", db.railSide())
        }
    }

    @Test
    fun `adds the Swipe down on Home switch defaulting on and keeps the settings row`() {
        withDatabase(
            name = SWIPE_DOWN_DATABASE_NAME,
            version = SWIPE_DOWN_DATABASE_VERSION,
            createTables = { db: SupportSQLiteDatabase ->
                db.createSettingsRow(
                    iconPack = TEST_ICON_PACK_PACKAGE,
                    openSearchOnSwipeUp = false,
                    searchWebSuggestions = true
                )
            }
        ) { db ->
            MIGRATION_23_24.migrate(db)

            assertEquals(
                listOf(
                    "id",
                    "icon_pack",
                    Settings.COLUMN_OPEN_SEARCH_ON_SWIPE_UP,
                    Settings.COLUMN_SEARCH_WEB_SUGGESTIONS,
                    Settings.COLUMN_EXPAND_NOTIFICATIONS_ON_SWIPE_DOWN
                ),
                db.columnNames(table = Settings.TABLE_NAME)
            )
            assertEquals(true, db.expandNotificationsOnSwipeDown())
            assertEquals(true, db.searchWebSuggestions())
            assertEquals(false, db.openSearchOnSwipeUp())
            assertEquals(TEST_ICON_PACK_PACKAGE, db.iconPack())
        }
    }

    @Test
    fun `adds the Launch count table, the App List order defaulting to Recently used and Rank Folders by use defaulting to on`() {
        withDatabase(
            name = MIGRATION_24_25_DATABASE_NAME,
            version = MIGRATION_24_25_DATABASE_VERSION,
            createTables = { db: SupportSQLiteDatabase ->
                db.createSettingsRow(iconPack = TEST_ICON_PACK_PACKAGE, openSearchOnSwipeUp = false)
            }
        ) { db ->
            MIGRATION_24_25.migrate(db)

            assertEquals(
                listOf(
                    "id",
                    "icon_pack",
                    Settings.COLUMN_OPEN_SEARCH_ON_SWIPE_UP,
                    Settings.COLUMN_APP_LIST_ORDER,
                    Settings.COLUMN_RANK_FOLDERS_BY_USE
                ),
                db.columnNames(table = Settings.TABLE_NAME)
            )
            assertEquals("RECENTLY_USED", db.appListOrder())
            assertEquals(true, db.rankFoldersByUse())
            assertEquals(false, db.openSearchOnSwipeUp())
            assertEquals(TEST_ICON_PACK_PACKAGE, db.iconPack())
            assertEquals(
                listOf(
                    TableColumn(name = "key", type = "TEXT", isNotNull = true, isPrimaryKey = true),
                    TableColumn(name = "launch_count", type = "INTEGER", isNotNull = true, isPrimaryKey = false),
                    TableColumn(name = "recent_use_score", type = "REAL", isNotNull = true, isPrimaryKey = false),
                    TableColumn(name = "score_updated_at", type = "INTEGER", isNotNull = true, isPrimaryKey = false)
                ),
                db.tableColumns(table = LaunchCountRecord.TABLE_NAME)
            )
        }
    }

    @Test
    fun `adds the Hidden flag and Show hidden apps with their defaults and keeps every customization and setting`() {
        withDatabase(
            name = MIGRATION_25_26_DATABASE_NAME,
            version = MIGRATION_25_26_DATABASE_VERSION,
            createTables = { db: SupportSQLiteDatabase ->
                db.execSQL(
                    "CREATE TABLE ${LaunchableCustomization.TABLE_NAME} (key TEXT NOT NULL, name TEXT, icon TEXT, PRIMARY KEY(key))"
                )
                db.execSQL(
                    "INSERT INTO ${LaunchableCustomization.TABLE_NAME} (key, name, icon) VALUES ('$TEST_FAVORITE_KEY', 'Renamed', 'icon')"
                )
                db.createSettingsRow(iconPack = TEST_ICON_PACK_PACKAGE, searchSuggestions = false)
            }
        ) { db ->
            MIGRATION_25_26.migrate(db)

            assertEquals(
                listOf("key", "name", "icon", LaunchableCustomization.COLUMN_HIDDEN),
                db.columnNames(table = LaunchableCustomization.TABLE_NAME)
            )
            assertEquals("Renamed", db.launchableCustomizationName())
            assertEquals("icon", db.launchableCustomizationIcon())
            assertEquals(false, db.launchableCustomizationHidden())
            assertEquals(
                listOf(
                    "id",
                    "icon_pack",
                    Settings.COLUMN_SEARCH_SUGGESTIONS,
                    Settings.COLUMN_SEARCH_SHOW_HIDDEN_APPS
                ),
                db.columnNames(table = Settings.TABLE_NAME)
            )
            assertEquals(true, db.searchShowHiddenApps())
            assertEquals(false, db.searchSuggestions())
            assertEquals(TEST_ICON_PACK_PACKAGE, db.iconPack())
        }
    }

    @Test
    fun `adds Show Recently installed defaulting off and keeps the settings row`() {
        assertAddsBooleanSettingColumn(
            migration = MIGRATION_26_27,
            version = 26,
            column = Settings.COLUMN_SHOW_RECENTLY_INSTALLED,
            expected = false
        )
    }

    @Test
    fun `adds Rail haptics defaulting on and keeps the settings row`() {
        assertAddsBooleanSettingColumn(
            migration = MIGRATION_27_28,
            version = 27,
            column = Settings.COLUMN_RAIL_HAPTICS,
            expected = true
        )
    }

    @Test
    fun `adds Show Rail defaulting on and keeps the settings row`() {
        assertAddsBooleanSettingColumn(
            migration = MIGRATION_28_29,
            version = 28,
            column = Settings.COLUMN_SHOW_RAIL,
            expected = true
        )
    }

    @Test
    fun `adds Suggest often-used Apps defaulting on and keeps the settings row`() {
        assertAddsBooleanSettingColumn(
            migration = MIGRATION_29_30,
            version = 29,
            column = Settings.COLUMN_SUGGEST_OFTEN_USED_APPS,
            expected = true
        )
    }

    @Test
    fun `adds the Stopped suggestion table and keeps the settings row`() {
        withDatabase(
            name = "migration-30-31-test",
            version = 30,
            createTables = { db: SupportSQLiteDatabase -> db.createSettingsRow(iconPack = TEST_ICON_PACK_PACKAGE) }
        ) { db ->
            MIGRATION_30_31.migrate(db)

            assertEquals(
                listOf(TableColumn(name = "key", type = "TEXT", isNotNull = true, isPrimaryKey = true)),
                db.tableColumns(table = StoppedSuggestionRecord.TABLE_NAME)
            )
            assertEquals(TEST_ICON_PACK_PACKAGE, db.iconPack())
        }
    }

    @Test
    fun `adds an unset Rotate Home preference and keeps the settings row`() {
        withDatabase(
            name = "migration-31-32-test",
            version = 31,
            createTables = { db: SupportSQLiteDatabase ->
                db.createSettingsRow(iconPack = TEST_ICON_PACK_PACKAGE, searchSuggestions = false)
            }
        ) { db ->
            MIGRATION_31_32.migrate(db)
            val actualColumns: List<String> = db.columnNames(table = Settings.TABLE_NAME)
            val actualRotateHomeColumn: TableColumn = db.tableColumns(table = Settings.TABLE_NAME).last()
            assertEquals(
                listOf("id", "icon_pack", Settings.COLUMN_SEARCH_SUGGESTIONS, Settings.COLUMN_ROTATE_HOME),
                actualColumns
            )
            assertEquals(TableColumn(Settings.COLUMN_ROTATE_HOME, "INTEGER", false, false), actualRotateHomeColumn)
            assertNull(db.nullableBooleanColumn(Settings.COLUMN_ROTATE_HOME))
            assertFalse(db.searchSuggestions())
            assertEquals(TEST_ICON_PACK_PACKAGE, db.iconPack())
        }
    }

    @Test
    fun `opens a version 31 database with Room after adding Rotate Home`() {
        assertOpensAfterMigration(version = 31)
    }

    @Test
    fun `adds the default launcher prompt enabled by default and keeps the settings row`() {
        assertAddsBooleanSettingColumn(
            migration = MIGRATION_32_33,
            version = 32,
            column = Settings.COLUMN_DEFAULT_LAUNCHER_PROMPT_ENABLED,
            expected = true
        )
    }

    @Test
    fun `opens a version 32 database with Room after adding the default launcher prompt preference`() {
        assertOpensAfterMigration(version = 32)
    }

    @Test
    fun `marks onboarding completed for an existing v33 settings row`() {
        withDatabase(
            name = "migration-33-34-existing-settings-test",
            version = 33,
            createTables = { db: SupportSQLiteDatabase ->
                db.createSettingsRow(iconPack = TEST_ICON_PACK_PACKAGE, searchSuggestions = false)
            }
        ) { db ->
            MIGRATION_33_34.migrate(db)
            val actualColumns: List<String> = db.columnNames(table = Settings.TABLE_NAME)
            val actualOnboardingCompleted: Boolean = db.booleanColumn(Settings.COLUMN_ONBOARDING_COMPLETED)
            val actualIconPack: String? = db.iconPack()
            val actualSearchSuggestions: Boolean = db.searchSuggestions()

            assertEquals(
                listOf("id", "icon_pack", Settings.COLUMN_SEARCH_SUGGESTIONS, Settings.COLUMN_ONBOARDING_COMPLETED),
                actualColumns
            )
            assertEquals(true, actualOnboardingCompleted)
            assertEquals(TEST_ICON_PACK_PACKAGE, actualIconPack)
            assertEquals(false, actualSearchSuggestions)
        }
    }

    @Test
    fun `marks onboarding completed when the v33 settings table is empty`() {
        withDatabase(
            name = "migration-33-34-empty-settings-test",
            version = 33,
            createTables = { db: SupportSQLiteDatabase -> db.createSettingsRow(iconPack = TEST_ICON_PACK_PACKAGE, insertRow = false) }
        ) { db ->
            MIGRATION_33_34.migrate(db)
            val actualOnboardingCompleted: Boolean = db.booleanColumn(Settings.COLUMN_ONBOARDING_COMPLETED)
            val actualIconPack: String? = db.iconPack()

            assertEquals(true, actualOnboardingCompleted)
            assertNull(actualIconPack)
        }
    }

    @Test
    fun `opens a version 33 database with Room after adding the onboarding completed preference`() {
        assertOpensAfterMigration(version = 33)
    }

    @Test
    fun `adds Home Notifications defaulting to on and keeps the other settings`() {
        withDatabase(
            name = "migration-34-35-settings-test",
            version = 34,
            createTables = { db: SupportSQLiteDatabase ->
                db.createSettingsRow(iconPack = TEST_ICON_PACK_PACKAGE, searchSuggestions = false)
            }
        ) { db ->
            MIGRATION_34_35.migrate(db)

            assertEquals(
                listOf("id", "icon_pack", Settings.COLUMN_SEARCH_SUGGESTIONS, Settings.COLUMN_HOME_NOTIFICATIONS_ENABLED),
                db.columnNames(table = Settings.TABLE_NAME)
            )
            assertEquals(true, db.booleanColumn(Settings.COLUMN_HOME_NOTIFICATIONS_ENABLED))
            assertEquals(TEST_ICON_PACK_PACKAGE, db.iconPack())
            assertEquals(false, db.searchSuggestions())
        }
    }

    @Test
    fun `opens a version 34 database with Room after adding the Home Notifications preference`() {
        assertOpensAfterMigration(version = 34)
    }

    @Test
    fun `adds Show notifications in the App List defaulting to off and keeps the other settings`() {
        assertAddsBooleanSettingColumn(
            migration = MIGRATION_35_36,
            version = 35,
            column = Settings.COLUMN_SHOW_NOTIFICATIONS_IN_APP_LIST,
            expected = false
        )
    }

    @Test
    fun `opens a version 35 database with Room after adding the Show notifications in the App List preference`() {
        assertOpensAfterMigration(version = 35)
    }

    @Test
    fun `adds Rail side defaulting to the layout end and keeps the Scrub edges`() {
        withDatabase(
            name = RAIL_SIDE_DATABASE_NAME,
            version = RAIL_SIDE_DATABASE_VERSION,
            createTables = { db: SupportSQLiteDatabase ->
                db.createSettingsRow(
                    iconPack = TEST_ICON_PACK_PACKAGE,
                    hidePrivateSpaceWhenLocked = true,
                    scrubEdges = ScrubEdges.START
                )
            }
        ) { db ->
            MIGRATION_15_16.migrate(db)

            val actualColumns: List<String> = db.columnNames(table = Settings.TABLE_NAME)
            val actualRailSide: String = db.railSide()
            val actualScrubEdges: String = db.scrubEdges()
            val actualIconPack: String? = db.iconPack()
            val actualSwitch: Boolean = db.hidePrivateSpaceWhenLocked()

            assertEquals(
                listOf(
                    "id",
                    "icon_pack",
                    Settings.COLUMN_HIDE_PRIVATE_SPACE_WHEN_LOCKED,
                    Settings.COLUMN_SCRUB_EDGES,
                    Settings.COLUMN_RAIL_SIDE
                ),
                actualColumns
            )
            assertEquals("END", actualRailSide)
            assertEquals("START", actualScrubEdges)
            assertEquals(TEST_ICON_PACK_PACKAGE, actualIconPack)
            assertEquals(true, actualSwitch)
        }
    }

    @Test
    fun `creates the Appearance settings table defaulting to the dark Theme mode`() {
        withDatabase(
            name = "migration-36-37-test",
            version = 36,
            createTables = { db: SupportSQLiteDatabase -> db.createSettingsRow(iconPack = TEST_ICON_PACK_PACKAGE) }
        ) { db ->
            MIGRATION_36_37.migrate(db)

            assertEquals(
                listOf("id", AppearanceSettings.COLUMN_THEME_MODE),
                db.columnNames(table = AppearanceSettings.TABLE_NAME)
            )
            assertEquals(
                TableColumn(AppearanceSettings.COLUMN_THEME_MODE, "TEXT", true, false),
                db.tableColumns(table = AppearanceSettings.TABLE_NAME).last()
            )
            db.execSQL("INSERT INTO ${AppearanceSettings.TABLE_NAME} (id) VALUES (0)")
            assertEquals(ThemeMode.DEFAULT.name, db.themeMode())
        }
    }

    @Test
    fun `opens a version 36 database with Room after adding the Appearance settings table`() {
        assertOpensAfterMigration(version = 36)
    }

    @Test
    fun `adds the Accent colour as Material You and keeps the Theme mode`() {
        withDatabase(
            name = "migration-37-38-test",
            version = 37,
            createTables = { db: SupportSQLiteDatabase ->
                db.createAppearanceSettingsRow(
                    AppearanceSettingsColumn(
                        name = AppearanceSettings.COLUMN_THEME_MODE,
                        definition = "TEXT NOT NULL DEFAULT '${ThemeMode.DEFAULT_NAME}'",
                        value = "'${ThemeMode.LIGHT.name}'"
                    )
                )
            }
        ) { db ->
            MIGRATION_37_38.migrate(db)

            assertEquals(
                listOf("id", AppearanceSettings.COLUMN_THEME_MODE, AppearanceSettings.COLUMN_ACCENT_COLOR),
                db.columnNames(table = AppearanceSettings.TABLE_NAME)
            )
            assertEquals(
                TableColumn(AppearanceSettings.COLUMN_ACCENT_COLOR, "INTEGER", false, false),
                db.tableColumns(table = AppearanceSettings.TABLE_NAME).last()
            )
            assertNull(db.accentColor())
            assertEquals(ThemeMode.LIGHT.name, db.themeMode())
        }
    }

    @Test
    fun `opens a version 37 database with Room after adding the Accent colour`() {
        assertOpensAfterMigration(version = 37)
    }

    @Test
    fun `adds the Text colour defaulting to automatic and keeps the Theme mode and Accent colour`() {
        withDatabase(
            name = "migration-38-39-test",
            version = 38,
            createTables = { db: SupportSQLiteDatabase ->
                db.createAppearanceSettingsRow(
                    AppearanceSettingsColumn(
                        name = AppearanceSettings.COLUMN_THEME_MODE,
                        definition = "TEXT NOT NULL DEFAULT '${ThemeMode.DEFAULT_NAME}'",
                        value = "'${ThemeMode.LIGHT.name}'"
                    ),
                    AppearanceSettingsColumn(
                        name = AppearanceSettings.COLUMN_ACCENT_COLOR,
                        definition = "INTEGER",
                        value = "${TEST_ACCENT_COLOR.argb}"
                    )
                )
            }
        ) { db ->
            MIGRATION_38_39.migrate(db)

            assertEquals(
                listOf(
                    "id",
                    AppearanceSettings.COLUMN_THEME_MODE,
                    AppearanceSettings.COLUMN_ACCENT_COLOR,
                    AppearanceSettings.COLUMN_TEXT_COLOR
                ),
                db.columnNames(table = AppearanceSettings.TABLE_NAME)
            )
            assertEquals(
                TableColumn(AppearanceSettings.COLUMN_TEXT_COLOR, "TEXT", true, false),
                db.tableColumns(table = AppearanceSettings.TABLE_NAME).last()
            )
            assertEquals("AUTOMATIC", db.textColor())
            assertAppearanceSettingsKept(db = db)
        }
    }

    @Test
    fun `opens a version 38 database with Room after adding the Text colour`() {
        assertOpensAfterMigration(version = 38)
    }

    @Test
    fun `adds the Text size defaulting to 100 and keeps the other Appearance settings`() {
        withDatabase(
            name = "migration-39-40-test",
            version = 39,
            createTables = { db: SupportSQLiteDatabase ->
                db.createAppearanceSettingsRow(
                    AppearanceSettingsColumn(
                        name = AppearanceSettings.COLUMN_THEME_MODE,
                        definition = "TEXT NOT NULL DEFAULT '${ThemeMode.DEFAULT_NAME}'",
                        value = "'${ThemeMode.LIGHT.name}'"
                    ),
                    AppearanceSettingsColumn(
                        name = AppearanceSettings.COLUMN_TEXT_COLOR,
                        definition = "TEXT NOT NULL DEFAULT '${TextColor.DEFAULT_NAME}'",
                        value = "'${TextColor.WHITE.name}'"
                    ),
                    AppearanceSettingsColumn(
                        name = AppearanceSettings.COLUMN_ACCENT_COLOR,
                        definition = "INTEGER",
                        value = "${TEST_ACCENT_COLOR.argb}"
                    )
                )
            }
        ) { db ->
            MIGRATION_39_40.migrate(db)

            assertEquals(
                listOf(
                    "id",
                    AppearanceSettings.COLUMN_THEME_MODE,
                    AppearanceSettings.COLUMN_TEXT_COLOR,
                    AppearanceSettings.COLUMN_ACCENT_COLOR,
                    AppearanceSettings.COLUMN_TEXT_SIZE
                ),
                db.columnNames(table = AppearanceSettings.TABLE_NAME)
            )
            assertEquals(
                TableColumn(AppearanceSettings.COLUMN_TEXT_SIZE, "INTEGER", true, false),
                db.tableColumns(table = AppearanceSettings.TABLE_NAME).last()
            )
            assertEquals(100, db.textSize())
            assertAppearanceSettingsKept(db = db, expectedTextColor = "WHITE")
        }
    }

    @Test
    fun `opens a version 39 database with Room after adding the Text size`() {
        assertOpensAfterMigration(version = 39)
    }

    @Test
    fun `adds the Font defaulting to the system font and keeps the other Appearance settings`() {
        withDatabase(
            name = "migration-40-41-test",
            version = 40,
            createTables = { db: SupportSQLiteDatabase ->
                db.createAppearanceSettingsRow(*appearanceSettingsColumnsBeforeFont().toTypedArray())
            }
        ) { db ->
            MIGRATION_40_41.migrate(db)

            assertEquals(
                listOf(
                    "id",
                    AppearanceSettings.COLUMN_THEME_MODE,
                    AppearanceSettings.COLUMN_TEXT_COLOR,
                    AppearanceSettings.COLUMN_TEXT_SIZE,
                    AppearanceSettings.COLUMN_ACCENT_COLOR,
                    AppearanceSettings.COLUMN_FONT_ID
                ),
                db.columnNames(table = AppearanceSettings.TABLE_NAME)
            )
            assertEquals(
                TableColumn(AppearanceSettings.COLUMN_FONT_ID, "TEXT", true, false),
                db.tableColumns(table = AppearanceSettings.TABLE_NAME).last()
            )
            assertEquals("SYSTEM", db.fontId())
            assertAppearanceSettingsKept(db = db, expectedTextColor = "WHITE", expectedTextSize = 115)
        }
    }

    @Test
    fun `opens a version 40 database with Room after adding the Font`() {
        assertOpensAfterMigration(version = 40)
    }

    @Test
    fun `adds Two-font mode and its Decorative font, defaulting to off and unset, keeping the Appearance settings`() {
        withDatabase(
            name = "migration-41-42-test",
            version = 41,
            createTables = { db: SupportSQLiteDatabase -> db.createVersion41AppearanceSettingsRow() }
        ) { db ->
            MIGRATION_41_42.migrate(db)

            assertEquals(
                listOf(
                    "id",
                    AppearanceSettings.COLUMN_THEME_MODE,
                    AppearanceSettings.COLUMN_TEXT_COLOR,
                    AppearanceSettings.COLUMN_TEXT_SIZE,
                    AppearanceSettings.COLUMN_ACCENT_COLOR,
                    AppearanceSettings.COLUMN_FONT_ID,
                    "two_font_mode",
                    "decorative_font_id"
                ),
                db.columnNames(table = AppearanceSettings.TABLE_NAME)
            )
            assertEquals(
                TableColumn("two_font_mode", "INTEGER", true, false),
                db.tableColumn(table = AppearanceSettings.TABLE_NAME, name = "two_font_mode")
            )
            assertEquals(
                TableColumn("decorative_font_id", "TEXT", false, false),
                db.tableColumn(table = AppearanceSettings.TABLE_NAME, name = "decorative_font_id")
            )
            assertEquals(false, db.twoFontMode())
            assertNull(db.decorativeFontId())
            assertAppearanceSettingsKept(
                db = db,
                expectedTextColor = "WHITE",
                expectedTextSize = 115,
                expectedFontId = "SPACE_GROTESK"
            )
        }
    }

    @Test
    fun `opens a version 41 database with Room after adding Two-font mode`() {
        assertOpensAfterMigration(version = 41)
    }

    @Test
    fun `adds the Icon size defaulting to the default size and keeps the Appearance settings`() {
        withDatabase(
            name = "migration-42-43-test",
            version = 42,
            createTables = { db: SupportSQLiteDatabase -> db.createVersion42AppearanceSettingsRow() }
        ) { db ->
            MIGRATION_42_43.migrate(db)

            assertEquals(
                listOf(
                    "id",
                    AppearanceSettings.COLUMN_THEME_MODE,
                    AppearanceSettings.COLUMN_TEXT_COLOR,
                    AppearanceSettings.COLUMN_TEXT_SIZE,
                    AppearanceSettings.COLUMN_ACCENT_COLOR,
                    AppearanceSettings.COLUMN_FONT_ID,
                    "two_font_mode",
                    "decorative_font_id",
                    AppearanceSettings.COLUMN_ICON_SIZE
                ),
                db.columnNames(table = AppearanceSettings.TABLE_NAME)
            )
            assertEquals(
                TableColumn(AppearanceSettings.COLUMN_ICON_SIZE, "TEXT", true, false),
                db.tableColumn(table = AppearanceSettings.TABLE_NAME, name = AppearanceSettings.COLUMN_ICON_SIZE)
            )
            assertEquals("DEFAULT", db.iconSize())
            assertAppearanceSettingsKept(
                db = db,
                expectedTextColor = "WHITE",
                expectedTextSize = 115,
                expectedFontId = "SPACE_GROTESK",
                expectedTwoFontMode = true,
                expectedDecorativeFontId = "FRAUNCES",
                expectedIconSize = "DEFAULT"
            )
        }
    }

    @Test
    fun `opens a version 42 database with Room after adding the Icon size`() {
        assertOpensAfterMigration(version = 42)
    }

    @Test
    fun `adds the Hide status bar setting defaulting to off and keeps the Appearance settings`() {
        withDatabase(
            name = "migration-43-44-test",
            version = 43,
            createTables = { db: SupportSQLiteDatabase -> db.createVersion43AppearanceSettingsRow() }
        ) { db ->
            MIGRATION_43_44.migrate(db)

            assertEquals(
                listOf(
                    "id",
                    AppearanceSettings.COLUMN_THEME_MODE,
                    AppearanceSettings.COLUMN_TEXT_COLOR,
                    AppearanceSettings.COLUMN_TEXT_SIZE,
                    AppearanceSettings.COLUMN_ACCENT_COLOR,
                    AppearanceSettings.COLUMN_FONT_ID,
                    "two_font_mode",
                    "decorative_font_id",
                    AppearanceSettings.COLUMN_ICON_SIZE,
                    AppearanceSettings.COLUMN_HIDE_STATUS_BAR
                ),
                db.columnNames(table = AppearanceSettings.TABLE_NAME)
            )
            assertEquals(
                TableColumn(AppearanceSettings.COLUMN_HIDE_STATUS_BAR, "INTEGER", true, false),
                db.tableColumn(table = AppearanceSettings.TABLE_NAME, name = AppearanceSettings.COLUMN_HIDE_STATUS_BAR)
            )
            assertEquals(false, db.hideStatusBar())
            assertEquals("LARGE", db.iconSize())
            assertAppearanceSettingsKept(
                db = db,
                expectedTextColor = "WHITE",
                expectedTextSize = 115,
                expectedFontId = "SPACE_GROTESK",
                expectedTwoFontMode = true,
                expectedDecorativeFontId = "FRAUNCES",
                expectedIconSize = "LARGE"
            )
        }
    }

    @Test
    fun `opens a version 43 database with Room after adding the Hide status bar setting`() {
        assertOpensAfterMigration(version = 43)
    }

    @Test
    fun `adds the Dim level defaulting to none and keeps the Appearance settings`() {
        withDatabase(
            name = "migration-44-45-test",
            version = 44,
            createTables = { db: SupportSQLiteDatabase -> db.createVersion44AppearanceSettingsRow() }
        ) { db ->
            MIGRATION_44_45.migrate(db)

            assertEquals(
                listOf(
                    "id",
                    AppearanceSettings.COLUMN_THEME_MODE,
                    AppearanceSettings.COLUMN_TEXT_COLOR,
                    AppearanceSettings.COLUMN_TEXT_SIZE,
                    AppearanceSettings.COLUMN_ACCENT_COLOR,
                    AppearanceSettings.COLUMN_FONT_ID,
                    "two_font_mode",
                    "decorative_font_id",
                    AppearanceSettings.COLUMN_ICON_SIZE,
                    AppearanceSettings.COLUMN_HIDE_STATUS_BAR,
                    AppearanceSettings.COLUMN_DIM_LEVEL
                ),
                db.columnNames(table = AppearanceSettings.TABLE_NAME)
            )
            assertEquals(
                TableColumn(AppearanceSettings.COLUMN_DIM_LEVEL, "INTEGER", true, false),
                db.tableColumn(table = AppearanceSettings.TABLE_NAME, name = AppearanceSettings.COLUMN_DIM_LEVEL)
            )
            assertEquals(0, db.dimLevel())
            assertAppearanceSettingsKept(
                db = db,
                expectedTextColor = "WHITE",
                expectedTextSize = 115,
                expectedFontId = "SPACE_GROTESK",
                expectedTwoFontMode = true,
                expectedDecorativeFontId = "FRAUNCES",
                expectedIconSize = "LARGE",
                expectedHideStatusBar = true
            )
        }
    }

    @Test
    fun `opens a version 44 database with Room after adding the Dim level`() {
        assertOpensAfterMigration(version = 44)
    }

    @Test
    fun `adds the rebind marks defaulting to off and keeps the rows`() {
        val context: Context = RuntimeEnvironment.getApplication()
        try {
            withAppDatabaseFromSchema(
                context = context,
                name = NEEDS_CONFIGURATION_DATABASE_NAME,
                version = 45,
                insertRows = { db ->
                    db.execSQL("INSERT INTO widget_places (id, position) VALUES (1, 0)")
                    db.execSQL(
                        "INSERT INTO widgets (id, place_id, page_position, kind, app_widget_id, provider, profile_serial) " +
                            "VALUES (1, 1, 0, 'APP_WIDGET', 7, 'com.example/Provider', 0)"
                    )
                    db.execSQL("INSERT INTO ${PendingAppWidgetRecord.TABLE_NAME} (app_widget_id) VALUES (9)")
                }
            ) { db ->
                MIGRATION_45_46.migrate(db)

                assertEquals(
                    TableColumn(WidgetRecord.COLUMN_NEEDS_CONFIGURATION, "INTEGER", true, false),
                    db.tableColumn(table = WidgetRecord.TABLE_NAME, name = WidgetRecord.COLUMN_NEEDS_CONFIGURATION)
                )
                assertEquals(
                    TableColumn(WidgetRecord.COLUMN_NEEDS_BINDING, "INTEGER", true, false),
                    db.tableColumn(table = WidgetRecord.TABLE_NAME, name = WidgetRecord.COLUMN_NEEDS_BINDING)
                )
                assertEquals(
                    TableColumn(PendingAppWidgetRecord.COLUMN_IS_REBIND, "INTEGER", true, false),
                    db.tableColumn(table = PendingAppWidgetRecord.TABLE_NAME, name = PendingAppWidgetRecord.COLUMN_IS_REBIND)
                )
                assertFalse(db.booleanColumn(columnName = WidgetRecord.COLUMN_NEEDS_CONFIGURATION, table = WidgetRecord.TABLE_NAME))
                assertFalse(db.booleanColumn(columnName = WidgetRecord.COLUMN_NEEDS_BINDING, table = WidgetRecord.TABLE_NAME))
                assertFalse(
                    db.booleanColumn(columnName = PendingAppWidgetRecord.COLUMN_IS_REBIND, table = PendingAppWidgetRecord.TABLE_NAME)
                )
                assertEquals(7, db.appWidgetId(id = 1L))
                assertEquals(9, db.pendingAppWidgetId())
            }
        } finally {
            context.deleteDatabase(NEEDS_CONFIGURATION_DATABASE_NAME)
        }
    }

    @Test
    fun `opens a version 45 database with Room after adding the needs-configuration mark`() {
        assertOpensAfterMigration(version = 45)
    }

    @Test
    fun `adds the Shortcut placeholder mark table and keeps the Standalone shortcuts`() {
        withDatabase(
            name = SHORTCUT_PLACEHOLDER_DATABASE_NAME,
            version = SHORTCUT_PLACEHOLDER_DATABASE_VERSION,
            createTables = { db: SupportSQLiteDatabase ->
                db.execSQL(
                    "CREATE TABLE ${StandaloneShortcutRecord.TABLE_NAME} " +
                        "(key TEXT NOT NULL, added_at INTEGER NOT NULL, PRIMARY KEY(key))"
                )
                db.execSQL(
                    "INSERT INTO ${StandaloneShortcutRecord.TABLE_NAME} (key, added_at) VALUES ('$STANDALONE_SHORTCUT_KEY', 1)"
                )
            }
        ) { db ->
            MIGRATION_46_47.migrate(db)

            assertEquals(
                listOf("key"),
                db.columnNames(table = ShortcutPlaceholderMark.TABLE_NAME)
            )
            assertTrue(db.keys(table = ShortcutPlaceholderMark.TABLE_NAME).isEmpty())
            assertEquals(listOf(STANDALONE_SHORTCUT_KEY), db.keys(table = StandaloneShortcutRecord.TABLE_NAME))
        }
    }

    @Test
    fun `opens a version 46 database with Room after adding the Shortcut placeholder mark table`() {
        assertOpensAfterMigration(version = 46)
    }

    @Test
    fun `adds Double-tap to sleep defaulting to off and keeps the settings row`() {
        assertAddsBooleanSettingColumn(
            migration = MIGRATION_47_48,
            version = 47,
            column = Settings.COLUMN_DOUBLE_TAP_TO_SLEEP,
            expected = false
        )
    }

    @Test
    fun `opens a version 47 database with Room after adding the Double-tap to sleep preference`() {
        assertOpensAfterMigration(version = 47)
    }

    @Test
    fun `adds the Icon shape defaulting to the system default and keeps the settings row`() {
        withDatabase(
            name = "migration-48-49-test",
            version = 48,
            createTables = { db: SupportSQLiteDatabase ->
                db.createSettingsRow(iconPack = TEST_ICON_PACK_PACKAGE, searchSuggestions = false)
            }
        ) { db ->
            MIGRATION_48_49.migrate(db)

            assertEquals(
                listOf(
                    "id",
                    "icon_pack",
                    Settings.COLUMN_SEARCH_SUGGESTIONS,
                    Settings.COLUMN_ICON_SHAPE
                ),
                db.columnNames(table = Settings.TABLE_NAME)
            )
            assertEquals(
                TableColumn(Settings.COLUMN_ICON_SHAPE, "TEXT", true, false),
                db.tableColumns(table = Settings.TABLE_NAME).last()
            )
            assertEquals("SYSTEM_DEFAULT", db.iconShape())
            assertEquals(TEST_ICON_PACK_PACKAGE, db.iconPack())
            assertEquals(false, db.searchSuggestions())
        }
    }

    @Test
    fun `opens a version 48 database with Room after adding the Icon shape`() {
        assertOpensAfterMigration(version = 48)
    }

    @Test
    fun `adds Reshape old icons defaulting to on and keeps the settings row`() {
        assertAddsBooleanSettingColumn(
            migration = MIGRATION_49_50,
            version = 49,
            column = Settings.COLUMN_RESHAPE_OLD_ICONS,
            expected = true
        )
    }

    @Test
    fun `opens a version 49 database with Room after adding Reshape old icons`() {
        assertOpensAfterMigration(version = 49)
    }

    @Test
    fun `adds the Icon style and Dot colour defaulting to Icons and dominant and keeps the settings row`() {
        withDatabase(
            name = "migration-50-51-test",
            version = 50,
            createTables = { db: SupportSQLiteDatabase ->
                db.createSettingsRow(iconPack = TEST_ICON_PACK_PACKAGE, searchSuggestions = false)
            }
        ) { db ->
            MIGRATION_50_51.migrate(db)

            assertEquals(
                listOf(
                    "id",
                    "icon_pack",
                    Settings.COLUMN_SEARCH_SUGGESTIONS,
                    Settings.COLUMN_ICON_STYLE,
                    Settings.COLUMN_DOT_COLOR
                ),
                db.columnNames(table = Settings.TABLE_NAME)
            )
            assertEquals(
                listOf(
                    TableColumn(Settings.COLUMN_ICON_STYLE, "TEXT", true, false),
                    TableColumn(Settings.COLUMN_DOT_COLOR, "TEXT", true, false)
                ),
                db.tableColumns(table = Settings.TABLE_NAME).takeLast(2)
            )
            assertEquals("ICONS", db.iconStyle())
            assertEquals("DOMINANT", db.dotColor())
            assertEquals(TEST_ICON_PACK_PACKAGE, db.iconPack())
            assertEquals(false, db.searchSuggestions())
        }
    }

    @Test
    fun `opens a version 50 database with Room after adding the Icon style`() {
        assertOpensAfterMigration(version = 50)
    }

    @Test
    fun `assigns existing pack Custom icons to the active Icon pack and keeps gallery Custom icons`() {
        withDatabase(
            name = "migration-51-52-test",
            version = 51,
            createTables = { db: SupportSQLiteDatabase ->
                db.createPerPackCustomIconTables(iconPack = TEST_ICON_PACK_PACKAGE)
                db.execSQL(
                    "INSERT INTO ${LaunchableCustomization.TABLE_NAME} (key, name, icon, hidden) VALUES ('pack-only', NULL, '${CustomIcon.PackDrawable.ENCODING_PREFIX}$TEST_ICON_PACK_PACKAGE:calendar', 0)"
                )
                db.execSQL(
                    "INSERT INTO ${LaunchableCustomization.TABLE_NAME} (key, name, icon, hidden) VALUES ('named-pack', 'Renamed', '${CustomIcon.PackDrawable.ENCODING_PREFIX}$TEST_ICON_PACK_PACKAGE:mail', 0)"
                )
                db.execSQL(
                    "INSERT INTO ${LaunchableCustomization.TABLE_NAME} (key, name, icon, hidden) VALUES ('gallery', NULL, 'image:gallery-icon.png', 0)"
                )
                db.execSQL("INSERT INTO ${LaunchableCustomization.TABLE_NAME} (key, name, icon, hidden) VALUES ('named', 'Named', NULL, 0)")
            }
        ) { db ->
            MIGRATION_51_52.migrate(db)

            assertEquals(
                listOf(
                    "named-pack" to TEST_ICON_PACK_PACKAGE,
                    "pack-only" to TEST_ICON_PACK_PACKAGE
                ),
                db.packCustomIconKeysAndPacks()
            )
            assertEquals(
                "${CustomIcon.PackDrawable.ENCODING_PREFIX}$TEST_ICON_PACK_PACKAGE:calendar",
                db.columnValueForKey(table = LaunchablePackCustomIconRecord.TABLE_NAME, column = "icon", key = "pack-only")
            )
            assertEquals(
                "${CustomIcon.PackDrawable.ENCODING_PREFIX}$TEST_ICON_PACK_PACKAGE:mail",
                db.columnValueForKey(table = LaunchablePackCustomIconRecord.TABLE_NAME, column = "icon", key = "named-pack")
            )
            assertEquals(
                "image:gallery-icon.png",
                db.columnValueForKey(table = LaunchableCustomization.TABLE_NAME, column = "icon", key = "gallery")
            )
            assertEquals(null, db.columnValueForKey(table = LaunchableCustomization.TABLE_NAME, column = "icon", key = "named-pack"))
            assertEquals("Renamed", db.columnValueForKey(table = LaunchableCustomization.TABLE_NAME, column = "name", key = "named-pack"))
            assertEquals("Named", db.columnValueForKey(table = LaunchableCustomization.TABLE_NAME, column = "name", key = "named"))
            assertEquals(false, db.rowExistsForKey(table = LaunchableCustomization.TABLE_NAME, key = "pack-only"))
            assertEquals(true, db.rowExistsForKey(table = LaunchableCustomization.TABLE_NAME, key = "gallery"))
            assertEquals(TEST_ICON_PACK_PACKAGE, db.iconPack())
        }
    }

    @Test
    fun `assigns existing pack Custom icons to the System pack when the System pack is active`() {
        withDatabase(
            name = "migration-51-52-system-test",
            version = 51,
            createTables = { db: SupportSQLiteDatabase ->
                db.createPerPackCustomIconTables(iconPack = null)
                db.execSQL(
                    "INSERT INTO ${LaunchableCustomization.TABLE_NAME} (key, name, icon, hidden) VALUES ('pack-only', NULL, '${CustomIcon.PackDrawable.ENCODING_PREFIX}$TEST_ICON_PACK_PACKAGE:calendar', 0)"
                )
                db.execSQL(
                    "INSERT INTO ${LaunchableCustomization.TABLE_NAME} (key, name, icon, hidden) VALUES ('gallery', NULL, 'image:gallery-icon.png', 0)"
                )
            }
        ) { db ->
            MIGRATION_51_52.migrate(db)

            assertEquals(listOf("pack-only" to SYSTEM_ICON_PACK_KEY), db.packCustomIconKeysAndPacks())
            assertEquals(
                "image:gallery-icon.png",
                db.columnValueForKey(table = LaunchableCustomization.TABLE_NAME, column = "icon", key = "gallery")
            )
            assertEquals(false, db.rowExistsForKey(table = LaunchableCustomization.TABLE_NAME, key = "pack-only"))
        }
    }

    @Test
    fun `assigns existing pack Custom icons to the System pack when the settings row is absent`() {
        withDatabase(
            name = "migration-51-52-no-settings-test",
            version = 51,
            createTables = { db: SupportSQLiteDatabase ->
                db.createPerPackCustomIconTables(insertSettingsRow = false)
                db.execSQL(
                    "INSERT INTO ${LaunchableCustomization.TABLE_NAME} (key, name, icon, hidden) VALUES ('pack-only', NULL, '${CustomIcon.PackDrawable.ENCODING_PREFIX}$TEST_ICON_PACK_PACKAGE:calendar', 0)"
                )
            }
        ) { db ->
            MIGRATION_51_52.migrate(db)

            assertEquals(listOf("pack-only" to SYSTEM_ICON_PACK_KEY), db.packCustomIconKeysAndPacks())
            assertEquals(false, db.rowExistsForKey(table = LaunchableCustomization.TABLE_NAME, key = "pack-only"))
        }
    }

    @Test
    fun `skips pack Custom icon values that do not parse`() {
        withDatabase(
            name = "migration-51-52-unparseable-test",
            version = 51,
            createTables = { db: SupportSQLiteDatabase ->
                db.createPerPackCustomIconTables(iconPack = TEST_ICON_PACK_PACKAGE)
                db.execSQL(
                    "INSERT INTO ${LaunchableCustomization.TABLE_NAME} (key, name, icon, hidden) VALUES ('valid-pack', NULL, '${CustomIcon.PackDrawable.ENCODING_PREFIX}$TEST_ICON_PACK_PACKAGE:calendar', 0)"
                )
                db.execSQL(
                    "INSERT INTO ${LaunchableCustomization.TABLE_NAME} (key, name, icon, hidden) VALUES ('corrupt-no-separator', NULL, '${CustomIcon.PackDrawable.ENCODING_PREFIX}$TEST_ICON_PACK_PACKAGE', 0)"
                )
                db.execSQL(
                    "INSERT INTO ${LaunchableCustomization.TABLE_NAME} (key, name, icon, hidden) VALUES ('corrupt-empty-pack', NULL, '${CustomIcon.PackDrawable.ENCODING_PREFIX}:calendar', 0)"
                )
                db.execSQL(
                    "INSERT INTO ${LaunchableCustomization.TABLE_NAME} (key, name, icon, hidden) VALUES ('corrupt-empty-drawable', NULL, '${CustomIcon.PackDrawable.ENCODING_PREFIX}$TEST_ICON_PACK_PACKAGE:', 0)"
                )
                db.execSQL(
                    "INSERT INTO ${LaunchableCustomization.TABLE_NAME} (key, name, icon, hidden) VALUES ('corrupt-uppercase-prefix', NULL, 'PACK-DRAWABLE:$TEST_ICON_PACK_PACKAGE:calendar', 0)"
                )
            }
        ) { db ->
            MIGRATION_51_52.migrate(db)

            assertEquals(
                listOf("valid-pack" to TEST_ICON_PACK_PACKAGE),
                db.packCustomIconKeysAndPacks()
            )
            assertEquals(false, db.rowExistsForKey(table = LaunchableCustomization.TABLE_NAME, key = "valid-pack"))
            assertEquals(
                "${CustomIcon.PackDrawable.ENCODING_PREFIX}$TEST_ICON_PACK_PACKAGE",
                db.columnValueForKey(table = LaunchableCustomization.TABLE_NAME, column = "icon", key = "corrupt-no-separator")
            )
            assertEquals(
                "${CustomIcon.PackDrawable.ENCODING_PREFIX}:calendar",
                db.columnValueForKey(table = LaunchableCustomization.TABLE_NAME, column = "icon", key = "corrupt-empty-pack")
            )
            assertEquals(
                "${CustomIcon.PackDrawable.ENCODING_PREFIX}$TEST_ICON_PACK_PACKAGE:",
                db.columnValueForKey(table = LaunchableCustomization.TABLE_NAME, column = "icon", key = "corrupt-empty-drawable")
            )
            assertEquals(
                "PACK-DRAWABLE:$TEST_ICON_PACK_PACKAGE:calendar",
                db.columnValueForKey(table = LaunchableCustomization.TABLE_NAME, column = "icon", key = "corrupt-uppercase-prefix")
            )
        }
    }

    @Test
    fun `opens a version 51 database with Room after adding per-pack Custom icons`() {
        assertOpensAfterMigration(version = 51)
    }

    @Test
    fun `adds Auto-fill defaulting to off and keeps the settings row`() {
        assertAddsBooleanSettingColumn(
            migration = MIGRATION_52_53,
            version = 52,
            column = Settings.COLUMN_AUTO_FILL,
            expected = false
        )
    }

    @Test
    fun `opens a version 52 database with Room after adding Auto-fill`() {
        assertOpensAfterMigration(version = 52)
    }

    @Test
    fun `adds the Themes table and keeps the settings row`() {
        withDatabase(
            name = "migration-53-54-test",
            version = 53,
            createTables = { db: SupportSQLiteDatabase -> db.createSettingsRow(iconPack = TEST_ICON_PACK_PACKAGE) }
        ) { db ->
            MIGRATION_53_54.migrate(db)

            assertEquals(
                listOf(
                    TableColumn(name = "id", type = "INTEGER", isNotNull = true, isPrimaryKey = true),
                    TableColumn(name = "name", type = "TEXT", isNotNull = true, isPrimaryKey = false),
                    TableColumn(name = "snapshot", type = "TEXT", isNotNull = true, isPrimaryKey = false)
                ),
                db.tableColumns(table = ThemeRecord.TABLE_NAME)
            )
            assertEquals(TEST_ICON_PACK_PACKAGE, db.iconPack())
        }
    }

    @Test
    fun `opens a version 53 database with Room after adding the Themes table`() {
        assertOpensAfterMigration(version = 53)
    }

    @Test
    fun `adds the Theme wallpaper column and keeps every saved Theme`() {
        withDatabase(
            name = "migration-54-55-test",
            version = 54,
            createTables = { db: SupportSQLiteDatabase ->
                db.execSQL(
                    "CREATE TABLE ${ThemeRecord.TABLE_NAME} " +
                        "(id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, name TEXT NOT NULL, snapshot TEXT NOT NULL)"
                )
                db.execSQL("INSERT INTO ${ThemeRecord.TABLE_NAME} (id, name, snapshot) VALUES (1, 'Work', '{}')")
            }
        ) { db: SupportSQLiteDatabase ->
            MIGRATION_54_55.migrate(db)
            assertEquals(
                listOf(
                    TableColumn(name = "id", type = "INTEGER", isNotNull = true, isPrimaryKey = true),
                    TableColumn(name = "name", type = "TEXT", isNotNull = true, isPrimaryKey = false),
                    TableColumn(name = "snapshot", type = "TEXT", isNotNull = true, isPrimaryKey = false),
                    TableColumn(name = ThemeRecord.COLUMN_WALLPAPER, type = "TEXT", isNotNull = false, isPrimaryKey = false)
                ),
                db.tableColumns(table = ThemeRecord.TABLE_NAME)
            )
            db.query(
                "SELECT name, snapshot, ${ThemeRecord.COLUMN_WALLPAPER} FROM ${ThemeRecord.TABLE_NAME} WHERE id = 1"
            ).use { cursor: Cursor ->
                assertTrue(cursor.moveToFirst())
                assertEquals("Work", cursor.getString(0))
                assertEquals("{}", cursor.getString(1))
                assertTrue(cursor.isNull(2))
            }
        }
    }

    @Test
    fun `opens a version 54 database with Room after adding the Theme wallpaper column`() {
        assertOpensAfterMigration(version = 54)
    }

    @Test
    fun `adds the Floating button settings table and keeps the settings row`() {
        withDatabase(
            name = "migration-55-56-test",
            version = 55,
            createTables = { db: SupportSQLiteDatabase -> db.createSettingsRow(iconPack = TEST_ICON_PACK_PACKAGE) }
        ) { db: SupportSQLiteDatabase ->
            MIGRATION_55_56.migrate(db)

            assertEquals(
                listOf(
                    TableColumn(name = "id", type = "INTEGER", isNotNull = true, isPrimaryKey = true),
                    TableColumn(name = FloatingButtonSettings.COLUMN_ENABLED, type = "INTEGER", isNotNull = true, isPrimaryKey = false),
                    TableColumn(name = FloatingButtonSettings.COLUMN_TAP_ACTION, type = "TEXT", isNotNull = false, isPrimaryKey = false)
                ),
                db.tableColumns(table = FloatingButtonSettings.TABLE_NAME)
            )
            assertEquals(TEST_ICON_PACK_PACKAGE, db.iconPack())
        }
    }

    @Test
    fun `opens a version 55 database with Room after adding the Floating button settings table`() {
        assertOpensAfterMigration(version = 55)
    }

    @Test
    fun `adds the Floating button Swipe-up action column and keeps the Tap action`() {
        withDatabase(
            name = "migration-56-57-test",
            version = 56,
            createTables = { db: SupportSQLiteDatabase ->
                db.execSQL(
                    "CREATE TABLE ${FloatingButtonSettings.TABLE_NAME} " +
                        "(id INTEGER NOT NULL, " +
                        "${FloatingButtonSettings.COLUMN_ENABLED} INTEGER NOT NULL DEFAULT 0, " +
                        "${FloatingButtonSettings.COLUMN_TAP_ACTION} TEXT, PRIMARY KEY(id))"
                )
                db.execSQL(
                    "INSERT INTO ${FloatingButtonSettings.TABLE_NAME} " +
                        "(id, ${FloatingButtonSettings.COLUMN_ENABLED}, ${FloatingButtonSettings.COLUMN_TAP_ACTION}) " +
                        "VALUES (0, 1, 'search')"
                )
            }
        ) { db: SupportSQLiteDatabase ->
            MIGRATION_56_57.migrate(db)

            assertEquals(
                listOf(
                    TableColumn(name = "id", type = "INTEGER", isNotNull = true, isPrimaryKey = true),
                    TableColumn(name = FloatingButtonSettings.COLUMN_ENABLED, type = "INTEGER", isNotNull = true, isPrimaryKey = false),
                    TableColumn(name = FloatingButtonSettings.COLUMN_TAP_ACTION, type = "TEXT", isNotNull = false, isPrimaryKey = false),
                    TableColumn(
                        name = FloatingButtonSettings.COLUMN_SWIPE_UP_ACTION,
                        type = "TEXT",
                        isNotNull = false,
                        isPrimaryKey = false
                    )
                ),
                db.tableColumns(table = FloatingButtonSettings.TABLE_NAME)
            )
            db.query(
                "SELECT ${FloatingButtonSettings.COLUMN_ENABLED}, ${FloatingButtonSettings.COLUMN_TAP_ACTION}, " +
                    "${FloatingButtonSettings.COLUMN_SWIPE_UP_ACTION} FROM ${FloatingButtonSettings.TABLE_NAME} WHERE id = 0"
            ).use { cursor: Cursor ->
                assertTrue(cursor.moveToFirst())
                assertEquals(1, cursor.getInt(0))
                assertEquals("search", cursor.getString(1))
                assertTrue(cursor.isNull(2))
            }
        }
    }

    @Test
    fun `opens a version 56 database with Room after adding the Floating button Swipe-up action column`() {
        assertOpensAfterMigration(version = 56)
    }

    @Test
    fun `adds the Floating button corner and vertical offset columns and keeps its actions`() {
        val context: Context = RuntimeEnvironment.getApplication()
        try {
            withAppDatabaseFromSchema(
                context = context,
                name = "migration-57-58-test",
                version = 57,
                insertRows = { db ->
                    db.execSQL(
                        "INSERT INTO ${FloatingButtonSettings.TABLE_NAME} " +
                            "(id, ${FloatingButtonSettings.COLUMN_ENABLED}, ${FloatingButtonSettings.COLUMN_TAP_ACTION}, " +
                            "${FloatingButtonSettings.COLUMN_SWIPE_UP_ACTION}) VALUES (0, 1, 'search', 'app_list')"
                    )
                }
            ) { db ->
                MIGRATION_57_58.migrate(db)

                assertEquals(
                    listOf(
                        TableColumn(name = "id", type = "INTEGER", isNotNull = true, isPrimaryKey = true),
                        TableColumn(name = FloatingButtonSettings.COLUMN_ENABLED, type = "INTEGER", isNotNull = true, isPrimaryKey = false),
                        TableColumn(
                            name = FloatingButtonSettings.COLUMN_TAP_ACTION,
                            type = "TEXT",
                            isNotNull = false,
                            isPrimaryKey = false
                        ),
                        TableColumn(
                            name = FloatingButtonSettings.COLUMN_SWIPE_UP_ACTION,
                            type = "TEXT",
                            isNotNull = false,
                            isPrimaryKey = false
                        ),
                        TableColumn(name = FloatingButtonSettings.COLUMN_CORNER, type = "TEXT", isNotNull = false, isPrimaryKey = false),
                        TableColumn(
                            name = FloatingButtonSettings.COLUMN_VERTICAL_OFFSET_DP,
                            type = "INTEGER",
                            isNotNull = true,
                            isPrimaryKey = false
                        )
                    ),
                    db.tableColumns(table = FloatingButtonSettings.TABLE_NAME)
                )
                db.query(
                    "SELECT ${FloatingButtonSettings.COLUMN_ENABLED}, ${FloatingButtonSettings.COLUMN_TAP_ACTION}, " +
                        "${FloatingButtonSettings.COLUMN_SWIPE_UP_ACTION}, ${FloatingButtonSettings.COLUMN_CORNER}, " +
                        "${FloatingButtonSettings.COLUMN_VERTICAL_OFFSET_DP} FROM ${FloatingButtonSettings.TABLE_NAME} WHERE id = 0"
                ).use { cursor: Cursor ->
                    assertTrue(cursor.moveToFirst())
                    assertEquals(1, cursor.getInt(0))
                    assertEquals("search", cursor.getString(1))
                    assertEquals("app_list", cursor.getString(2))
                    assertTrue(cursor.isNull(3))
                    assertEquals(0, cursor.getInt(4))
                }
            }
        } finally {
            context.deleteDatabase("migration-57-58-test")
        }
    }

    @Test
    fun `opens a version 57 database with Room after adding the Floating button corner and vertical offset columns`() {
        assertOpensAfterMigration(version = 57)
    }

    @Test
    fun `opens a main database with Room after migrating it to the current version`() {
        assertOpensAfterMigration(version = SEARCH_ENTRIES_DATABASE_VERSION)
    }

    @Test
    fun `opens the oldest restorable database with Room after migrating it to the current version`() {
        assertOpensAfterMigration(version = MIGRATION_START_DATABASE_VERSION)
    }
}

/** Opens [name] at [version] with [createTables], runs [testBody] against it and removes it again. */
private fun withDatabase(
    name: String,
    version: Int,
    createTables: (SupportSQLiteDatabase) -> Unit,
    testBody: (SupportSQLiteDatabase) -> Unit
) {
    val context: Context = RuntimeEnvironment.getApplication()
    try {
        createVersionedDatabase(context = context, name = name, version = version, createTables = createTables, testBody = testBody)
    } finally {
        context.deleteDatabase(name)
    }
}

/** A Settings column a migration test creates, with its definition and stored value. */
private data class SettingsColumn(val name: String, val definition: String, val value: String)

/** An Appearance settings column a migration test creates, with its definition and stored value. */
private data class AppearanceSettingsColumn(val name: String, val definition: String, val value: String)

/**
 * Creates [name] at [version] from its exported Room schema, runs [insertRows] on it and closes it,
 * so Room can migrate and validate it when the test opens it.
 */
private fun createSchemaDatabase(name: String, version: Int, insertRows: (SupportSQLiteDatabase) -> Unit = {}) {
    createAppDatabaseFromSchema(
        context = RuntimeEnvironment.getApplication(),
        name = name,
        version = version,
        insertRows = insertRows
    )
}

/** Creates [version]'s schema, opens it with Room and asserts the migration kept its settings and chose no engine. */
private fun assertOpensAfterMigration(version: Int) {
    val inputContext: Context = RuntimeEnvironment.getApplication()
    val inputDatabaseName: String = "$ROOM_OPEN_DATABASE_NAME-$version"
    createSchemaDatabase(name = inputDatabaseName, version = version) { db ->
        db.execSQL("INSERT INTO ${Settings.TABLE_NAME} (id, icon_pack) VALUES (0, '$TEST_ICON_PACK_PACKAGE')")
    }
    val actualDatabase: AppDatabase = buildAppDatabase(context = inputContext, name = inputDatabaseName)
    try {
        val actualSettings: Triple<String?, String, String> = actualDatabase.openHelper.writableDatabase
            .query("SELECT icon_pack, ${Settings.COLUMN_SEARCH_ENGINE}, ${Settings.COLUMN_APP_LIST_ORDER} FROM ${Settings.TABLE_NAME}")
            .use { cursor ->
                cursor.moveToFirst()
                Triple(
                    cursor.getString(cursor.getColumnIndexOrThrow("icon_pack")),
                    cursor.getString(cursor.getColumnIndexOrThrow(Settings.COLUMN_SEARCH_ENGINE)),
                    cursor.getString(cursor.getColumnIndexOrThrow(Settings.COLUMN_APP_LIST_ORDER))
                )
            }
        assertEquals("Version $version kept its settings", TEST_ICON_PACK_PACKAGE, actualSettings.first)
        assertEquals("Version $version chose no engine", SearchEngine.None.name, actualSettings.second)
        assertEquals("Version $version chose Recently used", AppListOrder.DEFAULT.name, actualSettings.third)
    } finally {
        actualDatabase.close()
        inputContext.deleteDatabase(inputDatabaseName)
    }
}

/**
 * Runs [migration] on a settings row created at [version] and asserts it added [column], defaulting
 * to [expected], while keeping the other settings.
 */
private fun assertAddsBooleanSettingColumn(migration: Migration, version: Int, column: String, expected: Boolean) {
    withDatabase(
        name = "migration-$version-${version + 1}-test",
        version = version,
        createTables = { db: SupportSQLiteDatabase -> db.createSettingsRow(iconPack = TEST_ICON_PACK_PACKAGE, searchSuggestions = false) }
    ) { db ->
        migration.migrate(db)
        assertEquals(
            listOf("id", "icon_pack", Settings.COLUMN_SEARCH_SUGGESTIONS, column),
            db.columnNames(table = Settings.TABLE_NAME)
        )
        assertEquals(TableColumn(column, "INTEGER", true, false), db.tableColumns(table = Settings.TABLE_NAME).last())
        assertEquals(expected, db.booleanColumn(column))
        assertEquals(false, db.searchSuggestions())
        assertEquals(TEST_ICON_PACK_PACKAGE, db.iconPack())
    }
}

/** Creates a settings table with the columns each database version had and optionally inserts one row. */
private fun SupportSQLiteDatabase.createSettingsRow(
    iconPack: String,
    hidePrivateSpaceWhenLocked: Boolean? = null,
    scrubEdges: ScrubEdges? = null,
    railSide: RailSide? = null,
    openSearchOnSwipeUp: Boolean? = null,
    openSearchOnHomePress: Boolean? = null,
    searchSuggestions: Boolean? = null,
    searchCalculatorRow: Boolean? = null,
    searchWebRow: Boolean? = null,
    searchPlayStoreRow: Boolean? = null,
    searchAutoLaunch: Boolean? = null,
    searchBottomAnchoredResults: Boolean? = null,
    searchContacts: Boolean? = null,
    searchWebSuggestions: Boolean? = null,
    searchEngine: SearchEngine? = null,
    searchEngineTemplate: String? = null,
    insertRow: Boolean = true
) {
    val columns: List<SettingsColumn> = listOfNotNull(
        hidePrivateSpaceWhenLocked?.let { value ->
            SettingsColumn(Settings.COLUMN_HIDE_PRIVATE_SPACE_WHEN_LOCKED, "INTEGER NOT NULL DEFAULT 0", value.toSql())
        },
        scrubEdges?.let { value ->
            SettingsColumn(Settings.COLUMN_SCRUB_EDGES, "TEXT NOT NULL DEFAULT '${ScrubEdges.DEFAULT.name}'", "'${value.name}'")
        },
        railSide?.let { value ->
            SettingsColumn(Settings.COLUMN_RAIL_SIDE, "TEXT NOT NULL DEFAULT '${RailSide.DEFAULT.name}'", "'${value.name}'")
        },
        openSearchOnSwipeUp?.let { value ->
            SettingsColumn(Settings.COLUMN_OPEN_SEARCH_ON_SWIPE_UP, "INTEGER NOT NULL DEFAULT 1", value.toSql())
        },
        openSearchOnHomePress?.let { value ->
            SettingsColumn(Settings.COLUMN_OPEN_SEARCH_ON_HOME_PRESS, "INTEGER NOT NULL DEFAULT 0", value.toSql())
        },
        searchSuggestions?.let { value ->
            SettingsColumn(Settings.COLUMN_SEARCH_SUGGESTIONS, "INTEGER NOT NULL DEFAULT 1", value.toSql())
        },
        searchCalculatorRow?.let { value ->
            SettingsColumn(Settings.COLUMN_SEARCH_CALCULATOR_ROW, "INTEGER NOT NULL DEFAULT 1", value.toSql())
        },
        searchWebRow?.let { value ->
            SettingsColumn(Settings.COLUMN_SEARCH_WEB_ROW, "INTEGER NOT NULL DEFAULT 1", value.toSql())
        },
        searchPlayStoreRow?.let { value ->
            SettingsColumn(Settings.COLUMN_SEARCH_PLAY_STORE_ROW, "INTEGER NOT NULL DEFAULT 0", value.toSql())
        },
        searchEngine?.let { value ->
            SettingsColumn(Settings.COLUMN_SEARCH_ENGINE, "TEXT NOT NULL DEFAULT '${SearchEngine.None.name}'", "'${value.name}'")
        },
        searchEngineTemplate?.let { value ->
            SettingsColumn(Settings.COLUMN_SEARCH_ENGINE_TEMPLATE, "TEXT", "'$value'")
        },
        searchAutoLaunch?.let { value ->
            SettingsColumn(Settings.COLUMN_SEARCH_AUTO_LAUNCH, "INTEGER NOT NULL DEFAULT 0", value.toSql())
        },
        searchBottomAnchoredResults?.let { value ->
            SettingsColumn(Settings.COLUMN_SEARCH_BOTTOM_ANCHORED_RESULTS, "INTEGER NOT NULL DEFAULT 0", value.toSql())
        },
        searchContacts?.let { value ->
            SettingsColumn(Settings.COLUMN_SEARCH_CONTACTS, "INTEGER NOT NULL DEFAULT 0", value.toSql())
        },
        searchWebSuggestions?.let { value ->
            SettingsColumn(Settings.COLUMN_SEARCH_WEB_SUGGESTIONS, "INTEGER NOT NULL DEFAULT 0", value.toSql())
        }
    )
    val definitions: String = columns.joinToString(separator = "") { column -> ", ${column.name} ${column.definition}" }
    val columnNames: String = columns.joinToString(separator = "") { column -> ", ${column.name}" }
    val values: String = columns.joinToString(separator = "") { column -> ", ${column.value}" }
    execSQL("CREATE TABLE ${Settings.TABLE_NAME} (id INTEGER NOT NULL, icon_pack TEXT$definitions, PRIMARY KEY(id))")
    if (insertRow) {
        execSQL("INSERT INTO ${Settings.TABLE_NAME} (id, icon_pack$columnNames) VALUES (0, '$iconPack'$values)")
    }
}

private fun Boolean.toSql(): String = if (this) "1" else "0"

/** Creates the Appearance settings table from [columns], with the columns each database version had, and inserts one row. */
private fun SupportSQLiteDatabase.createAppearanceSettingsRow(vararg columns: AppearanceSettingsColumn) {
    val definitions: String = columns.joinToString(separator = "") { column -> ", ${column.name} ${column.definition}" }
    val columnNames: String = columns.joinToString(separator = "") { column -> ", ${column.name}" }
    val values: String = columns.joinToString(separator = "") { column -> ", ${column.value}" }
    execSQL("CREATE TABLE ${AppearanceSettings.TABLE_NAME} (id INTEGER NOT NULL$definitions, PRIMARY KEY(id))")
    execSQL("INSERT INTO ${AppearanceSettings.TABLE_NAME} (id$columnNames) VALUES (0$values)")
}

/** The Appearance settings columns versions 40 and 41 share, filled with the migration-test values. */
private fun appearanceSettingsColumnsBeforeFont(): List<AppearanceSettingsColumn> = listOf(
    AppearanceSettingsColumn(
        name = AppearanceSettings.COLUMN_THEME_MODE,
        definition = "TEXT NOT NULL DEFAULT '${ThemeMode.DEFAULT_NAME}'",
        value = "'${ThemeMode.LIGHT.name}'"
    ),
    AppearanceSettingsColumn(
        name = AppearanceSettings.COLUMN_TEXT_COLOR,
        definition = "TEXT NOT NULL DEFAULT '${TextColor.DEFAULT_NAME}'",
        value = "'${TextColor.WHITE.name}'"
    ),
    AppearanceSettingsColumn(
        name = AppearanceSettings.COLUMN_TEXT_SIZE,
        definition = "INTEGER NOT NULL DEFAULT 100",
        value = "115"
    ),
    AppearanceSettingsColumn(
        name = AppearanceSettings.COLUMN_ACCENT_COLOR,
        definition = "INTEGER",
        value = "${TEST_ACCENT_COLOR.argb}"
    )
)

/** The Appearance settings columns versions 41 and 42 share, filled with the migration-test values. */
private fun appearanceSettingsColumnsBeforeTwoFont(): List<AppearanceSettingsColumn> =
    appearanceSettingsColumnsBeforeFont() + AppearanceSettingsColumn(
        name = AppearanceSettings.COLUMN_FONT_ID,
        definition = "TEXT NOT NULL DEFAULT 'SYSTEM'",
        value = "'SPACE_GROTESK'"
    )

/** Creates the Appearance settings table as version 41 stores it, with a Font row the Two-font migration keeps. */
private fun SupportSQLiteDatabase.createVersion41AppearanceSettingsRow() {
    createAppearanceSettingsRow(*appearanceSettingsColumnsBeforeTwoFont().toTypedArray())
}

/** The Appearance settings columns versions 42 and 43 share, filled with the migration-test values. */
private fun appearanceSettingsColumnsBeforeIconSize(): List<AppearanceSettingsColumn> = appearanceSettingsColumnsBeforeTwoFont() + listOf(
    AppearanceSettingsColumn(
        name = AppearanceSettings.COLUMN_TWO_FONT_MODE,
        definition = "INTEGER NOT NULL DEFAULT 0",
        value = "1"
    ),
    AppearanceSettingsColumn(
        name = AppearanceSettings.COLUMN_DECORATIVE_FONT_ID,
        definition = "TEXT",
        value = "'FRAUNCES'"
    )
)

/** Creates the Appearance settings table as version 42 stores it, with the settings the Icon size migration keeps. */
private fun SupportSQLiteDatabase.createVersion42AppearanceSettingsRow() {
    createAppearanceSettingsRow(*appearanceSettingsColumnsBeforeIconSize().toTypedArray())
}

/** Creates the Appearance settings table as version 43 stores it, with the Icon size the Hide status bar migration keeps. */
private fun SupportSQLiteDatabase.createVersion43AppearanceSettingsRow() {
    createAppearanceSettingsRow(*appearanceSettingsColumnsBeforeHideStatusBar().toTypedArray())
}

/** The Appearance settings columns version 43 stores, filled with the migration-test values. */
private fun appearanceSettingsColumnsBeforeHideStatusBar(): List<AppearanceSettingsColumn> =
    appearanceSettingsColumnsBeforeIconSize() + AppearanceSettingsColumn(
        name = AppearanceSettings.COLUMN_ICON_SIZE,
        definition = "TEXT NOT NULL DEFAULT '${IconSize.DEFAULT_NAME}'",
        value = "'${IconSize.LARGE.name}'"
    )

/** Creates the Appearance settings table as version 44 stores it, with the Hide status bar setting the Dim level migration keeps. */
private fun SupportSQLiteDatabase.createVersion44AppearanceSettingsRow() {
    createAppearanceSettingsRow(*appearanceSettingsColumnsBeforeDimLevel().toTypedArray())
}

/** The Appearance settings columns version 44 stores, filled with the migration-test values. */
private fun appearanceSettingsColumnsBeforeDimLevel(): List<AppearanceSettingsColumn> =
    appearanceSettingsColumnsBeforeHideStatusBar() + AppearanceSettingsColumn(
        name = AppearanceSettings.COLUMN_HIDE_STATUS_BAR,
        definition = "INTEGER NOT NULL DEFAULT 0",
        value = "1"
    )

/**
 * Asserts the Appearance settings an Appearance migration keeps: the Theme mode and Accent
 * colour, plus each other setting whose expected value a test supplies.
 */
private fun assertAppearanceSettingsKept(
    db: SupportSQLiteDatabase,
    expectedTextColor: String? = null,
    expectedTextSize: Int? = null,
    expectedFontId: String? = null,
    expectedTwoFontMode: Boolean? = null,
    expectedDecorativeFontId: String? = null,
    expectedIconSize: String? = null,
    expectedHideStatusBar: Boolean? = null
) {
    assertEquals("LIGHT", db.themeMode())
    assertEquals(TEST_ACCENT_COLOR.argb, db.accentColor())
    expectedTextColor?.let { expected -> assertEquals(expected, db.textColor()) }
    expectedTextSize?.let { expected -> assertEquals(expected, db.textSize()) }
    expectedFontId?.let { expected -> assertEquals(expected, db.fontId()) }
    expectedTwoFontMode?.let { expected -> assertEquals(expected, db.twoFontMode()) }
    expectedDecorativeFontId?.let { expected -> assertEquals(expected, db.decorativeFontId()) }
    expectedIconSize?.let { expected -> assertEquals(expected, db.iconSize()) }
    expectedHideStatusBar?.let { expected -> assertEquals(expected, db.hideStatusBar()) }
}

/** A table column a migration test reads, with the shape SQLite reports for it. */
private data class TableColumn(val name: String, val type: String, val isNotNull: Boolean, val isPrimaryKey: Boolean)

private fun SupportSQLiteDatabase.tableColumns(table: String): List<TableColumn> = query("PRAGMA table_info($table)").use { cursor ->
    cursor.moveToFirst()
    buildList {
        while (!cursor.isAfterLast) {
            add(
                TableColumn(
                    name = cursor.getString(cursor.getColumnIndexOrThrow("name")),
                    type = cursor.getString(cursor.getColumnIndexOrThrow("type")),
                    isNotNull = cursor.getInt(cursor.getColumnIndexOrThrow("notnull")) != 0,
                    isPrimaryKey = cursor.getInt(cursor.getColumnIndexOrThrow("pk")) != 0
                )
            )
            cursor.moveToNext()
        }
    }
}

private fun SupportSQLiteDatabase.columnNames(table: String): List<String> = tableColumns(table = table).map { column -> column.name }

private fun SupportSQLiteDatabase.tableColumn(table: String, name: String): TableColumn =
    tableColumns(table = table).single { column -> column.name == name }

private fun SupportSQLiteDatabase.favoriteKeys(): List<String> = keys(table = FavoriteRecord.TABLE_NAME, orderBy = "position")

private fun SupportSQLiteDatabase.keys(table: String, orderBy: String? = null): List<String> {
    val orderClause: String = orderBy?.let { column -> " ORDER BY $column" }.orEmpty()
    return query("SELECT key FROM $table$orderClause").use { cursor ->
        cursor.moveToFirst()
        buildList {
            while (!cursor.isAfterLast) {
                add(cursor.getString(cursor.getColumnIndexOrThrow("key")))
                cursor.moveToNext()
            }
        }
    }
}

private fun SupportSQLiteDatabase.folderIds(): List<Long> = query("SELECT id FROM ${FolderRecord.TABLE_NAME} ORDER BY id").use { cursor ->
    cursor.moveToFirst()
    buildList {
        while (!cursor.isAfterLast) {
            add(cursor.getLong(cursor.getColumnIndexOrThrow("id")))
            cursor.moveToNext()
        }
    }
}

private fun SupportSQLiteDatabase.booleanColumn(columnName: String, table: String = Settings.TABLE_NAME): Boolean =
    nullableBooleanColumn(columnName = columnName, table = table) == true

private fun SupportSQLiteDatabase.nullableBooleanColumn(columnName: String, table: String = Settings.TABLE_NAME): Boolean? =
    query("SELECT $columnName FROM $table").use { cursor ->
        cursor.moveToFirst()
        if (cursor.isNull(0)) null else cursor.getInt(0) != 0
    }

private fun SupportSQLiteDatabase.appWidgetId(id: Long): Int? =
    query("SELECT app_widget_id FROM ${WidgetRecord.TABLE_NAME} WHERE id = $id").use { cursor ->
        cursor.moveToFirst()
        if (cursor.isNull(0)) null else cursor.getInt(0)
    }

private fun SupportSQLiteDatabase.pendingAppWidgetId(): Int =
    query("SELECT app_widget_id FROM ${PendingAppWidgetRecord.TABLE_NAME}").use { cursor ->
        cursor.moveToFirst()
        cursor.getInt(0)
    }

private fun SupportSQLiteDatabase.hidePrivateSpaceWhenLocked(): Boolean = booleanColumn(Settings.COLUMN_HIDE_PRIVATE_SPACE_WHEN_LOCKED)

private fun SupportSQLiteDatabase.scrubEdges(): String =
    query("SELECT ${Settings.COLUMN_SCRUB_EDGES} FROM ${Settings.TABLE_NAME}").use { cursor ->
        cursor.moveToFirst()
        cursor.getString(cursor.getColumnIndexOrThrow(Settings.COLUMN_SCRUB_EDGES))
    }

private fun SupportSQLiteDatabase.railSide(): String =
    query("SELECT ${Settings.COLUMN_RAIL_SIDE} FROM ${Settings.TABLE_NAME}").use { cursor ->
        cursor.moveToFirst()
        cursor.getString(cursor.getColumnIndexOrThrow(Settings.COLUMN_RAIL_SIDE))
    }

private fun <T> SupportSQLiteDatabase.appearanceColumnValue(column: String, read: Cursor.() -> T): T =
    query("SELECT $column FROM ${AppearanceSettings.TABLE_NAME}").use { cursor ->
        cursor.moveToFirst()
        cursor.read()
    }

private fun SupportSQLiteDatabase.themeMode(): String =
    appearanceColumnValue(column = AppearanceSettings.COLUMN_THEME_MODE) { getString(0) }

private fun SupportSQLiteDatabase.textColor(): String =
    appearanceColumnValue(column = AppearanceSettings.COLUMN_TEXT_COLOR) { getString(0) }

private fun SupportSQLiteDatabase.textSize(): Int = appearanceColumnValue(column = AppearanceSettings.COLUMN_TEXT_SIZE) { getInt(0) }

private fun SupportSQLiteDatabase.iconSize(): String = appearanceColumnValue(column = AppearanceSettings.COLUMN_ICON_SIZE) { getString(0) }

private fun SupportSQLiteDatabase.hideStatusBar(): Boolean =
    appearanceColumnValue(column = AppearanceSettings.COLUMN_HIDE_STATUS_BAR) { getInt(0) != 0 }

private fun SupportSQLiteDatabase.dimLevel(): Int = appearanceColumnValue(column = AppearanceSettings.COLUMN_DIM_LEVEL) { getInt(0) }

private fun SupportSQLiteDatabase.fontId(): String = appearanceColumnValue(column = AppearanceSettings.COLUMN_FONT_ID) { getString(0) }

private fun SupportSQLiteDatabase.twoFontMode(): Boolean =
    appearanceColumnValue(column = AppearanceSettings.COLUMN_TWO_FONT_MODE) { getInt(0) != 0 }

private fun SupportSQLiteDatabase.decorativeFontId(): String? =
    appearanceColumnValue(column = AppearanceSettings.COLUMN_DECORATIVE_FONT_ID) { getString(0) }

private fun SupportSQLiteDatabase.accentColor(): Int? =
    query("SELECT ${AppearanceSettings.COLUMN_ACCENT_COLOR} FROM ${AppearanceSettings.TABLE_NAME}").use { cursor ->
        cursor.moveToFirst()
        if (cursor.isNull(0)) null else cursor.getInt(0)
    }

private fun SupportSQLiteDatabase.appListOrder(): String =
    query("SELECT ${Settings.COLUMN_APP_LIST_ORDER} FROM ${Settings.TABLE_NAME}").use { cursor ->
        cursor.moveToFirst()
        cursor.getString(cursor.getColumnIndexOrThrow(Settings.COLUMN_APP_LIST_ORDER))
    }

private fun SupportSQLiteDatabase.rankFoldersByUse(): Boolean = booleanColumn(Settings.COLUMN_RANK_FOLDERS_BY_USE)

private fun SupportSQLiteDatabase.openSearchOnSwipeUp(): Boolean = booleanColumn(Settings.COLUMN_OPEN_SEARCH_ON_SWIPE_UP)

private fun SupportSQLiteDatabase.openSearchOnHomePress(): Boolean = booleanColumn(Settings.COLUMN_OPEN_SEARCH_ON_HOME_PRESS)

private fun SupportSQLiteDatabase.searchSuggestions(): Boolean = booleanColumn(Settings.COLUMN_SEARCH_SUGGESTIONS)

private fun SupportSQLiteDatabase.searchAutoLaunch(): Boolean = booleanColumn(Settings.COLUMN_SEARCH_AUTO_LAUNCH)

private fun SupportSQLiteDatabase.searchBottomAnchoredResults(): Boolean = booleanColumn(Settings.COLUMN_SEARCH_BOTTOM_ANCHORED_RESULTS)

private fun SupportSQLiteDatabase.searchCalculatorRow(): Boolean = booleanColumn(Settings.COLUMN_SEARCH_CALCULATOR_ROW)

private fun SupportSQLiteDatabase.searchWebRow(): Boolean = booleanColumn(Settings.COLUMN_SEARCH_WEB_ROW)

private fun SupportSQLiteDatabase.searchPlayStoreRow(): Boolean = booleanColumn(Settings.COLUMN_SEARCH_PLAY_STORE_ROW)

private fun SupportSQLiteDatabase.searchContacts(): Boolean = booleanColumn(Settings.COLUMN_SEARCH_CONTACTS)

private fun SupportSQLiteDatabase.searchWebSuggestions(): Boolean = booleanColumn(Settings.COLUMN_SEARCH_WEB_SUGGESTIONS)

private fun SupportSQLiteDatabase.searchShowHiddenApps(): Boolean = booleanColumn(Settings.COLUMN_SEARCH_SHOW_HIDDEN_APPS)

private fun SupportSQLiteDatabase.expandNotificationsOnSwipeDown(): Boolean =
    booleanColumn(Settings.COLUMN_EXPAND_NOTIFICATIONS_ON_SWIPE_DOWN)

private fun SupportSQLiteDatabase.searchEngine(): String =
    query("SELECT ${Settings.COLUMN_SEARCH_ENGINE} FROM ${Settings.TABLE_NAME}").use { cursor ->
        cursor.moveToFirst()
        cursor.getString(cursor.getColumnIndexOrThrow(Settings.COLUMN_SEARCH_ENGINE))
    }

private fun SupportSQLiteDatabase.searchEngineTemplate(): String? =
    query("SELECT ${Settings.COLUMN_SEARCH_ENGINE_TEMPLATE} FROM ${Settings.TABLE_NAME}").use { cursor ->
        cursor.moveToFirst()
        cursor.getString(cursor.getColumnIndexOrThrow(Settings.COLUMN_SEARCH_ENGINE_TEMPLATE))
    }

private fun SupportSQLiteDatabase.iconShape(): String =
    query("SELECT ${Settings.COLUMN_ICON_SHAPE} FROM ${Settings.TABLE_NAME}").use { cursor ->
        cursor.moveToFirst()
        cursor.getString(cursor.getColumnIndexOrThrow(Settings.COLUMN_ICON_SHAPE))
    }

private fun SupportSQLiteDatabase.iconStyle(): String =
    query("SELECT ${Settings.COLUMN_ICON_STYLE} FROM ${Settings.TABLE_NAME}").use { cursor ->
        cursor.moveToFirst()
        cursor.getString(cursor.getColumnIndexOrThrow(Settings.COLUMN_ICON_STYLE))
    }

private fun SupportSQLiteDatabase.dotColor(): String =
    query("SELECT ${Settings.COLUMN_DOT_COLOR} FROM ${Settings.TABLE_NAME}").use { cursor ->
        cursor.moveToFirst()
        cursor.getString(cursor.getColumnIndexOrThrow(Settings.COLUMN_DOT_COLOR))
    }

private fun SupportSQLiteDatabase.iconPack(): String? = query("SELECT icon_pack FROM ${Settings.TABLE_NAME}").use { cursor ->
    cursor.moveToFirst()
    cursor.getString(cursor.getColumnIndexOrThrow("icon_pack"))
}

private fun SupportSQLiteDatabase.launchableCustomizationName(): String? =
    query("SELECT name FROM ${LaunchableCustomization.TABLE_NAME}").use { cursor ->
        cursor.moveToFirst()
        cursor.getString(cursor.getColumnIndexOrThrow("name"))
    }

private fun SupportSQLiteDatabase.launchableCustomizationIcon(): String? =
    query("SELECT icon FROM ${LaunchableCustomization.TABLE_NAME}").use { cursor ->
        cursor.moveToFirst()
        cursor.getString(cursor.getColumnIndexOrThrow("icon"))
    }

private fun SupportSQLiteDatabase.launchableCustomizationHidden(): Boolean =
    booleanColumn(columnName = LaunchableCustomization.COLUMN_HIDDEN, table = LaunchableCustomization.TABLE_NAME)

/** Creates the settings and Launchable customization tables as version 51 stores them, with one settings row unless [insertSettingsRow] is false. */
private fun SupportSQLiteDatabase.createPerPackCustomIconTables(
    iconPack: String? = TEST_ICON_PACK_PACKAGE,
    insertSettingsRow: Boolean = true
) {
    execSQL("CREATE TABLE ${Settings.TABLE_NAME} (id INTEGER NOT NULL, icon_pack TEXT, PRIMARY KEY(id))")
    if (insertSettingsRow) {
        val iconPackValue: String = iconPack?.let { pack -> "'$pack'" } ?: "NULL"
        execSQL("INSERT INTO ${Settings.TABLE_NAME} (id, icon_pack) VALUES (0, $iconPackValue)")
    }
    execSQL(
        "CREATE TABLE ${LaunchableCustomization.TABLE_NAME} " +
            "(key TEXT NOT NULL, name TEXT, icon TEXT, ${LaunchableCustomization.COLUMN_HIDDEN} INTEGER NOT NULL DEFAULT 0, PRIMARY KEY(key))"
    )
}

private fun SupportSQLiteDatabase.packCustomIconKeysAndPacks(): List<Pair<String, String>> = query(
    "SELECT key, ${LaunchablePackCustomIconRecord.COLUMN_ICON_PACK} FROM ${LaunchablePackCustomIconRecord.TABLE_NAME} ORDER BY key"
).use { cursor ->
    cursor.moveToFirst()
    buildList {
        while (!cursor.isAfterLast) {
            add(cursor.getString(0) to cursor.getString(1))
            cursor.moveToNext()
        }
    }
}

private fun SupportSQLiteDatabase.columnValueForKey(table: String, column: String, key: String): String? = query(
    "SELECT $column FROM $table WHERE key = '$key'"
).use { cursor ->
    if (!cursor.moveToFirst()) null else cursor.getString(0)
}

private fun SupportSQLiteDatabase.rowExistsForKey(table: String, key: String): Boolean = query(
    "SELECT COUNT(*) FROM $table WHERE key = '$key'"
).use { cursor ->
    cursor.moveToFirst()
    cursor.getInt(0) > 0
}
