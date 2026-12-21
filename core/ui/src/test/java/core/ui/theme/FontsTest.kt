package core.ui.theme

import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontListFontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.font.ResourceFont
import core.data.appearance.BUNDLED_FONT_IDS
import core.data.appearance.FontId
import core.data.appearance.canDrawFont
import core.data.appearance.isImportedFont
import core.data.testing.TEST_IMPORTED_FONT
import core.data.testing.TEST_IMPORTED_FONT_ID
import core.ui.R
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test

private val expectedSpaceGroteskFontResources: Map<FontWeight, Int> = mapOf(
    FontWeight.Normal to R.font.space_grotesk_regular,
    FontWeight.Medium to R.font.space_grotesk_medium,
    FontWeight.SemiBold to R.font.space_grotesk_semibold,
    FontWeight.Bold to R.font.space_grotesk_bold,
    FontWeight.Black to R.font.space_grotesk_bold
)

private val expectedFrauncesFontResources: Map<FontWeight, Int> = mapOf(
    FontWeight.Normal to R.font.fraunces_regular,
    FontWeight.Medium to R.font.fraunces_medium,
    FontWeight.SemiBold to R.font.fraunces_semibold,
    FontWeight.Bold to R.font.fraunces_bold,
    FontWeight.Black to R.font.fraunces_black
)

private val expectedAtkinsonHyperlegibleFontResources: Map<FontWeight, Int> = mapOf(
    FontWeight.Normal to R.font.atkinson_hyperlegible_regular,
    FontWeight.Medium to R.font.atkinson_hyperlegible_regular,
    FontWeight.SemiBold to R.font.atkinson_hyperlegible_bold,
    FontWeight.Bold to R.font.atkinson_hyperlegible_bold,
    FontWeight.Black to R.font.atkinson_hyperlegible_bold
)

class FontsTest {
    @Test
    fun `maps every Bundled font id to a resource and no other id`() {
        val actualFontIds: Set<FontId> = bundledFonts.mapTo(mutableSetOf()) { font -> font.fontId }

        assertEquals(BUNDLED_FONT_IDS, actualFontIds)
    }

    @Test
    fun `maps every Bundled font's Font id to its own font family`() {
        val expectedFontResources: Map<FontId, Map<FontWeight, Int>> = mapOf(
            FontId.SPACE_GROTESK to expectedSpaceGroteskFontResources,
            FontId.FRAUNCES to expectedFrauncesFontResources,
            FontId.ATKINSON_HYPERLEGIBLE to expectedAtkinsonHyperlegibleFontResources
        )
        val actualFamilies: Map<FontId, FontFamily> = expectedFontResources.keys.associateWith(::resolveFontFamily)

        assertFalse(actualFamilies.containsValue(FontFamily.Default))
        assertEquals(expectedFontResources, actualFamilies.mapValues { (_, family) -> family.fontResourcesByWeight() })
    }

    @Test
    fun `uses the system font for the system Font`() {
        assertSame(FontFamily.Default, resolveFontFamily(FontId.SYSTEM))
    }

    @Test
    fun `falls back to the system font when the Imported font file is missing`() {
        assertSame(FontFamily.Default, resolveFontFamily(TEST_IMPORTED_FONT_ID, importedFontFile = null))
    }

    @Test
    fun `draws the system font and every Bundled font`() {
        assertTrue(canDrawFont(fontId = FontId.SYSTEM, importedFonts = emptyList()))
        assertTrue(canDrawFont(fontId = FontId.SPACE_GROTESK, importedFonts = emptyList()))
        assertTrue(canDrawFont(fontId = FontId.FRAUNCES, importedFonts = emptyList()))
        assertTrue(canDrawFont(fontId = FontId.ATKINSON_HYPERLEGIBLE, importedFonts = emptyList()))
    }

    @Test
    fun `treats only a Font id outside the system and Bundled fonts as an Imported font`() {
        assertFalse(isImportedFont(fontId = FontId.SYSTEM))
        assertFalse(isImportedFont(fontId = FontId.FRAUNCES))
        assertTrue(isImportedFont(fontId = TEST_IMPORTED_FONT_ID))
    }

    @Test
    fun `draws an Imported font only while it is stored`() {
        assertTrue(canDrawFont(fontId = TEST_IMPORTED_FONT_ID, importedFonts = listOf(TEST_IMPORTED_FONT)))
        assertFalse(canDrawFont(fontId = TEST_IMPORTED_FONT_ID, importedFonts = emptyList()))
    }

    @Test
    fun `draws the typography in the chosen Font`() {
        val actualFontFamily: FontFamily = requireNotNull(getTypography(fontId = FontId.SPACE_GROTESK).bodyLarge.fontFamily)

        assertEquals(expectedSpaceGroteskFontResources, actualFontFamily.fontResourcesByWeight())
    }

    @Test
    fun `falls back to the system font typography when the Imported font file is missing`() {
        val actualFontFamily: FontFamily? = getTypography(fontId = TEST_IMPORTED_FONT_ID, importedFontFile = null).bodyLarge.fontFamily

        assertSame(FontFamily.Default, actualFontFamily)
    }
}

private fun FontFamily.fontResourcesByWeight(): Map<FontWeight, Int> = (this as FontListFontFamily).fonts.associate { font ->
    val resourceFont: ResourceFont = font as ResourceFont
    resourceFont.weight to resourceFont.resId
}
