package core.data.icons

import android.content.Context
import core.data.icons.model.Icon
import core.util.DrawableCategory
import core.util.getAvailableDrawableNames
import core.util.getDrawableCategoriesFromPack
import core.util.getDrawableNames
import core.util.getIconsFromPack

class IIconPackSourceImpl(private val context: Context) : IIconPackSource {
    override fun drawableCategories(packPackageName: String): List<DrawableCategory> =
        getDrawableCategoriesFromPack(context, packPackageName)

    override fun availableDrawableNames(packPackageName: String, drawableNames: Set<String>): Set<String> =
        getAvailableDrawableNames(context, drawableNames, packPackageName)

    override fun resolveDrawableNames(packPackageName: String, resIds: List<Int>): Map<Int, String> =
        getDrawableNames(context, resIds, packPackageName)

    override fun appIcons(packPackageName: String): Set<Icon.PackIcon> = getIconsFromPack(context, packPackageName)
        .mapTo(mutableSetOf()) { (componentName, packName, resId) ->
            Icon.PackIcon(componentName = componentName, packPackageName = packName, resId = resId)
        }
}
