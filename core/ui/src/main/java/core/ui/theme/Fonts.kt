package core.ui.theme

import androidx.annotation.StringRes
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import core.data.appearance.FontId
import core.data.fonts.ImportedFont
import core.data.fonts.isFontFile
import core.ui.R
import java.io.File
import timber.log.Timber

/** A font Rail ships with: the Font id it is chosen by, its name, its copyright holder and the family it draws text in. */
data class BundledFont(val fontId: FontId, @StringRes val name: Int, @StringRes val copyright: Int, val fontFamily: FontFamily)

/** Space Grotesk in every requested weight. The family has no Black cut, so a Black request uses Bold. */
internal val spaceGroteskFontFamily: FontFamily = FontFamily(
    Font(R.font.space_grotesk_regular, FontWeight.Normal),
    Font(R.font.space_grotesk_medium, FontWeight.Medium),
    Font(R.font.space_grotesk_semibold, FontWeight.SemiBold),
    Font(R.font.space_grotesk_bold, FontWeight.Bold),
    Font(R.font.space_grotesk_bold, FontWeight.Black)
)

/** Fraunces in every requested weight. */
internal val frauncesFontFamily: FontFamily = FontFamily(
    Font(R.font.fraunces_regular, FontWeight.Normal),
    Font(R.font.fraunces_medium, FontWeight.Medium),
    Font(R.font.fraunces_semibold, FontWeight.SemiBold),
    Font(R.font.fraunces_bold, FontWeight.Bold),
    Font(R.font.fraunces_black, FontWeight.Black)
)

/**
 * Atkinson Hyperlegible, which ships only Regular and Bold: a Medium request uses Regular, while a
 * SemiBold or Black request uses Bold.
 */
internal val atkinsonHyperlegibleFontFamily: FontFamily = FontFamily(
    Font(R.font.atkinson_hyperlegible_regular, FontWeight.Normal),
    Font(R.font.atkinson_hyperlegible_regular, FontWeight.Medium),
    Font(R.font.atkinson_hyperlegible_bold, FontWeight.SemiBold),
    Font(R.font.atkinson_hyperlegible_bold, FontWeight.Bold),
    Font(R.font.atkinson_hyperlegible_bold, FontWeight.Black)
)

/**
 * Every font Rail ships with, all licensed under the SIL Open Font License 1.1: the static Google
 * Fonts releases of Space Grotesk (2020), Fraunces (2018) and Atkinson Hyperlegible (2020). Their
 * copyright notices and licence text are shown on the Licences screen.
 */
val bundledFonts: List<BundledFont> = listOf(
    BundledFont(
        fontId = FontId.SPACE_GROTESK,
        name = R.string.font_space_grotesk,
        copyright = R.string.font_space_grotesk_copyright,
        fontFamily = spaceGroteskFontFamily
    ),
    BundledFont(
        fontId = FontId.FRAUNCES,
        name = R.string.font_fraunces,
        copyright = R.string.font_fraunces_copyright,
        fontFamily = frauncesFontFamily
    ),
    BundledFont(
        fontId = FontId.ATKINSON_HYPERLEGIBLE,
        name = R.string.font_atkinson_hyperlegible,
        copyright = R.string.font_atkinson_hyperlegible_copyright,
        fontFamily = atkinsonHyperlegibleFontFamily
    )
)

/** The Bundled font [fontId] names, or null when it is not a Bundled font id. */
fun bundledFont(fontId: FontId): BundledFont? = bundledFonts.find { font -> font.fontId == fontId }

/** The Font ids Rail draws in: [main] for everything else and [decorative] for the Header and group marks. */
data class AppearanceFontIds(val main: FontId, val decorative: FontId)

/**
 * Resolves the Font id each slot draws in. Two-font mode gives the Header and group marks
 * [decorativeFontId], or the main [fontId] while that is unset; with Two-font mode off every slot
 * uses [fontId].
 */
fun resolveAppearanceFontIds(fontId: FontId, decorativeFontId: FontId?, twoFontMode: Boolean): AppearanceFontIds = AppearanceFontIds(
    main = fontId,
    decorative = when {
        !twoFontMode -> fontId
        else -> decorativeFontId ?: fontId
    }
)

/** Whether [fontId] names an Imported font: neither the system font nor a Bundled font. */
fun isImportedFont(fontId: FontId): Boolean = fontId != FontId.SYSTEM && bundledFont(fontId) == null

/** Whether Rail can draw [fontId]: the system font and every Bundled font can, and an Imported font while [importedFonts] lists it. */
fun canDrawFont(fontId: FontId, importedFonts: List<ImportedFont>): Boolean =
    !isImportedFont(fontId = fontId) || importedFonts.any { font -> font.fontId == fontId }

/**
 * The font family for [fontId]: the system font, a Bundled font, or the Imported font stored at
 * [importedFontFile]. An Imported font whose file is missing or unreadable falls back to the system font.
 */
fun resolveFontFamily(fontId: FontId, importedFontFile: File? = null): FontFamily = when {
    fontId == FontId.SYSTEM -> FontFamily.Default
    else -> bundledFont(fontId)?.fontFamily ?: importedFontFamily(fontId = fontId, importedFontFile = importedFontFile)
}

private fun importedFontFamily(fontId: FontId, importedFontFile: File?): FontFamily {
    if (importedFontFile == null || !importedFontFile.isFile || !isFontFile(file = importedFontFile)) {
        Timber.w("No readable file stores the Imported font %s", fontId.value)
        return FontFamily.Default
    }
    return runCatching { FontFamily(Font(file = importedFontFile)) }
        .getOrElse { exception ->
            Timber.e(exception, "Could not load the Imported font %s", fontId.value)
            FontFamily.Default
        }
}
