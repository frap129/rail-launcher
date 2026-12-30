package core.ui.testing

import android.content.Context
import android.graphics.Bitmap
import coil3.ImageLoader
import coil3.asImage
import coil3.decode.DataSource
import coil3.fetch.FetchResult
import coil3.fetch.Fetcher
import coil3.fetch.ImageFetchResult
import coil3.request.Options
import core.data.icons.model.Icon
import core.data.testing.TEST_ICON_SIZE_PX
import kotlin.coroutines.EmptyCoroutineContext

/** Draws each requested Icon as a solid bitmap in the colour [colorFor] gives it. */
class ColorIconFetcher(private val icon: Icon, private val colorFor: (Icon) -> Int) : Fetcher {
    override suspend fun fetch(): FetchResult {
        val bitmap: Bitmap = Bitmap.createBitmap(TEST_ICON_SIZE_PX, TEST_ICON_SIZE_PX, Bitmap.Config.ARGB_8888).apply {
            eraseColor(colorFor(icon))
        }
        return ImageFetchResult(image = bitmap.asImage(shareable = true), isSampled = false, dataSource = DataSource.DISK)
    }

    class Factory(private val colorFor: (Icon) -> Int) : Fetcher.Factory<Icon> {
        override fun create(data: Icon, options: Options, imageLoader: ImageLoader): Fetcher =
            ColorIconFetcher(icon = data, colorFor = colorFor)
    }
}

/** An ImageLoader serving every Icon as a solid colour, loading on the composition thread. */
fun createColorIconImageLoader(context: Context, colorFor: (Icon) -> Int): ImageLoader = ImageLoader.Builder(context)
    .coroutineContext(EmptyCoroutineContext)
    .components { add(ColorIconFetcher.Factory(colorFor = colorFor)) }
    .build()
