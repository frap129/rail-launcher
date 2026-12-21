package core.data.images

import android.graphics.Bitmap
import android.graphics.Matrix
import android.media.ExifInterface
import java.io.InputStream

/** The EXIF orientation [input] records, or [ExifInterface.ORIENTATION_NORMAL] when it has none or cannot be read. */
internal fun readExifOrientation(input: InputStream): Int = runCatching {
    ExifInterface(input).getAttributeInt(ExifInterface.TAG_ORIENTATION, ExifInterface.ORIENTATION_NORMAL)
}.getOrDefault(ExifInterface.ORIENTATION_NORMAL)

/** The transform [orientation] applies to an upright image, or null when it needs none. */
internal fun exifOrientationMatrix(orientation: Int): Matrix? = when (orientation) {
    ExifInterface.ORIENTATION_FLIP_HORIZONTAL -> Matrix().apply { setScale(-1f, 1f) }

    ExifInterface.ORIENTATION_ROTATE_180 -> Matrix().apply { setRotate(180f) }

    ExifInterface.ORIENTATION_FLIP_VERTICAL -> Matrix().apply { setScale(1f, -1f) }

    ExifInterface.ORIENTATION_TRANSPOSE -> Matrix().apply {
        setRotate(90f)
        postScale(-1f, 1f)
    }

    ExifInterface.ORIENTATION_ROTATE_90 -> Matrix().apply { setRotate(90f) }

    ExifInterface.ORIENTATION_TRANSVERSE -> Matrix().apply {
        setRotate(-90f)
        postScale(-1f, 1f)
    }

    ExifInterface.ORIENTATION_ROTATE_270 -> Matrix().apply { setRotate(-90f) }

    else -> null
}

/** Whether [orientation] swaps width and height. */
internal fun isExifOrientationTransposed(orientation: Int): Boolean = when (orientation) {
    ExifInterface.ORIENTATION_TRANSPOSE, ExifInterface.ORIENTATION_ROTATE_90,
    ExifInterface.ORIENTATION_TRANSVERSE, ExifInterface.ORIENTATION_ROTATE_270 -> true

    else -> false
}

/** Applies [orientation] to this image; returns this bitmap when it is already upright. */
internal fun Bitmap.applyExifOrientation(orientation: Int): Bitmap {
    val matrix: Matrix = exifOrientationMatrix(orientation) ?: return this
    val oriented: Bitmap = Bitmap.createBitmap(this, 0, 0, width, height, matrix, true)
    if (oriented !== this) {
        recycle()
    }
    return oriented
}
