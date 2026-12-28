package core.data.wallpapers

import android.app.WallpaperManager
import android.content.Context
import android.graphics.BitmapFactory
import android.graphics.Rect
import android.hardware.display.DisplayManager
import android.view.Display
import java.io.File
import java.io.InputStream
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import timber.log.Timber

/** Applies a wallpaper through [WallpaperManager] on a background thread, reporting every refusal. */
class IWallpaperSourceImpl(context: Context, private val dispatcher: CoroutineDispatcher = Dispatchers.IO) : IWallpaperSource {
    private val applicationContext: Context = context.applicationContext
    private val manager: WallpaperManager = WallpaperManager.getInstance(applicationContext)

    override suspend fun setWallpaper(file: File, target: WallpaperTarget): Boolean = withContext(dispatcher) {
        try {
            if (!manager.isWallpaperSupported || !manager.isSetWallpaperAllowed) return@withContext false
            val bounds: BitmapFactory.Options = readImageBounds(file = file) ?: run {
                Timber.w("Could not read the wallpaper image")
                return@withContext false
            }
            val mode: Display.Mode? = displayMode()
            val cropHint: Rect? = if (mode == null) {
                Timber.w("Could not read the display mode")
                null
            } else {
                calculateWallpaperCropHint(
                    imageWidth = bounds.outWidth,
                    imageHeight = bounds.outHeight,
                    screenWidth = mode.physicalWidth,
                    screenHeight = mode.physicalHeight
                )
            }
            val flags: Int = when (target) {
                WallpaperTarget.HOME -> WallpaperManager.FLAG_SYSTEM
                WallpaperTarget.BOTH -> WallpaperManager.FLAG_SYSTEM or WallpaperManager.FLAG_LOCK
            }
            file.inputStream().use { input: InputStream ->
                manager.setStream(input, cropHint, true, flags) != 0
            }
        } catch (exception: CancellationException) {
            throw exception
        } catch (_: Exception) {
            Timber.w("Could not set the wallpaper")
            false
        }
    }

    private fun displayMode(): Display.Mode? = applicationContext.getSystemService(DisplayManager::class.java)
        ?.getDisplay(Display.DEFAULT_DISPLAY)
        ?.mode
}
