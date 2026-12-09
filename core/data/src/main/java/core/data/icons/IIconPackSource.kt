package core.data.icons

import core.data.icons.model.Icon
import core.util.DrawableCategory

/** Reads the drawables an installed icon pack offers. */
interface IIconPackSource {
    /** The drawable categories the pack lists, dropping any names that do not resolve. */
    fun drawableCategories(packPackageName: String): List<DrawableCategory>

    /** The names among [drawableNames] that [packPackageName] still provides, read in one load of the pack. */
    fun availableDrawableNames(packPackageName: String, drawableNames: Set<String>): Set<String>

    /** The drawable names [resIds] resolve to in [packPackageName], dropping any the pack no longer provides. */
    fun resolveDrawableNames(packPackageName: String, resIds: List<Int>): Map<Int, String>

    /** The App icons [packPackageName] maps, dropping any names that do not resolve. */
    fun appIcons(packPackageName: String): Set<Icon.PackIcon>
}
