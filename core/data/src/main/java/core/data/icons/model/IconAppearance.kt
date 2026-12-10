package core.data.icons.model

/**
 * How every icon draws: its outline [shape], and whether [reshapeOldIcons] fits a non-adaptive
 * App, Icon pack or Shortcut icon onto a tinted plate in that shape. The two stored settings
 * travel together through icon resolution, so they are bundled here instead of passed separately.
 */
data class IconAppearance(val shape: IconShape, val reshapeOldIcons: Boolean) {
    companion object {
        /** The stored defaults: the system default shape with Reshape old icons on. */
        val DEFAULT: IconAppearance = IconAppearance(shape = IconShape.SYSTEM_DEFAULT, reshapeOldIcons = true)

        /** The plain appearance: the system default shape with Reshape old icons off, every icon drawn as itself. */
        val PLAIN: IconAppearance = DEFAULT.copy(reshapeOldIcons = false)
    }
}
