package core.data.icons

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Rect
import android.graphics.drawable.AdaptiveIconDrawable
import android.graphics.drawable.BitmapDrawable
import android.graphics.drawable.ColorDrawable
import android.graphics.drawable.Drawable
import android.graphics.drawable.InsetDrawable
import coil3.Image
import coil3.ImageLoader
import coil3.asImage
import coil3.decode.DataSource
import coil3.fetch.FetchResult
import coil3.fetch.Fetcher
import coil3.fetch.ImageFetchResult
import coil3.request.Options
import core.data.icons.model.Icon
import core.data.profiles.IProfileSource
import core.data.runContained
import kotlin.math.roundToInt
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

/**
 * Serves an App's system icon, when it has a request size and a known update time, from the Home
 * icon cache: the cache holds the raw icon, and the icon's shape and Profile badge draw over it. A
 * miss loads the system drawable and stores its raw icon. A cached icon returns without loading its
 * App's resources and is revalidated once in the background. Icon pack, Custom and Shortcut icons,
 * and icons without a request size or update time, bypass the cache and load their drawable as
 * before.
 */
class IconFetcher private constructor(
    private val icon: Icon,
    private val options: Options,
    private val profileSource: IProfileSource,
    private val homeIconCache: IHomeIconCache,
    private val scope: CoroutineScope,
    private val dispatcher: CoroutineDispatcher
) : Fetcher {
    override suspend fun fetch(): FetchResult {
        val cacheKey: HomeIconCacheKey = icon.toHomeIconCacheKey(options = options)
            ?: return icon.toSource(profileSource = profileSource).loadDrawableOrFail()
                .asImage(shareable = true)
                .toFetchResult(dataSource = DataSource.MEMORY)
        val rawSource: IconSource = cacheKey.rawIcon.toSource(profileSource = profileSource, profile = cacheKey.profile)
        val storedIcon: HomeIcon? = homeIconCache.read(key = cacheKey)
        val rawIcon: HomeIcon = if (storedIcon != null) {
            scheduleRevalidation(cacheKey = cacheKey, rawSource = rawSource, storedIcon = storedIcon)
            storedIcon
        } else {
            rawSource.loadDrawableOrFail().toHomeIcon(sizePx = cacheKey.sizePx).also { renderedIcon: HomeIcon ->
                scheduleStore(cacheKey = cacheKey, icon = renderedIcon)
            }
        }
        val bitmap: Bitmap = icon.toSource(profileSource = profileSource, rawDrawable = rawIcon.toDrawable())
            .loadDrawableOrFail()
            .toHomeIconBitmap(sizePx = cacheKey.sizePx)
        val dataSource: DataSource = if (storedIcon != null) DataSource.DISK else DataSource.MEMORY
        return bitmap.asImage(shareable = true).toFetchResult(dataSource = dataSource)
    }

    private fun IconSource.loadDrawableOrFail(): Drawable = loadDrawable(options.context) ?: error("Unable to load an icon")

    /**
     * Rasterizes this drawable into the square slot the icon is drawn in, at [sizePx], fitted and
     * centred so a non-square icon keeps its aspect ratio as the drawable path's `ContentScale.Fit` did.
     */
    private fun Drawable.toHomeIconBitmap(sizePx: Int): Bitmap {
        val bitmap: Bitmap = Bitmap.createBitmap(sizePx, sizePx, Bitmap.Config.ARGB_8888)
        bounds = fittedBounds(intrinsicWidth = intrinsicWidth, intrinsicHeight = intrinsicHeight, sizePx = sizePx)
        draw(Canvas(bitmap))
        return bitmap
    }

    /**
     * This raw App icon as the Home icon cache stores it at [sizePx]: an adaptive icon's layers
     * unmasked over its whole bounds, so a shape can clip it later, or any other icon as it draws.
     */
    private fun Drawable.toHomeIcon(sizePx: Int): HomeIcon {
        if (this !is AdaptiveIconDrawable) {
            return HomeIcon(bitmap = toHomeIconBitmap(sizePx = sizePx), isAdaptive = false)
        }
        val bitmap: Bitmap = Bitmap.createBitmap(sizePx, sizePx, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)
        val layerBounds: Rect = adaptiveLayerBounds(bounds = Rect(0, 0, sizePx, sizePx))
        layers.forEach { layer: Drawable ->
            layer.bounds = layerBounds
            layer.draw(canvas)
        }
        return HomeIcon(bitmap = bitmap, isAdaptive = true)
    }

    /**
     * This stored raw icon as a drawable: an adaptive one becomes an adaptive icon again, its unmasked
     * bitmap filling the area inside the layers' extra inset, so the system mask or a shape clips it.
     */
    private fun HomeIcon.toDrawable(): Drawable {
        val drawable = BitmapDrawable(options.context.resources, bitmap)
        if (!isAdaptive) {
            return drawable
        }
        val extraInsetFraction: Float = AdaptiveIconDrawable.getExtraInsetFraction()
        return AdaptiveIconDrawable(
            ColorDrawable(Color.TRANSPARENT),
            InsetDrawable(drawable, extraInsetFraction / (1 + 2 * extraInsetFraction))
        )
    }

    private fun Image.toFetchResult(dataSource: DataSource): FetchResult =
        ImageFetchResult(image = this, isSampled = false, dataSource = dataSource)

    /** Stores a newly rendered icon without making the draw that rendered it wait for the write. */
    private fun scheduleStore(cacheKey: HomeIconCacheKey, icon: HomeIcon) {
        scope.launch(dispatcher) {
            runContained(message = "Could not store an icon") { homeIconCache.write(key = cacheKey, icon = icon) }
        }
    }

    /**
     * Revalidates a cached icon at most once per key between configuration changes that can alter
     * system icons, with the same raw rendering the miss path stores. A different system icon replaces
     * the stored icon, and its generation makes the next load bypass Coil's memory cache.
     */
    private fun scheduleRevalidation(cacheKey: HomeIconCacheKey, rawSource: IconSource, storedIcon: HomeIcon) {
        if (!homeIconCache.claimRevalidation(key = cacheKey)) {
            return
        }
        scope.launch(dispatcher) {
            runContained(message = "Could not revalidate an icon") {
                val revalidatedIcon: HomeIcon = rawSource.loadDrawable(options.context)?.toHomeIcon(sizePx = cacheKey.sizePx)
                    ?: return@runContained
                val revalidatedBitmap: Bitmap = revalidatedIcon.bitmap
                // The stored bitmap went through PNG; compare against the same round trip so
                // premultiplied-alpha rounding alone never counts as a changed icon.
                val isUnchanged: Boolean = storedIcon.isAdaptive == revalidatedIcon.isAdaptive &&
                    storedIcon.bitmap.sameAs(revalidatedBitmap.afterPngRoundTrip() ?: revalidatedBitmap)
                if (!isUnchanged) {
                    homeIconCache.write(key = cacheKey, icon = revalidatedIcon)
                }
            }
        }
    }

    class Factory(
        private val profileSource: IProfileSource,
        private val homeIconCache: IHomeIconCache,
        private val scope: CoroutineScope,
        private val dispatcher: CoroutineDispatcher = Dispatchers.IO
    ) : Fetcher.Factory<Icon> {
        override fun create(data: Icon, options: Options, imageLoader: ImageLoader): Fetcher = IconFetcher(
            icon = data,
            options = options,
            profileSource = profileSource,
            homeIconCache = homeIconCache,
            scope = scope,
            dispatcher = dispatcher
        )
    }
}

/**
 * The bounds that fit a drawable of [intrinsicWidth] by [intrinsicHeight] into a [sizePx] square,
 * centred. A drawable without an intrinsic size, or a square one, fills the square.
 */
internal fun fittedBounds(intrinsicWidth: Int, intrinsicHeight: Int, sizePx: Int): Rect {
    if (intrinsicWidth <= 0 || intrinsicHeight <= 0 || intrinsicWidth == intrinsicHeight) {
        return Rect(0, 0, sizePx, sizePx)
    }
    val scale: Float = sizePx.toFloat() / maxOf(intrinsicWidth, intrinsicHeight)
    val width: Int = (intrinsicWidth * scale).roundToInt()
    val height: Int = (intrinsicHeight * scale).roundToInt()
    val left: Int = (sizePx - width) / 2
    val top: Int = (sizePx - height) / 2
    return Rect(left, top, left + width, top + height)
}
