package feature.settings

import core.data.fonts.IImportedFontStore
import core.data.testing.createImportedFontStoreMock
import core.data.themes.IThemeRepository
import core.data.themes.Theme
import io.mockk.every
import io.mockk.mockk
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow

/** The name the Themes screen and ViewModel tests give a new Theme. */
const val TEST_NEW_THEME_NAME: String = "Studio"

/** A MockK [IThemeRepository] exposing [themes]. */
fun createThemeRepositoryMock(themes: Flow<List<Theme>> = MutableStateFlow(emptyList())): IThemeRepository {
    val mockThemeRepository: IThemeRepository = mockk()
    every { mockThemeRepository.themes } returns themes
    return mockThemeRepository
}

/** A ThemesViewModel over [themeRepository], reading Imported fonts from [importedFontStore]. */
fun createThemesViewModel(
    themeRepository: IThemeRepository,
    importedFontStore: IImportedFontStore = createImportedFontStoreMock()
): ThemesViewModel = ThemesViewModel(themeRepository = themeRepository, importedFontStore = importedFontStore)
