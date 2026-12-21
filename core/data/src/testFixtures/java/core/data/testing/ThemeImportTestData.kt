package core.data.testing

import core.data.appearance.ThemeMode
import core.data.themes.IThemeImportRepository
import core.data.themes.ThemeImportCommitResult
import core.data.themes.ThemeImportPreview
import core.data.themes.ThemeImportPreviewResult
import core.data.themes.ThemeSnapshot
import io.mockk.Runs
import io.mockk.coEvery
import io.mockk.every
import io.mockk.just
import io.mockk.mockk

/** The Theme import preview Themes screen tests show. */
val TEST_THEME_IMPORT_PREVIEW: ThemeImportPreview = ThemeImportPreview(
    name = TEST_THEME_NAME,
    snapshot = ThemeSnapshot(themeMode = ThemeMode.LIGHT),
    missingIconPackPackage = TEST_ICON_PACK_PACKAGE,
    missingFontNames = listOf(TEST_IMPORTED_FONT_NAME, TEST_SECOND_IMPORTED_FONT_NAME),
    previewFontFiles = emptyMap(),
    previewWallpaperFile = null,
    hasOmittedWallpaper = false
)

/**
 * A MockK [IThemeImportRepository] reporting [previewResult] and [commitResult] and releasing
 * previews when asked.
 */
fun createThemeImportRepositoryMock(
    previewResult: ThemeImportPreviewResult = ThemeImportPreviewResult.Ready(preview = TEST_THEME_IMPORT_PREVIEW),
    commitResult: ThemeImportCommitResult = ThemeImportCommitResult.Imported(
        themeName = TEST_THEME_IMPORT_PREVIEW.name,
        previousLook = null,
        wallpaper = null
    )
): IThemeImportRepository {
    val mockThemeImportRepository: IThemeImportRepository = mockk()
    coEvery { mockThemeImportRepository.previewTheme(any()) } returns previewResult
    coEvery { mockThemeImportRepository.importPreviewedTheme(any()) } returns commitResult
    every { mockThemeImportRepository.discardPreviewedTheme() } just Runs
    return mockThemeImportRepository
}
