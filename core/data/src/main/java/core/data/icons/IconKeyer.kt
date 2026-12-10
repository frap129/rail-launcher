package core.data.icons

import coil3.key.Keyer
import coil3.request.Options
import core.data.icons.model.Icon

/**
 * Keys an icon by its source key, its Home icon cache generation, the cache's configuration
 * generation and the request size, so a background revalidation that replaces the stored bitmap,
 * a configuration change that can alter system icons, or an Icon size change makes the next load
 * read the cache instead of Coil's memory.
 */
class IconKeyer(private val homeIconCache: IHomeIconCache) : Keyer<Icon> {
    override fun key(data: Icon, options: Options): String {
        val source: IconSource = data.toSource()
        val cacheKey: HomeIconCacheKey = data.toHomeIconCacheKey(options = options) ?: return source.cacheKey
        return "${source.cacheKey}:${homeIconCache.generation(identity = cacheKey.identity)}:" +
            "${homeIconCache.configurationGeneration}:${cacheKey.sizePx}"
    }
}
