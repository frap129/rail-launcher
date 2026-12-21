package core.data.themes

import android.content.Context
import core.data.appearance.ThemeMode
import core.data.icons.IIconRepository
import core.data.icons.model.Icon
import core.data.icons.model.IconPack
import core.data.prefs.Settings
import core.data.testing.InMemoryDatabaseTest
import core.data.testing.TEST_ICON_PACK_PACKAGE
import core.data.testing.TimberLogRecorder
import core.data.testing.createIconRepositoryMock
import core.data.testing.createImportedFontStoreMock
import core.data.testing.seedThemeLook
import kotlinx.coroutines.flow.first
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.robolectric.RuntimeEnvironment

private const val BROKEN_THEME_ID: String = "broken"

class IReadyMadeThemeRepositoryImplTest : InMemoryDatabaseTest() {
    private val context: Context = RuntimeEnvironment.getApplication()

    @Test
    fun `loads every readable bundled manifest and logs and skips a broken one`() = databaseTest {
        val repository: IReadyMadeThemeRepository = createRepository()
        val logRecorder: TimberLogRecorder = TimberLogRecorder()
        val expectedIds: List<String> = readyMadeThemeIds(assets = context.assets)
            .filter { id -> id != BROKEN_THEME_ID }

        var actualThemes: List<ReadyMadeTheme> = emptyList()
        logRecorder.recordSuspending {
            actualThemes = repository.themes.first()
        }

        assertTrue(actualThemes.isNotEmpty())
        assertEquals(expectedIds, actualThemes.map { theme -> theme.id }.sorted())
        assertFalse(actualThemes.any { theme -> theme.id == BROKEN_THEME_ID })
        logRecorder.assertLogged(BROKEN_THEME_ID)
    }

    @Test
    fun `marks a ready-made Theme current when its snapshot matches the live look`() = databaseTest {
        val repository: IReadyMadeThemeRepository = createRepository()
        val inputTheme: ReadyMadeTheme = repository.themes.first().first()
        seedThemeLook(
            database = database,
            appearance = inputTheme.snapshot.toAppearanceSettings(),
            settings = Settings().withThemeSnapshot(snapshot = inputTheme.snapshot),
            header = inputTheme.snapshot.toHeaderSettings()
        )

        val actualMatchingThemes: List<ReadyMadeTheme> = repository.themes.first()

        assertTrue(actualMatchingThemes.single { theme -> theme.id == inputTheme.id }.isCurrent)
        val inputDifferentSnapshot: ThemeSnapshot = inputTheme.snapshot.copy(
            themeMode = if (inputTheme.snapshot.themeMode == ThemeMode.LIGHT) ThemeMode.DARK else ThemeMode.LIGHT
        )
        seedThemeLook(
            database = database,
            appearance = inputDifferentSnapshot.toAppearanceSettings(),
            settings = Settings().withThemeSnapshot(snapshot = inputDifferentSnapshot),
            header = inputDifferentSnapshot.toHeaderSettings()
        )
        val actualDifferentThemes: List<ReadyMadeTheme> = repository.themes.first()

        assertFalse(actualDifferentThemes.single { theme -> theme.id == inputTheme.id }.isCurrent)
    }

    private fun createRepository(): IReadyMadeThemeRepository {
        val mockIconRepository: IIconRepository = createIconRepositoryMock(
            inputIcon = Icon.ApplicationIcon(packageName = TEST_ICON_PACK_PACKAGE),
            installedIconPacks = setOf(IconPack.SystemIconPack)
        )
        return IReadyMadeThemeRepositoryImpl(
            context = context,
            themeDao = database.getThemeDao(),
            iconRepository = mockIconRepository,
            importedFontStore = createImportedFontStoreMock(),
            dispatcher = databaseDispatcher
        )
    }
}
