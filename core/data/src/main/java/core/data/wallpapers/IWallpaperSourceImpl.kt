package core.data.wallpapers

import android.app.WallpaperManager
import android.content.Context
import java.io.File
import java.io.InputStream
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import timber.log.Timber

/** Applies a wallpaper through [WallpaperManager] on a background thread, reporting every refusal. */
class IWallpaperSourceImpl(context: Context, private val dispatcher: CoroutineDispatcher = Dispatchers.IO) : IWallpaperSource {
    private val manager: WallpaperManager = WallpaperManager.getInstance(context.applicationContext)

    override suspend fun setWallpaper(file: File, target: WallpaperTarget): Boolean = withContext(dispatcher) {
        try {
            if (!manager.isWallpaperSupported || !manager.isSetWallpaperAllowed) return@withContext false
            val flags: Int = when (target) {
                WallpaperTarget.HOME -> WallpaperManager.FLAG_SYSTEM
                WallpaperTarget.BOTH -> WallpaperManager.FLAG_SYSTEM or WallpaperManager.FLAG_LOCK
            }
            file.inputStream().use { input: InputStream ->
                manager.setStream(input, null, true, flags) != 0
            }
        } catch (exception: CancellationException) {
            throw exception
        } catch (_: Exception) {
            Timber.w("Could not set the wallpaper")
            false
        }
    }
}
