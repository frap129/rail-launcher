package core.data.icons.model

/**
 * How every icon draws: its outline [shape], whether [reshapeOldIcons] fits a non-adaptive
 * App, Icon pack or Shortcut icon onto a tinted plate in that shape, and its [style] — the icon
 * itself or a dot coloured by [dotAppearance]. The stored settings travel together through icon
 * resolution, so they are bundled here instead of passed separately.
 */
data class IconAppearance(
    val shape: IconShape,
    val reshapeOldIcons: Boolean,
    val style: IconStyle = IconStyle.ICONS,
    val dotAppearance: DotAppearance = DotAppearance.Dominant
) {
    companion object {
        /** The stored defaults: the system default shape with Reshape old icons on, every icon drawn as itself. */
        val DEFAULT: IconAppearance = IconAppearance(shape = IconShape.SYSTEM_DEFAULT, reshapeOldIcons = true)

        /** The plain appearance: the system default shape with Reshape old icons off, every icon drawn as itself. */
        val PLAIN: IconAppearance = DEFAULT.copy(reshapeOldIcons = false)
    }
}

/**
 * This appearance as Icon picker artwork: picker artwork is never dotted, so it draws as the icon
 * itself in this appearance's shape and reshaping until an icon is chosen for a Launchable.
 */
val IconAppearance.pickerArtwork: IconAppearance
    get() = copy(style = IconStyle.ICONS, dotAppearance = DotAppearance.Dominant)
