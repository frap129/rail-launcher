package core.data.room

import androidx.room.Database
import androidx.room.RoomDatabase
import androidx.room.TypeConverters
import core.data.appearance.AppearanceSettings
import core.data.favorites.FavoriteRecord
import core.data.folders.FolderRecord
import core.data.icons.model.Icon
import core.data.icons.model.IconPack
import core.data.launches.LaunchCountRecord
import core.data.popups.PopupHiddenShortcut
import core.data.popups.PopupItemRecord
import core.data.popups.PopupSettingsRecord
import core.data.prefs.EventSettings
import core.data.prefs.FloatingButtonSettings
import core.data.prefs.HeaderSettings
import core.data.prefs.LaunchableCustomization
import core.data.prefs.LaunchablePackCustomIconRecord
import core.data.prefs.Settings
import core.data.room.dao.AppearanceSettingsDao
import core.data.room.dao.CustomIconPackDao
import core.data.room.dao.EventSettingsDao
import core.data.room.dao.FavoriteDao
import core.data.room.dao.FloatingButtonSettingsDao
import core.data.room.dao.FolderDao
import core.data.room.dao.HeaderSettingsDao
import core.data.room.dao.LaunchCountDao
import core.data.room.dao.LaunchableCustomizationDao
import core.data.room.dao.LaunchablePackCustomIconDao
import core.data.room.dao.MediaPlayerSettingsDao
import core.data.room.dao.PackIconDao
import core.data.room.dao.PendingAppWidgetDao
import core.data.room.dao.PopupDao
import core.data.room.dao.SearchHistoryDao
import core.data.room.dao.SettingsDao
import core.data.room.dao.ShortcutPlaceholderMarkDao
import core.data.room.dao.StandaloneShortcutDao
import core.data.room.dao.StoppedSuggestionDao
import core.data.room.dao.ThemeDao
import core.data.room.dao.WidgetAreaDao
import core.data.room.dao.WidgetAreaSettingsDao
import core.data.search.SearchHistoryRecord
import core.data.search.StoppedSuggestionRecord
import core.data.shortcuts.ShortcutPlaceholderMark
import core.data.shortcuts.StandaloneShortcutRecord
import core.data.themes.ThemeRecord
import core.data.widgets.MediaPlayerSettings
import core.data.widgets.PendingAppWidgetRecord
import core.data.widgets.WidgetAreaSettingsRecord
import core.data.widgets.WidgetPlaceRecord
import core.data.widgets.WidgetRecord

/** The AppDatabase schema version this Rail build uses, which a Backup file's schema is checked against. */
const val APP_DATABASE_SCHEMA_VERSION: Int = 58

@Database(
    entities = [
        IconPack.CustomIconPack::class,
        Icon.PackIcon::class,
        LaunchableCustomization::class,
        LaunchablePackCustomIconRecord::class,
        Settings::class,
        AppearanceSettings::class,
        HeaderSettings::class,
        FloatingButtonSettings::class,
        EventSettings::class,
        FavoriteRecord::class,
        WidgetPlaceRecord::class,
        WidgetRecord::class,
        WidgetAreaSettingsRecord::class,
        MediaPlayerSettings::class,
        PendingAppWidgetRecord::class,
        PopupHiddenShortcut::class,
        PopupItemRecord::class,
        PopupSettingsRecord::class,
        FolderRecord::class,
        StandaloneShortcutRecord::class,
        ShortcutPlaceholderMark::class,
        SearchHistoryRecord::class,
        LaunchCountRecord::class,
        StoppedSuggestionRecord::class,
        ThemeRecord::class
    ],
    version = APP_DATABASE_SCHEMA_VERSION
)
@TypeConverters(Converters::class)
abstract class AppDatabase : RoomDatabase() {
    abstract fun getCachedIconPackDao(): CustomIconPackDao
    abstract fun getPackIconDao(): PackIconDao
    abstract fun getLaunchableCustomizationDao(): LaunchableCustomizationDao
    abstract fun getLaunchablePackCustomIconDao(): LaunchablePackCustomIconDao
    abstract fun getSettingsDao(): SettingsDao
    abstract fun getAppearanceSettingsDao(): AppearanceSettingsDao
    abstract fun getHeaderSettingsDao(): HeaderSettingsDao
    abstract fun getFloatingButtonSettingsDao(): FloatingButtonSettingsDao
    abstract fun getEventSettingsDao(): EventSettingsDao
    abstract fun getFavoriteDao(): FavoriteDao
    abstract fun getWidgetAreaDao(): WidgetAreaDao
    abstract fun getWidgetAreaSettingsDao(): WidgetAreaSettingsDao
    abstract fun getMediaPlayerSettingsDao(): MediaPlayerSettingsDao
    abstract fun getPendingAppWidgetDao(): PendingAppWidgetDao
    abstract fun getPopupDao(): PopupDao
    abstract fun getFolderDao(): FolderDao
    abstract fun getStandaloneShortcutDao(): StandaloneShortcutDao
    abstract fun getShortcutPlaceholderMarkDao(): ShortcutPlaceholderMarkDao
    abstract fun getSearchHistoryDao(): SearchHistoryDao
    abstract fun getLaunchCountDao(): LaunchCountDao
    abstract fun getStoppedSuggestionDao(): StoppedSuggestionDao
    abstract fun getThemeDao(): ThemeDao

    companion object {
        const val DATABASE_NAME: String = "app-database"
    }
}
