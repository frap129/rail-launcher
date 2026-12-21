package core.data.images

import android.graphics.Bitmap
import android.graphics.ImageDecoder
import android.util.Size
import core.util.bitmapSampleSize
import java.io.File

/**
 * Decodes [file] completely at a power-of-two sample size fitting [targetWidth] x [targetHeight].
 * Throws when [file] is incomplete or cannot be decoded.
 */
fun decodeImageAtTargetSize(file: File, targetWidth: Int, targetHeight: Int): Bitmap {
    // ImageDecoder cannot open a File source under Robolectric, so pass the bytes instead.
    return ImageDecoder.decodeBitmap(ImageDecoder.createSource(file.readBytes())) {
            decoder: ImageDecoder,
            info: ImageDecoder.ImageInfo,
            _: ImageDecoder.Source
        ->
        decoder.allocator = ImageDecoder.ALLOCATOR_SOFTWARE
        val size: Size = info.size
        decoder.setTargetSampleSize(
            bitmapSampleSize(
                width = size.width,
                height = size.height,
                targetWidth = targetWidth,
                targetHeight = targetHeight,
                mustFitBothDimensions = false
            )
        )
    }
}
