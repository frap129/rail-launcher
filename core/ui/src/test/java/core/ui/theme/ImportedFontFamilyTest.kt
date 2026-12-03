package core.ui.theme

import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontListFontFamily
import androidx.compose.ui.text.font.FontWeight
import core.data.testing.TEST_CORRUPT_FONT_BYTES
import core.data.testing.TEST_FONT_BYTES
import core.data.testing.TEST_IMPORTED_FONT_ID
import core.data.testing.TEST_SDK
import core.data.testing.createTestFontFile
import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [TEST_SDK])
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class ImportedFontFamilyTest {
    @Test
    fun `draws the typography in the Imported font file`() {
        val inputFontFile: File = createTestFontFile(
            directory = RuntimeEnvironment.getApplication().cacheDir,
            bytes = TEST_FONT_BYTES
        )

        val actualFontFamily: FontFamily = resolveFontFamily(fontId = TEST_IMPORTED_FONT_ID, importedFontFile = inputFontFile)

        assertTrue(actualFontFamily is FontListFontFamily)
        val actualFonts: List<Font> = (actualFontFamily as FontListFontFamily).fonts
        assertEquals(listOf(FontWeight.Normal), actualFonts.map { font -> font.weight })
    }

    @Test
    fun `falls back to the system font when the Imported font file is not a font`() {
        val inputFontFile: File = createTestFontFile(
            directory = RuntimeEnvironment.getApplication().cacheDir,
            fileName = "corrupt-font.ttf",
            bytes = TEST_CORRUPT_FONT_BYTES
        )

        val actualFontFamily: FontFamily = resolveFontFamily(fontId = TEST_IMPORTED_FONT_ID, importedFontFile = inputFontFile)

        assertSame(FontFamily.Default, actualFontFamily)
    }
}
