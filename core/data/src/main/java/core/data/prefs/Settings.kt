package core.data.prefs

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.PrimaryKey
import core.data.icons.model.DotColor
import core.data.icons.model.IconShape
import core.data.icons.model.IconStyle
import core.data.room.BooleanColumnDefault

@Entity(tableName = Settings.TABLE_NAME)
data class Settings(
    @PrimaryKey val id: Int = 0,
    @ColumnInfo(name = Settings.COLUMN_ICON_PACK) val iconPack: String? = null,
    @ColumnInfo(name = Settings.COLUMN_ICON_SHAPE, defaultValue = IconShape.DEFAULT_NAME)
    val iconShape: IconShape = IconShape.DEFAULT,
    @ColumnInfo(name = Settings.COLUMN_RESHAPE_OLD_ICONS, defaultValue = BooleanColumnDefault.TRUE)
    val reshapeOldIcons: Boolean = true,
    @ColumnInfo(name = Settings.COLUMN_ICON_STYLE, defaultValue = IconStyle.DEFAULT_NAME)
    val iconStyle: IconStyle = IconStyle.DEFAULT,
    @ColumnInfo(name = Settings.COLUMN_DOT_COLOR, defaultValue = DotColor.DEFAULT_NAME)
    val dotColor: DotColor = DotColor.DEFAULT,
    @ColumnInfo(name = Settings.COLUMN_AUTO_FILL, defaultValue = BooleanColumnDefault.FALSE)
    val autoFill: Boolean = false,
    @ColumnInfo(name = Settings.COLUMN_HIDE_PRIVATE_SPACE_WHEN_LOCKED, defaultValue = BooleanColumnDefault.FALSE)
    val hidePrivateSpaceWhenLocked: Boolean = false,
    @ColumnInfo(name = Settings.COLUMN_SCRUB_EDGES, defaultValue = "BOTH")
    val scrubEdges: ScrubEdges = ScrubEdges.DEFAULT,
    @ColumnInfo(name = Settings.COLUMN_RAIL_SIDE, defaultValue = "END")
    val railSide: RailSide = RailSide.DEFAULT,
    @ColumnInfo(name = Settings.COLUMN_OPEN_SEARCH_ON_SWIPE_UP, defaultValue = BooleanColumnDefault.TRUE)
    val openSearchOnSwipeUp: Boolean = true,
    @ColumnInfo(name = Settings.COLUMN_OPEN_SEARCH_ON_HOME_PRESS, defaultValue = BooleanColumnDefault.FALSE)
    val openSearchOnHomePress: Boolean = false,
    @ColumnInfo(name = Settings.COLUMN_SEARCH_SUGGESTIONS, defaultValue = BooleanColumnDefault.TRUE)
    val searchSuggestions: Boolean = true,
    @ColumnInfo(name = Settings.COLUMN_SEARCH_AUTO_LAUNCH, defaultValue = BooleanColumnDefault.FALSE)
    val searchAutoLaunch: Boolean = false,
    @ColumnInfo(name = Settings.COLUMN_SEARCH_BOTTOM_ANCHORED_RESULTS, defaultValue = BooleanColumnDefault.FALSE)
    val searchBottomAnchoredResults: Boolean = false,
    @ColumnInfo(name = Settings.COLUMN_SEARCH_CALCULATOR_ROW, defaultValue = BooleanColumnDefault.TRUE)
    val searchCalculatorRow: Boolean = true,
    @ColumnInfo(name = Settings.COLUMN_SEARCH_WEB_ROW, defaultValue = BooleanColumnDefault.TRUE)
    val searchWebRow: Boolean = true,
    @ColumnInfo(name = Settings.COLUMN_SEARCH_PLAY_STORE_ROW, defaultValue = BooleanColumnDefault.FALSE)
    val searchPlayStoreRow: Boolean = false,
    @ColumnInfo(name = Settings.COLUMN_SEARCH_WEB_SUGGESTIONS, defaultValue = BooleanColumnDefault.FALSE)
    val searchWebSuggestions: Boolean = false,
    @ColumnInfo(name = Settings.COLUMN_SEARCH_CONTACTS, defaultValue = BooleanColumnDefault.FALSE)
    val searchContacts: Boolean = false,
    @ColumnInfo(name = Settings.COLUMN_SEARCH_SHOW_HIDDEN_APPS, defaultValue = BooleanColumnDefault.TRUE)
    val searchShowHiddenApps: Boolean = true,
    @ColumnInfo(name = Settings.COLUMN_SEARCH_ENGINE, defaultValue = "None")
    val searchEngine: SearchEngine = SearchEngine.None,
    @ColumnInfo(name = Settings.COLUMN_SEARCH_ENGINE_TEMPLATE)
    val searchEngineTemplate: String? = null,
    @ColumnInfo(name = Settings.COLUMN_EXPAND_NOTIFICATIONS_ON_SWIPE_DOWN, defaultValue = BooleanColumnDefault.TRUE)
    val expandNotificationsOnSwipeDown: Boolean = true,
    @ColumnInfo(name = Settings.COLUMN_APP_LIST_ORDER, defaultValue = "RECENTLY_USED")
    val appListOrder: AppListOrder = AppListOrder.DEFAULT,
    @ColumnInfo(name = Settings.COLUMN_RANK_FOLDERS_BY_USE, defaultValue = BooleanColumnDefault.TRUE)
    val rankFoldersByUse: Boolean = true,
    @ColumnInfo(name = Settings.COLUMN_SHOW_RECENTLY_INSTALLED, defaultValue = BooleanColumnDefault.FALSE)
    val showRecentlyInstalled: Boolean = false,
    @ColumnInfo(name = Settings.COLUMN_RAIL_HAPTICS, defaultValue = BooleanColumnDefault.TRUE)
    val railHaptics: Boolean = true,
    @ColumnInfo(name = Settings.COLUMN_SHOW_RAIL, defaultValue = BooleanColumnDefault.TRUE)
    val showRail: Boolean = true,
    @ColumnInfo(name = Settings.COLUMN_SUGGEST_OFTEN_USED_APPS, defaultValue = BooleanColumnDefault.TRUE)
    val suggestOftenUsedApps: Boolean = true,
    /** Null keeps the smallest-screen-width default until the user chooses. */
    @ColumnInfo(name = Settings.COLUMN_ROTATE_HOME)
    val rotateHome: Boolean? = null,
    @ColumnInfo(name = Settings.COLUMN_DEFAULT_LAUNCHER_PROMPT_ENABLED, defaultValue = BooleanColumnDefault.TRUE)
    val defaultLauncherPromptEnabled: Boolean = true,
    @ColumnInfo(name = Settings.COLUMN_ONBOARDING_COMPLETED, defaultValue = BooleanColumnDefault.FALSE)
    val onboardingCompleted: Boolean = false,
    @ColumnInfo(name = Settings.COLUMN_HOME_NOTIFICATIONS_ENABLED, defaultValue = BooleanColumnDefault.TRUE)
    val homeNotificationsEnabled: Boolean = true,
    @ColumnInfo(name = Settings.COLUMN_SHOW_NOTIFICATIONS_IN_APP_LIST, defaultValue = BooleanColumnDefault.FALSE)
    val showNotificationsInAppList: Boolean = false,
    @ColumnInfo(name = Settings.COLUMN_DOUBLE_TAP_TO_SLEEP, defaultValue = BooleanColumnDefault.FALSE)
    val doubleTapToSleep: Boolean = false
) {
    companion object {
        const val TABLE_NAME: String = "settings"
        const val COLUMN_ICON_PACK: String = "icon_pack"
        const val COLUMN_ICON_SHAPE: String = "icon_shape"
        const val COLUMN_RESHAPE_OLD_ICONS: String = "reshape_old_icons"
        const val COLUMN_ICON_STYLE: String = "icon_style"
        const val COLUMN_DOT_COLOR: String = "dot_color"
        const val COLUMN_AUTO_FILL: String = "auto_fill"
        const val COLUMN_HIDE_PRIVATE_SPACE_WHEN_LOCKED: String = "hide_private_space_when_locked"
        const val COLUMN_SCRUB_EDGES: String = "scrub_edges"
        const val COLUMN_RAIL_SIDE: String = "rail_side"
        const val COLUMN_OPEN_SEARCH_ON_SWIPE_UP: String = "open_search_on_swipe_up"
        const val COLUMN_OPEN_SEARCH_ON_HOME_PRESS: String = "open_search_on_home_press"
        const val COLUMN_SEARCH_SUGGESTIONS: String = "search_suggestions"
        const val COLUMN_SEARCH_AUTO_LAUNCH: String = "search_auto_launch"
        const val COLUMN_SEARCH_BOTTOM_ANCHORED_RESULTS: String = "search_bottom_anchored_results"
        const val COLUMN_SEARCH_CALCULATOR_ROW: String = "search_calculator_row"
        const val COLUMN_SEARCH_WEB_ROW: String = "search_web_row"
        const val COLUMN_SEARCH_PLAY_STORE_ROW: String = "search_play_store_row"
        const val COLUMN_SEARCH_WEB_SUGGESTIONS: String = "search_web_suggestions"
        const val COLUMN_SEARCH_CONTACTS: String = "search_contacts"
        const val COLUMN_SEARCH_SHOW_HIDDEN_APPS: String = "search_show_hidden_apps"
        const val COLUMN_SEARCH_ENGINE: String = "search_engine"
        const val COLUMN_SEARCH_ENGINE_TEMPLATE: String = "search_engine_template"
        const val COLUMN_EXPAND_NOTIFICATIONS_ON_SWIPE_DOWN: String = "expand_notifications_on_swipe_down"
        const val COLUMN_APP_LIST_ORDER: String = "app_list_order"
        const val COLUMN_RANK_FOLDERS_BY_USE: String = "rank_folders_by_use"
        const val COLUMN_SHOW_RECENTLY_INSTALLED: String = "show_recently_installed"
        const val COLUMN_RAIL_HAPTICS: String = "rail_haptics"
        const val COLUMN_SHOW_RAIL: String = "show_rail"
        const val COLUMN_SUGGEST_OFTEN_USED_APPS: String = "suggest_often_used_apps"
        const val COLUMN_ROTATE_HOME: String = "rotate_home"
        const val COLUMN_DEFAULT_LAUNCHER_PROMPT_ENABLED: String = "default_launcher_prompt_enabled"
        const val COLUMN_ONBOARDING_COMPLETED: String = "onboarding_completed"
        const val COLUMN_HOME_NOTIFICATIONS_ENABLED: String = "home_notifications_enabled"
        const val COLUMN_SHOW_NOTIFICATIONS_IN_APP_LIST: String = "show_notifications_in_app_list"
        const val COLUMN_DOUBLE_TAP_TO_SLEEP: String = "double_tap_to_sleep"
    }
}
