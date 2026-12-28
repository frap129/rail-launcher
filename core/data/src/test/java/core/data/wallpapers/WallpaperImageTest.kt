package core.data.wallpapers

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Rect
import android.media.ExifInterface
import core.data.testing.TEST_SDK
import core.data.testing.createTruncatedJpeg
import core.data.testing.createWallpaperImageFile
import io.mockk.every
import io.mockk.mockk
import java.io.File
import java.io.OutputStream
import java.nio.ByteBuffer
import java.nio.ByteOrder
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

private const val EXIF_TEST_WIDTH: Int = 80
private const val EXIF_TEST_HEIGHT: Int = 40
private const val EXIF_ORIENTED_WIDTH: Int = 40
private const val EXIF_ORIENTED_HEIGHT: Int = 80
private const val PHOTO_WIDTH: Int = 4000
private const val PHOTO_HEIGHT: Int = 3000
private const val STORED_PHOTO_WIDTH: Int = 2560
private const val STORED_PHOTO_HEIGHT: Int = 1920
private const val PIXEL_LIMIT_WIDTH: Int = 8000
private const val PIXEL_LIMIT_HEIGHT: Int = 8001
private const val BMP_HEADER_SIZE: Int = 54
private const val BMP_DIB_HEADER_SIZE: Int = 40
private const val BMP_BYTES_PER_PIXEL: Short = 24
private const val BMP_PLANES: Short = 1
private const val COLOR_CHANNEL_MIDDLE: Int = 127
private const val EIGHT_MEGABYTES: Int = 8 * 1024 * 1024

@RunWith(RobolectricTestRunner::class)
@Config(manifest = Config.NONE, sdk = [TEST_SDK])
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class WallpaperImageTest {
    private val cacheDirectory: File = RuntimeEnvironment.getApplication().cacheDir

    @Test
    fun `rejects a source over the 64 million pixel limit`() {
        val inputSource: File = File(cacheDirectory, "over-pixel-limit.bmp").apply {
            writeBytes(bmpHeader(width = PIXEL_LIMIT_WIDTH, height = PIXEL_LIMIT_HEIGHT))
        }
        val inputTarget: File = File(cacheDirectory, "over-pixel-limit-target.jpg")

        val actualFailure: WallpaperImportFailure? = normalizeWallpaperImage(
            source = inputSource,
            target = inputTarget,
            requireJpeg = false
        )

        assertEquals(WallpaperImportFailure.TOO_LARGE, actualFailure)
        assertFalse(inputTarget.exists())
    }

    @Test
    fun `chooses a decode sample size within sixteen million pixels for a 5119 pixel source`() {
        val actualSampleSize: Int = wallpaperDecodeSampleSize(width = 5119, height = 5119)

        assertEquals(2, actualSampleSize)
    }

    @Test
    fun `stores an ordinary 4000 by 3000 photo at 2560 px`() {
        val inputSource: File = createWallpaperImageFile(
            directory = cacheDirectory,
            fileName = "ordinary-photo.jpg",
            width = PHOTO_WIDTH,
            height = PHOTO_HEIGHT
        )
        val inputTarget: File = File(cacheDirectory, "ordinary-photo-target.jpg")

        assertEquals(1, wallpaperDecodeSampleSize(width = PHOTO_WIDTH, height = PHOTO_HEIGHT))
        val actualFailure: WallpaperImportFailure? = normalizeWallpaperImage(
            source = inputSource,
            target = inputTarget,
            requireJpeg = false
        )

        assertNull(actualFailure)
        val actualBounds: BitmapFactory.Options = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeFile(inputTarget.absolutePath, actualBounds)
        assertEquals(STORED_PHOTO_WIDTH, actualBounds.outWidth)
        assertEquals(STORED_PHOTO_HEIGHT, actualBounds.outHeight)
    }

    @Test
    fun `applies every EXIF orientation to a non-square four-colour image`() {
        val expectedCorners: Map<Int, List<Int>> = mapOf(
            ExifInterface.ORIENTATION_NORMAL to listOf(Color.RED, Color.GREEN, Color.BLUE, Color.YELLOW),
            ExifInterface.ORIENTATION_FLIP_HORIZONTAL to listOf(Color.GREEN, Color.RED, Color.YELLOW, Color.BLUE),
            ExifInterface.ORIENTATION_ROTATE_180 to listOf(Color.YELLOW, Color.BLUE, Color.GREEN, Color.RED),
            ExifInterface.ORIENTATION_FLIP_VERTICAL to listOf(Color.BLUE, Color.YELLOW, Color.RED, Color.GREEN)
        )
        val expectedTransposedCorners: Map<Int, List<Int>> = mapOf(
            ExifInterface.ORIENTATION_TRANSPOSE to listOf(Color.RED, Color.BLUE, Color.GREEN, Color.YELLOW),
            ExifInterface.ORIENTATION_ROTATE_90 to listOf(Color.BLUE, Color.RED, Color.YELLOW, Color.GREEN),
            ExifInterface.ORIENTATION_TRANSVERSE to listOf(Color.YELLOW, Color.GREEN, Color.BLUE, Color.RED),
            ExifInterface.ORIENTATION_ROTATE_270 to listOf(Color.GREEN, Color.YELLOW, Color.RED, Color.BLUE)
        )

        expectedCorners.forEach { (orientation: Int, corners: List<Int>) ->
            assertOriented(orientation = orientation, width = EXIF_TEST_WIDTH, height = EXIF_TEST_HEIGHT, corners = corners)
        }
        expectedTransposedCorners.forEach { (orientation: Int, corners: List<Int>) ->
            assertOriented(orientation = orientation, width = EXIF_ORIENTED_WIDTH, height = EXIF_ORIENTED_HEIGHT, corners = corners)
        }
    }

    @Test
    fun `reports a wallpaper that cannot be written or moved into place as a save failure`() {
        val inputSource: File = createWallpaperImageFile(directory = cacheDirectory, fileName = "unsaved-source.jpg")
        val inputBlockedDirectory: File = File(cacheDirectory, "blocked-directory").apply { writeText("not a directory") }
        val inputBlockedTarget: File = File(cacheDirectory, "blocked-target.jpg").apply { File(this, "child").mkdirs() }

        val actualWriteFailure: WallpaperImportFailure? =
            normalizeWallpaperImage(source = inputSource, target = File(inputBlockedDirectory, "target.jpg"), requireJpeg = false)
        val actualMoveFailure: WallpaperImportFailure? =
            normalizeWallpaperImage(source = inputSource, target = inputBlockedTarget, requireJpeg = false)

        assertEquals(WallpaperImportFailure.SAVE_FAILED, actualWriteFailure)
        assertEquals(WallpaperImportFailure.SAVE_FAILED, actualMoveFailure)
        assertFalse(File(cacheDirectory, "blocked-target.jpg.tmp").exists())
    }

    @Test
    fun `lowers the quality until the wallpaper is at most 8 MB`() {
        val inputTarget: File = File(cacheDirectory, "quality-fallback.jpg")
        val mockBitmap: Bitmap = createSizedBitmapMock(sizes = mapOf(85 to EIGHT_MEGABYTES + 1, 70 to EIGHT_MEGABYTES))

        val actualFailure: WallpaperImportFailure? = encodeWallpaperJpeg(bitmap = mockBitmap, target = inputTarget)

        assertNull(actualFailure)
        assertEquals(EIGHT_MEGABYTES.toLong(), inputTarget.length())
    }

    @Test
    fun `reports a wallpaper over 8 MB at every quality as too large`() {
        val inputTarget: File = File(cacheDirectory, "always-oversized.jpg")
        val mockBitmap: Bitmap =
            createSizedBitmapMock(sizes = listOf(85, 70, 55).associateWith { EIGHT_MEGABYTES + 1 })

        val actualFailure: WallpaperImportFailure? = encodeWallpaperJpeg(bitmap = mockBitmap, target = inputTarget)

        assertEquals(WallpaperImportFailure.TOO_LARGE, actualFailure)
        assertFalse(inputTarget.exists())
        assertFalse(File(cacheDirectory, "always-oversized.jpg.tmp").exists())
    }

    @Test
    fun `reports an image the platform cannot encode as a save failure`() {
        val mockBitmap: Bitmap = mockk { every { compress(any(), any(), any()) } returns false }

        val actualFailure: WallpaperImportFailure? =
            encodeWallpaperJpeg(bitmap = mockBitmap, target = File(cacheDirectory, "not-encoded.jpg"))

        assertEquals(WallpaperImportFailure.SAVE_FAILED, actualFailure)
    }

    @Test
    fun `rejects a truncated JPEG with a valid header`() {
        val inputSource: File = createTruncatedJpeg(directory = cacheDirectory)
        val inputTarget: File = File(cacheDirectory, "truncated-target.jpg")

        val actualFailure: WallpaperImportFailure? = normalizeWallpaperImage(
            source = inputSource,
            target = inputTarget,
            requireJpeg = false
        )

        assertEquals(WallpaperImportFailure.NOT_AN_IMAGE, actualFailure)
        assertFalse(inputTarget.exists())
        assertFalse(isUsableWallpaperFile(file = inputSource))
    }

    @Test
    fun `crops a wider image to its full height with the screen shape`() {
        val actualCrop: Rect = calculateWallpaperCropHint(
            imageWidth = 1200,
            imageHeight = 1600,
            screenWidth = 1080,
            screenHeight = 2400
        )

        assertEquals(Rect(240, 0, 960, 1600), actualCrop)
    }

    @Test
    fun `crops a narrower image to its full width with the screen shape`() {
        val actualCrop: Rect = calculateWallpaperCropHint(
            imageWidth = 720,
            imageHeight = 2000,
            screenWidth = 1080,
            screenHeight = 2400
        )

        assertEquals(Rect(0, 200, 720, 1800), actualCrop)
    }

    @Test
    fun `keeps a same-shaped image whole`() {
        val actualCrop: Rect = calculateWallpaperCropHint(
            imageWidth = 540,
            imageHeight = 1200,
            screenWidth = 1080,
            screenHeight = 2400
        )

        assertEquals(Rect(0, 0, 540, 1200), actualCrop)
    }

    @Test
    fun `crops a very wide image to a non-empty centred strip`() {
        val actualCrop: Rect = calculateWallpaperCropHint(
            imageWidth = 2560,
            imageHeight = 1200,
            screenWidth = 1080,
            screenHeight = 2400
        )

        assertEquals(Rect(1010, 0, 1550, 1200), actualCrop)
    }

    @Test
    fun `crops a very tall image to a non-empty centred strip`() {
        val actualCrop: Rect = calculateWallpaperCropHint(
            imageWidth = 100,
            imageHeight = 10_000,
            screenWidth = 1080,
            screenHeight = 2400
        )

        assertEquals(Rect(0, 4889, 100, 5111), actualCrop)
    }

    @Test
    fun `keeps a single-pixel image crop non-empty`() {
        val actualCrop: Rect = calculateWallpaperCropHint(
            imageWidth = 1,
            imageHeight = 1,
            screenWidth = 1080,
            screenHeight = 2400
        )

        assertEquals(Rect(0, 0, 1, 1), actualCrop)
    }

    @Test
    fun `rounds an odd-pixel crop to the nearest pixel`() {
        val actualCrop: Rect = calculateWallpaperCropHint(
            imageWidth = 101,
            imageHeight = 101,
            screenWidth = 37,
            screenHeight = 50
        )

        assertEquals(Rect(13, 0, 88, 101), actualCrop)
    }

    /** Asserts a source with [orientation] is stored at [width] x [height] with [corners] from top left to bottom right. */
    private fun assertOriented(orientation: Int, width: Int, height: Int, corners: List<Int>) {
        val inputSource: File = createFourColourJpeg(
            file = File(cacheDirectory, "oriented-photo-$orientation.jpg"),
            width = EXIF_TEST_WIDTH,
            height = EXIF_TEST_HEIGHT,
            orientation = orientation
        )
        val inputTarget: File = File(cacheDirectory, "oriented-photo-$orientation-target.jpg")
        assertNull(normalizeWallpaperImage(source = inputSource, target = inputTarget, requireJpeg = false))
        val actualBitmap: Bitmap = requireNotNull(BitmapFactory.decodeFile(inputTarget.absolutePath))
        assertEquals("Width for orientation $orientation", width, actualBitmap.width)
        assertEquals("Height for orientation $orientation", height, actualBitmap.height)
        val actualCorners: List<Int> = listOf(1, 3).flatMap { row: Int ->
            listOf(1, 3).map { column: Int -> nearestCornerColor(color = actualBitmap.getPixel(width * column / 4, height * row / 4)) }
        }
        assertEquals("Corners for orientation $orientation", corners, actualCorners)
    }

    /** The pure colour JPEG compression kept [color] close to. */
    private fun nearestCornerColor(color: Int): Int = Color.rgb(
        if (Color.red(color) > COLOR_CHANNEL_MIDDLE) 255 else 0,
        if (Color.green(color) > COLOR_CHANNEL_MIDDLE) 255 else 0,
        if (Color.blue(color) > COLOR_CHANNEL_MIDDLE) 255 else 0
    )

    /** A bitmap whose JPEG at each quality in [sizes] holds that many bytes. */
    private fun createSizedBitmapMock(sizes: Map<Int, Int>): Bitmap {
        val mockBitmap: Bitmap = mockk()
        every { mockBitmap.compress(Bitmap.CompressFormat.JPEG, any(), any()) } answers {
            thirdArg<OutputStream>().write(ByteArray(sizes.getValue(secondArg())))
            true
        }
        return mockBitmap
    }

    private fun createFourColourJpeg(file: File, width: Int, height: Int, orientation: Int): File {
        val inputBitmap: Bitmap = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
        val canvas: Canvas = Canvas(inputBitmap)
        listOf(Color.RED, Color.GREEN, Color.BLUE, Color.YELLOW).forEachIndexed { index: Int, color: Int ->
            val left: Float = index % 2 * width / 2f
            val top: Float = index / 2 * height / 2f
            canvas.drawRect(left, top, left + width / 2f, top + height / 2f, Paint().apply { this.color = color })
        }
        file.outputStream().use { output -> inputBitmap.compress(Bitmap.CompressFormat.JPEG, 100, output) }
        inputBitmap.recycle()
        val exif: ExifInterface = ExifInterface(file.absolutePath)
        exif.setAttribute(ExifInterface.TAG_ORIENTATION, orientation.toString())
        exif.saveAttributes()
        return file
    }

    private fun bmpHeader(width: Int, height: Int): ByteArray = ByteBuffer.allocate(BMP_HEADER_SIZE).order(ByteOrder.LITTLE_ENDIAN).apply {
        put('B'.code.toByte())
        put('M'.code.toByte())
        putInt(BMP_HEADER_SIZE)
        putInt(0)
        putInt(BMP_HEADER_SIZE)
        putInt(BMP_DIB_HEADER_SIZE)
        putInt(width)
        putInt(height)
        putShort(BMP_PLANES)
        putShort(BMP_BYTES_PER_PIXEL)
        putInt(0)
        putInt(0)
        putInt(0)
        putInt(0)
        putInt(0)
        putInt(0)
    }.array()
}
