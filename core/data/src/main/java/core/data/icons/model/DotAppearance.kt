package core.data.icons.model

/**
 * How a dot draws its colour in an [IconAppearance]: from the icon it replaces, or from the
 * resolved Accent colour it carries.
 */
sealed interface DotAppearance {
    /** The icon's dominant colour. */
    data object Dominant : DotAppearance

    /** The resolved Accent colour [accentColorArgb], carried so an Accent colour dot always has its colour. */
    data class Accent(val accentColorArgb: Int) : DotAppearance
}
