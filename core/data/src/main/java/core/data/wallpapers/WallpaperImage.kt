package core.data.wallpapers

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Matrix
import android.graphics.Rect
import android.media.ExifInterface
import core.data.files.PRIVATE_FILE_TEMP_SUFFIX
import core.data.files.copyToLimited
import core.data.icons.isSafeFileName
import core.data.images.decodeImageAtTargetSize
import core.data.images.exifOrientationMatrix
import core.data.images.isExifOrientationTransposed
import core.data.images.readExifOrientation
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.io.IOException
import java.util.UUID

/** The largest picked or imported wallpaper image Rail reads, in bytes. */
internal const val WALLPAPER_SOURCE_MAX_BYTES: Long = 32L * 1024L * 1024L

/** The largest stored wallpaper Rail writes, in bytes. */
internal const val WALLPAPER_STORED_MAX_BYTES: Long = 8L * 1024L * 1024L

/** The longest side of a stored wallpaper, in pixels. */
internal const val WALLPAPER_MAX_DIMENSION_PX: Int = 2560

/** The largest source image side Rail decodes, in pixels. */
internal const val WALLPAPER_SOURCE_MAX_DIMENSION_PX: Int = 16_384

/** The most pixels a source image may hold before Rail refuses it. */
internal const val WALLPAPER_SOURCE_MAX_PIXELS: Long = 64_000_000L

/** The most pixels Rail decodes at once when preparing a wallpaper. */
internal const val WALLPAPER_DECODED_MAX_PIXELS: Long = 16_000_000L

/** The file extension of every normalized wallpaper file. */
internal const val WALLPAPER_FILE_EXTENSION: String = "jpg"

/** The fixed file name an imported `.rlt` wallpaper is staged under. */
internal const val WALLPAPER_FILE_NAME: String = "wallpaper.$WALLPAPER_FILE_EXTENSION"

internal const val WALLPAPER_JPEG_MIME_TYPE: String = "image/jpeg"

private const val WALLPAPER_JPEG_QUALITY: Int = 85
private const val WALLPAPER_JPEG_MEDIUM_QUALITY: Int = 70
private const val WALLPAPER_JPEG_LOW_QUALITY: Int = 55
private const val WALLPAPER_VALIDATION_MAX_DIMENSION_PX: Int = 512
private val WALLPAPER_JPEG_QUALITIES: List<Int> =
    listOf(WALLPAPER_JPEG_QUALITY, WALLPAPER_JPEG_MEDIUM_QUALITY, WALLPAPER_JPEG_LOW_QUALITY)

/** Why a wallpaper image could not be imported; [SAVE_FAILED] means Rail could not store it, not that the image is at fault. */
enum class WallpaperImportFailure {
    TOO_LARGE,
    NOT_AN_IMAGE,
    READ_FAILED,
    SAVE_FAILED
}

/** Copies the stored wallpaper [source] into [target], returning the bytes copied or null once it exceeds [WALLPAPER_STORED_MAX_BYTES]. */
internal fun copyStoredWallpaper(source: File, target: File): Long? = source.inputStream().use { input: FileInputStream ->
    target.outputStream().use { output: FileOutputStream ->
        input.copyToLimited(output = output, limit = WALLPAPER_STORED_MAX_BYTES)
    }
}

/** A new generated wallpaper file name. */
internal fun generateWallpaperFileName(): String = "${UUID.randomUUID()}.$WALLPAPER_FILE_EXTENSION"

/**
 * Verifies [file] is a complete image the platform can decode, bounded in memory by a
 * downsampled full decode. Returns null when it decodes or why it was refused.
 */
internal fun checkWallpaperImage(file: File): WallpaperImportFailure? = try {
    val bitmap: Bitmap = decodeImageAtTargetSize(
        file = file,
        targetWidth = WALLPAPER_VALIDATION_MAX_DIMENSION_PX,
        targetHeight = WALLPAPER_VALIDATION_MAX_DIMENSION_PX
    )
    bitmap.recycle()
    null
} catch (_: OutOfMemoryError) {
    WallpaperImportFailure.TOO_LARGE
} catch (_: Exception) {
    WallpaperImportFailure.NOT_AN_IMAGE
}

/** The power-of-two sample size that keeps a decode of [width] x [height] within [WALLPAPER_DECODED_MAX_PIXELS]. */
internal fun wallpaperDecodeSampleSize(width: Int, height: Int): Int {
    var sampleSize: Int = 1
    while (decodedPixels(width = width, height = height, sampleSize = sampleSize) > WALLPAPER_DECODED_MAX_PIXELS) {
        sampleSize *= 2
    }
    return sampleSize
}

private fun decodedPixels(width: Int, height: Int, sampleSize: Int): Long =
    (width / sampleSize).coerceAtLeast(1).toLong() * (height / sampleSize).coerceAtLeast(1).toLong()

/**
 * The largest rectangle of a [imageWidth] x [imageHeight] image with the [screenWidth] x
 * [screenHeight] screen's aspect ratio, centred in the image and at least one pixel wide and tall.
 */
internal fun calculateWallpaperCropHint(imageWidth: Int, imageHeight: Int, screenWidth: Int, screenHeight: Int): Rect {
    val imageAspectComparedToScreen: Int =
        (imageWidth.toLong() * screenHeight).compareTo(screenWidth.toLong() * imageHeight)
    return when {
        imageAspectComparedToScreen > 0 -> {
            val cropWidth: Int = roundProportion(value = imageHeight, numerator = screenWidth, denominator = screenHeight)
                .coerceAtLeast(1L)
                .toInt()
            val left: Int = (imageWidth - cropWidth) / 2
            Rect(left, 0, left + cropWidth, imageHeight)
        }

        imageAspectComparedToScreen < 0 -> {
            val cropHeight: Int = roundProportion(value = imageWidth, numerator = screenHeight, denominator = screenWidth)
                .coerceAtLeast(1L)
                .toInt()
            val top: Int = (imageHeight - cropHeight) / 2
            Rect(0, top, imageWidth, top + cropHeight)
        }

        else -> Rect(0, 0, imageWidth, imageHeight)
    }
}

private fun roundProportion(value: Int, numerator: Int, denominator: Int): Long =
    (value.toLong() * numerator * 2 + denominator) / (2L * denominator)

/**
 * Decodes [source] within Rail's byte, dimension and pixel bounds, applies its EXIF orientation
 * and scales it in one step to [WALLPAPER_MAX_DIMENSION_PX], then re-encodes a fresh JPEG at
 * [target], dropping all source metadata. [requireJpeg] accepts only JPEG sources. Returns null
 * on success or why the image could not be imported.
 */
internal fun normalizeWallpaperImage(source: File, target: File, requireJpeg: Boolean): WallpaperImportFailure? {
    if (!source.isFile) return WallpaperImportFailure.READ_FAILED
    if (source.length() > WALLPAPER_SOURCE_MAX_BYTES) return WallpaperImportFailure.TOO_LARGE
    val bounds: BitmapFactory.Options = readImageBounds(file = source) ?: return WallpaperImportFailure.NOT_AN_IMAGE
    val sourceFailure: WallpaperImportFailure? =
        checkSourceBounds(bounds = bounds, requireJpeg = requireJpeg) ?: checkWallpaperImage(file = source)
    if (sourceFailure != null) return sourceFailure
    return when (val decoding: WallpaperDecoding = decodeOrientedWallpaper(source = source, bounds = bounds)) {
        is WallpaperDecoding.Rejected -> decoding.failure
        is WallpaperDecoding.Decoded -> encodeAndRecycleWallpaper(bitmap = decoding.bitmap, target = target)
    }
}

private fun checkSourceBounds(bounds: BitmapFactory.Options, requireJpeg: Boolean): WallpaperImportFailure? = when {
    requireJpeg && bounds.outMimeType != WALLPAPER_JPEG_MIME_TYPE -> WallpaperImportFailure.NOT_AN_IMAGE

    bounds.outWidth > WALLPAPER_SOURCE_MAX_DIMENSION_PX ||
        bounds.outHeight > WALLPAPER_SOURCE_MAX_DIMENSION_PX ||
        bounds.outWidth.toLong() * bounds.outHeight.toLong() > WALLPAPER_SOURCE_MAX_PIXELS -> WallpaperImportFailure.TOO_LARGE

    else -> null
}

/** A decoded wallpaper bitmap its receiver must recycle, or why there is none. */
private sealed interface WallpaperDecoding {
    class Decoded(val bitmap: Bitmap) : WallpaperDecoding

    data class Rejected(val failure: WallpaperImportFailure) : WallpaperDecoding
}

/** Decodes [source] downsampled for its [bounds], then orients and scales it, recycling the decoded bitmap when that fails. */
private fun decodeOrientedWallpaper(source: File, bounds: BitmapFactory.Options): WallpaperDecoding {
    val options: BitmapFactory.Options = BitmapFactory.Options().apply {
        inSampleSize = wallpaperDecodeSampleSize(width = bounds.outWidth, height = bounds.outHeight)
        inScaled = false
    }
    val decoding: WallpaperDecoding = decodeWallpaper { BitmapFactory.decodeFile(source.absolutePath, options) }
    if (decoding !is WallpaperDecoding.Decoded) return decoding
    val orientation: Int = runCatching {
        source.inputStream().buffered().use(::readExifOrientation)
    }.getOrDefault(ExifInterface.ORIENTATION_NORMAL)
    val orientedDecoding: WallpaperDecoding = decodeWallpaper {
        orientAndScaleWallpaper(bitmap = decoding.bitmap, orientation = orientation)
    }
    if (orientedDecoding is WallpaperDecoding.Rejected) decoding.bitmap.recycle()
    return orientedDecoding
}

/** Runs [decode], reporting a failure or a null bitmap as why the image was refused. */
private inline fun decodeWallpaper(decode: () -> Bitmap?): WallpaperDecoding = try {
    decode()?.let { bitmap: Bitmap -> WallpaperDecoding.Decoded(bitmap = bitmap) }
        ?: WallpaperDecoding.Rejected(failure = WallpaperImportFailure.NOT_AN_IMAGE)
} catch (_: OutOfMemoryError) {
    WallpaperDecoding.Rejected(failure = WallpaperImportFailure.TOO_LARGE)
} catch (_: Exception) {
    WallpaperDecoding.Rejected(failure = WallpaperImportFailure.NOT_AN_IMAGE)
}

private fun encodeAndRecycleWallpaper(bitmap: Bitmap, target: File): WallpaperImportFailure? = try {
    encodeWallpaperJpeg(bitmap = bitmap, target = target)
} catch (_: OutOfMemoryError) {
    WallpaperImportFailure.TOO_LARGE
} finally {
    bitmap.recycle()
}

/** Whether [name] is a single safe wallpaper file name with no path or control character. */
internal fun isSafeThemeWallpaperFileName(name: String): Boolean =
    isSafeFileName(name = name) && name.none { character: Char -> character.isISOControl() }

/** Whether [name] is a safe stored wallpaper file name that is not a temporary file. */
internal fun isStoredWallpaperFileName(name: String): Boolean =
    isSafeThemeWallpaperFileName(name = name) && !name.endsWith(PRIVATE_FILE_TEMP_SUFFIX)

/** Whether [file] is a complete stored wallpaper Rail can read and apply. */
internal fun isUsableWallpaperFile(file: File): Boolean {
    if (!file.isFile || file.length() !in 1..WALLPAPER_STORED_MAX_BYTES) return false
    val bounds: BitmapFactory.Options = readImageBounds(file = file) ?: return false
    if (bounds.outMimeType != WALLPAPER_JPEG_MIME_TYPE) return false
    if (bounds.outWidth !in 1..WALLPAPER_MAX_DIMENSION_PX || bounds.outHeight !in 1..WALLPAPER_MAX_DIMENSION_PX) return false
    return checkWallpaperImage(file = file) == null
}

internal fun readImageBounds(file: File): BitmapFactory.Options? {
    val bounds: BitmapFactory.Options = BitmapFactory.Options().apply { inJustDecodeBounds = true }
    val decoded: Boolean = try {
        BitmapFactory.decodeFile(file.absolutePath, bounds)
        true
    } catch (_: Exception) {
        false
    }
    return bounds.takeIf { decoded && bounds.outWidth > 0 && bounds.outHeight > 0 }
}

private fun orientAndScaleWallpaper(bitmap: Bitmap, orientation: Int): Bitmap {
    val matrix: Matrix? = exifOrientationMatrix(orientation = orientation)
    val swapsAxes: Boolean = isExifOrientationTransposed(orientation = orientation)
    val orientedWidth: Int = if (swapsAxes) bitmap.height else bitmap.width
    val orientedHeight: Int = if (swapsAxes) bitmap.width else bitmap.height
    val maxDimension: Int = maxOf(orientedWidth, orientedHeight)
    val scale: Float = if (maxDimension > WALLPAPER_MAX_DIMENSION_PX) {
        WALLPAPER_MAX_DIMENSION_PX.toFloat() / maxDimension
    } else {
        1f
    }
    if (matrix == null && scale == 1f) return bitmap
    val transform: Matrix = matrix ?: Matrix()
    if (scale != 1f) transform.postScale(scale, scale)
    val result: Bitmap = Bitmap.createBitmap(bitmap, 0, 0, bitmap.width, bitmap.height, transform, true)
    if (result !== bitmap) bitmap.recycle()
    return result
}

/**
 * Encodes [bitmap] into [target] at the best quality that keeps it within [WALLPAPER_STORED_MAX_BYTES].
 * Returns null on success, too large only when every quality is over that limit, or a save failure.
 */
internal fun encodeWallpaperJpeg(bitmap: Bitmap, target: File): WallpaperImportFailure? {
    target.parentFile?.mkdirs()
    val tempFile: File = File(target.parentFile, target.name + PRIVATE_FILE_TEMP_SUFFIX)
    try {
        for (quality: Int in WALLPAPER_JPEG_QUALITIES) {
            tempFile.delete()
            val compressed: Boolean = FileOutputStream(tempFile).use { output: FileOutputStream ->
                bitmap.compress(Bitmap.CompressFormat.JPEG, quality, output)
            }
            if (!compressed || tempFile.length() == 0L) return WallpaperImportFailure.SAVE_FAILED
            if (tempFile.length() <= WALLPAPER_STORED_MAX_BYTES) {
                return if (tempFile.renameTo(target)) null else WallpaperImportFailure.SAVE_FAILED
            }
        }
        return WallpaperImportFailure.TOO_LARGE
    } catch (_: IOException) {
        return WallpaperImportFailure.SAVE_FAILED
    } finally {
        tempFile.delete()
    }
}
