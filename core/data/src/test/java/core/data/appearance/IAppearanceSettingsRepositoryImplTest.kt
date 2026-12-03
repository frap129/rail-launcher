package core.data.appearance

import core.data.prefs.AppListOrder
import core.data.prefs.RailSide
import core.data.prefs.ScrubEdges
import core.data.prefs.Settings
import core.data.room.dao.AppearanceSettingsDao
import core.data.room.dao.SettingsDao
import core.data.testing.InMemoryDatabaseTest
import core.data.testing.TEST_ACCENT_COLOR
import core.data.testing.TEST_ICON_PACK_PACKAGE
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.TestScope
import org.junit.Assert.assertEquals
import org.junit.Test

class IAppearanceSettingsRepositoryImplTest : InMemoryDatabaseTest() {
    @Test
    fun `defaults the Theme mode to always dark`() = databaseTest {
        val repository: IAppearanceSettingsRepository = createAppearanceSettingsRepository()

        val actualSettings: AppearanceSettings = repository.appearanceSettings.first()

        assertEquals(AppearanceSettings(themeMode = ThemeMode.DARK), actualSettings)
    }

    @Test
    fun `keeps the latest Appearance settings once it has read them`() = databaseTest {
        val repository: IAppearanceSettingsRepository = createAppearanceSettingsRepository()
        repository.setThemeMode(ThemeMode.LIGHT)

        repository.appearanceSettings.first { settings -> settings.themeMode == ThemeMode.LIGHT }

        assertEquals(AppearanceSettings(themeMode = ThemeMode.LIGHT), repository.latestAppearanceSettings)
    }

    @Test
    fun `defaults the Text colour to automatic`() = databaseTest {
        val repository: IAppearanceSettingsRepository = createAppearanceSettingsRepository()

        val actualSettings: AppearanceSettings = repository.appearanceSettings.first()

        assertEquals(TextColor.AUTOMATIC, actualSettings.textColor)
    }

    @Test
    fun `defaults the Accent colour to Material You`() = databaseTest {
        val repository: IAppearanceSettingsRepository = createAppearanceSettingsRepository()

        val actualSettings: AppearanceSettings = repository.appearanceSettings.first()

        assertEquals(AccentColor.MaterialYou, actualSettings.accentColor)
    }

    @Test
    fun `stores the chosen Theme mode`() = databaseTest {
        val repository: IAppearanceSettingsRepository = createAppearanceSettingsRepository()

        repository.setThemeMode(ThemeMode.LIGHT)

        val actualSettings: AppearanceSettings = awaitAppearanceSettings { settings -> settings.themeMode == ThemeMode.LIGHT }
        assertEquals(AppearanceSettings(themeMode = ThemeMode.LIGHT), actualSettings)
    }

    @Test
    fun `stores the chosen Text colour`() = databaseTest {
        val repository: IAppearanceSettingsRepository = createAppearanceSettingsRepository()

        repository.setTextColor(TextColor.WHITE)

        val actualSettings: AppearanceSettings = awaitAppearanceSettings { settings -> settings.textColor == TextColor.WHITE }
        assertEquals(TextColor.WHITE, actualSettings.textColor)
    }

    @Test
    fun `stores the chosen Accent colour`() = databaseTest {
        val repository: IAppearanceSettingsRepository = createAppearanceSettingsRepository()

        repository.setAccentColor(TEST_ACCENT_COLOR)

        val actualSettings: AppearanceSettings =
            awaitAppearanceSettings { settings -> settings.accentColor == TEST_ACCENT_COLOR }
        assertEquals(TEST_ACCENT_COLOR, actualSettings.accentColor)
    }

    @Test
    fun `clears the Accent colour back to Material You`() = databaseTest {
        val repository: IAppearanceSettingsRepository = createAppearanceSettingsRepository()
        repository.setAccentColor(TEST_ACCENT_COLOR)

        repository.setAccentColor(AccentColor.MaterialYou)

        val actualSettings: AppearanceSettings =
            awaitAppearanceSettings { settings -> settings.accentColor == AccentColor.MaterialYou }
        assertEquals(AccentColor.MaterialYou, actualSettings.accentColor)
    }

    @Test
    fun `reset restores only the Appearance settings and keeps every other setting`() = databaseTest {
        val appearanceSettingsDao: AppearanceSettingsDao = database.getAppearanceSettingsDao()
        val settingsDao: SettingsDao = database.getSettingsDao()
        appearanceSettingsDao.upsert(
            AppearanceSettings(themeMode = ThemeMode.LIGHT, textColor = TextColor.BLACK).withAccentColor(TEST_ACCENT_COLOR)
        )
        val inputSettings: Settings = Settings(
            iconPack = TEST_ICON_PACK_PACKAGE,
            scrubEdges = ScrubEdges.START,
            railSide = RailSide.START,
            appListOrder = AppListOrder.MOST_USED,
            rankFoldersByUse = false,
            showRecentlyInstalled = true,
            railHaptics = false,
            showRail = false,
            suggestOftenUsedApps = false,
            rotateHome = true,
            homeNotificationsEnabled = false
        )
        settingsDao.upsert(inputSettings)
        val repository: IAppearanceSettingsRepository = createAppearanceSettingsRepository()

        repository.reset()

        val actualAppearanceSettings: AppearanceSettings =
            awaitAppearanceSettings { settings -> settings.themeMode == ThemeMode.DARK }
        val actualSettings: Settings = requireNotNull(settingsDao.observeRow().first { row -> row != null })
        assertEquals(AppearanceSettings(), actualAppearanceSettings)
        assertEquals(inputSettings, actualSettings)
    }

    private fun TestScope.createAppearanceSettingsRepository(): IAppearanceSettingsRepository = IAppearanceSettingsRepositoryImpl(
        appearanceSettingsDao = database.getAppearanceSettingsDao(),
        scope = backgroundScope
    )

    private suspend fun awaitAppearanceSettings(predicate: (AppearanceSettings) -> Boolean): AppearanceSettings =
        requireNotNull(database.getAppearanceSettingsDao().observeRow().first { row -> row != null && predicate(row) })
}
