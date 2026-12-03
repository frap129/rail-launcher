package core.data.appearance

import java.util.Locale

private const val ACCENT_COLOR_HEX_LENGTH: Int = 6
private const val ACCENT_COLOR_RGB_MASK: Int = 0x00FFFFFF
private const val ACCENT_COLOR_OPAQUE_ALPHA: Int = 0xFF000000.toInt()
private const val HEX_RADIX: Int = 16

/** The source of Rail's accent roles: Material You (the wallpaper) or a custom ARGB colour. */
sealed interface AccentColor {
    data object MaterialYou : AccentColor

    /** A custom Accent colour stored as opaque ARGB. */
    data class Custom(val argb: Int) : AccentColor
}

/** The named colours the Accent colour palette offers. */
object AccentColorPalette {
    val red: AccentColor.Custom = AccentColor.Custom(0xFFF44336.toInt())
    val orange: AccentColor.Custom = AccentColor.Custom(0xFFFF9800.toInt())
    val yellow: AccentColor.Custom = AccentColor.Custom(0xFFFFEB3B.toInt())
    val green: AccentColor.Custom = AccentColor.Custom(0xFF4CAF50.toInt())
    val teal: AccentColor.Custom = AccentColor.Custom(0xFF009688.toInt())
    val blue: AccentColor.Custom = AccentColor.Custom(0xFF2196F3.toInt())
    val indigo: AccentColor.Custom = AccentColor.Custom(0xFF3F51B5.toInt())
    val purple: AccentColor.Custom = AccentColor.Custom(0xFF9C27B0.toInt())
}

/** Parses a six-digit #RRGGBB hex Accent colour into the opaque ARGB Rail stores, or null when it is invalid. */
fun parseAccentColorHex(value: String): AccentColor.Custom? {
    val digits: String = value.trim().removePrefix("#")
    val isValid: Boolean = digits.length == ACCENT_COLOR_HEX_LENGTH && digits.all { digit -> digit.digitToIntOrNull(HEX_RADIX) != null }
    return if (isValid) AccentColor.Custom(ACCENT_COLOR_OPAQUE_ALPHA or digits.toInt(HEX_RADIX)) else null
}

/** The six-digit #RRGGBB text of a custom Accent colour. */
fun formatAccentColorHex(accentColor: AccentColor.Custom): String =
    String.format(Locale.ROOT, "#%06X", accentColor.argb and ACCENT_COLOR_RGB_MASK)
