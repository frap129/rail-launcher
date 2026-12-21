package core.data.testing

import core.data.appearance.FontId
import core.data.fonts.FontImportResult
import core.data.fonts.FontWriteResult
import core.data.fonts.IImportedFontImporter
import core.data.fonts.IImportedFontStore
import core.data.fonts.ImportedFont
import io.mockk.Runs
import io.mockk.coEvery
import io.mockk.every
import io.mockk.just
import io.mockk.mockk
import java.io.File
import kotlinx.coroutines.flow.MutableStateFlow

/** A MockK [IImportedFontStore] whose [importedFonts] and [fontFile] the test controls. */
fun createImportedFontStoreMock(
    storedFonts: MutableStateFlow<List<ImportedFont>?> = MutableStateFlow(emptyList()),
    fontFile: (FontId) -> File? = { null }
): IImportedFontStore {
    val mockImportedFontStore: IImportedFontStore = mockk()
    every { mockImportedFontStore.importedFonts } returns storedFonts
    coEvery { mockImportedFontStore.refresh() } just Runs
    coEvery { mockImportedFontStore.fontFile(any()) } answers { fontFile(firstArg()) }
    coEvery { mockImportedFontStore.write(any(), any(), any()) } returns FontWriteResult.Failed
    coEvery { mockImportedFontStore.deleteFont(any()) } just Runs
    return mockImportedFontStore
}

/** A MockK [IImportedFontImporter] returning what [importFont] gives for every import. */
fun createImportedFontImporterMock(importFont: () -> FontImportResult = { FontImportResult.NotAFont }): IImportedFontImporter {
    val mockImportedFontImporter: IImportedFontImporter = mockk()
    coEvery { mockImportedFontImporter.importFont(any()) } answers { importFont() }
    return mockImportedFontImporter
}
