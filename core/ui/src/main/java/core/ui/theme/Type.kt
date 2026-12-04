package core.ui.theme

import androidx.compose.material3.Typography
import androidx.compose.runtime.Composable
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.isSpecified
import core.data.appearance.FontId
import core.data.appearance.TextSize
import java.io.File

/** Rail's typography drawn in the [fontId] Font, or in the Imported font stored at [importedFontFile]. */
fun getTypography(fontId: FontId, importedFontFile: File? = null): Typography =
    Typography().withFontFamily(fontFamily = resolveFontFamily(fontId = fontId, importedFontFile = importedFontFile))

/** The typography the Header and group marks draw in: the Decorative font while Two-font mode is on, otherwise the main Font. */
@Composable
fun decorativeTypography(): Typography = LocalResolvedAppearance.current.decorativeTypography

/** This typography with every text style transformed by [transform]. */
private fun Typography.mapTextStyles(transform: (TextStyle) -> TextStyle): Typography = copy(
    displayLarge = transform(displayLarge),
    displayMedium = transform(displayMedium),
    displaySmall = transform(displaySmall),
    headlineLarge = transform(headlineLarge),
    headlineMedium = transform(headlineMedium),
    headlineSmall = transform(headlineSmall),
    titleLarge = transform(titleLarge),
    titleMedium = transform(titleMedium),
    titleSmall = transform(titleSmall),
    bodyLarge = transform(bodyLarge),
    bodyMedium = transform(bodyMedium),
    bodySmall = transform(bodySmall),
    labelLarge = transform(labelLarge),
    labelMedium = transform(labelMedium),
    labelSmall = transform(labelSmall)
)

/** This typography with every text style drawn in [fontFamily]. */
private fun Typography.withFontFamily(fontFamily: FontFamily): Typography =
    mapTextStyles { textStyle -> textStyle.copy(fontFamily = fontFamily) }

/** This typography with every text style scaled by [textSize] over the system font size. */
fun Typography.withTextSize(textSize: TextSize): Typography =
    mapTextStyles { textStyle -> textStyle.withTextSize(scale = textSize.fraction) }

private fun TextStyle.withTextSize(scale: Float): TextStyle = copy(
    fontSize = fontSize.withTextSize(scale = scale),
    lineHeight = lineHeight.withTextSize(scale = scale),
    letterSpacing = letterSpacing.withTextSize(scale = scale)
)

private fun TextUnit.withTextSize(scale: Float): TextUnit = if (isSpecified) this * scale else this
