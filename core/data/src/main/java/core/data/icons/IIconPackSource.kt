package core.data.icons

import core.data.icons.model.Icon
import core.util.DrawableCategory

/** Reads the drawables an installed icon pack offers. */
interface IIconPackSource {
    /** The drawable categories the pack lists, dropping any names that do not resolve. */
    fun drawableCategories(packPackageName: String): List<DrawableCategory>

    /** The names among [drawableNames] that [packPackageName] still provides, read in one load of the pack. */
    fun availableDrawableNames(packPackageName: String, drawableNames: Set<String>): Set<String>

    /** The drawable name [resId] resolves to in [packPackageName], or null when the pack no longer provides it. */
    fun resolveDrawableName(packPackageName: String, resId: Int): String?

    /** The App icons [packPackageName] maps, dropping any names that do not resolve. */
    fun appIcons(packPackageName: String): Set<Icon.PackIcon>
}
