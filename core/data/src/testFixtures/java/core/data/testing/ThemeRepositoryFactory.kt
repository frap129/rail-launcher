package core.data.testing

import core.data.appearance.AppearanceSettings
import core.data.fonts.IImportedFontStore
import core.data.icons.IIconRepository
import core.data.prefs.HeaderSettings
import core.data.prefs.Settings
import core.data.room.AppDatabase
import core.data.room.dao.ThemeDao
import core.data.themes.IThemeRepository
import core.data.themes.IThemeRepositoryImpl

/** An [IThemeRepositoryImpl] over [database]'s Theme and live look rows, [iconRepository] and [importedFontStore]. */
fun createThemeRepository(
    database: AppDatabase,
    iconRepository: IIconRepository,
    importedFontStore: IImportedFontStore,
    themeDao: ThemeDao = database.getThemeDao()
): IThemeRepository = IThemeRepositoryImpl(
    themeDao = themeDao,
    appearanceSettingsDao = database.getAppearanceSettingsDao(),
    settingsDao = database.getSettingsDao(),
    headerSettingsDao = database.getHeaderSettingsDao(),
    iconRepository = iconRepository,
    importedFontStore = importedFontStore
)

/** Stores [appearance], [settings] and [header] as [database]'s live look rows. */
suspend fun seedThemeLook(
    database: AppDatabase,
    appearance: AppearanceSettings = AppearanceSettings(),
    settings: Settings = Settings(),
    header: HeaderSettings = HeaderSettings()
) {
    database.getAppearanceSettingsDao().upsert(row = appearance)
    database.getSettingsDao().upsert(row = settings)
    database.getHeaderSettingsDao().upsert(row = header)
}
