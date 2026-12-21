package core.data.testing

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Color
import core.data.files.PrivateAssetDirectory
import core.data.themes.ThemeWallpaper
import core.data.wallpapers.IThemeWallpaperStore
import core.data.wallpapers.IThemeWallpaperStoreImpl
import core.data.wallpapers.IWallpaperSource
import core.data.wallpapers.THEME_WALLPAPER_DRAFT_DIRECTORY
import core.data.wallpapers.WallpaperImportResult
import core.data.wallpapers.WallpaperTarget
import io.mockk.Runs
import io.mockk.coEvery
import io.mockk.every
import io.mockk.just
import io.mockk.mockk
import java.io.File
import java.io.FileOutputStream
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope

/** A stored wallpaper file name the Theme tests use. */
const val TEST_WALLPAPER_STORED_NAME: String = "11111111-1111-4111-8111-111111111111.jpg"

/** A draft wallpaper file name the Theme editor tests use. */
const val TEST_WALLPAPER_DRAFT_NAME: String = "22222222-2222-4222-8222-222222222222.jpg"

/** The private directory Rail stores Theme wallpapers in. */
fun privateWallpaperDirectory(context: Context): File = PrivateAssetDirectory.WALLPAPERS.liveDirectory(context)

/** The files Rail stores in its private wallpaper directory. */
fun privateWallpaperFiles(context: Context): List<File> = privateWallpaperDirectory(context = context).listFiles()?.toList().orEmpty()

/** The cache directory the Theme editor keeps draft wallpapers in. */
fun privateWallpaperDraftDirectory(context: Context): File = File(context.cacheDir, THEME_WALLPAPER_DRAFT_DIRECTORY)

/** Writes a draft wallpaper file named [TEST_WALLPAPER_DRAFT_NAME] in [directory] with [content]. */
fun createWallpaperDraftFile(directory: File, content: String = "draft"): File {
    directory.mkdirs()
    return File(directory, TEST_WALLPAPER_DRAFT_NAME).apply { writeText(content) }
}

/** Writes a [width] x [height] image of [color] as [fileName] in [directory]. */
fun createWallpaperImageFile(
    directory: File,
    fileName: String = "wallpaper-source.jpg",
    width: Int = 64,
    height: Int = 64,
    color: Int = Color.RED,
    format: Bitmap.CompressFormat = Bitmap.CompressFormat.JPEG
): File {
    directory.mkdirs()
    val bitmap: Bitmap = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888).apply { eraseColor(color) }
    val file: File = File(directory, fileName)
    file.outputStream().use { output: FileOutputStream -> bitmap.compress(format, 100, output) }
    bitmap.recycle()
    return file
}

/** Writes a JPEG with a complete header and a cut-off body as [fileName] in [directory]. */
fun createTruncatedJpeg(directory: File, fileName: String = "truncated.jpg"): File {
    val fullFile: File = createWallpaperImageFile(directory = directory, fileName = "full-$fileName", width = 256, height = 192)
    val bytes: ByteArray = fullFile.readBytes()
    fullFile.delete()
    val scanStart: Int = bytes.indexOfSequence(sequence = byteArrayOf(0xFF.toByte(), 0xDA.toByte()))
    require(scanStart >= 0) { "Expected a JPEG scan header" }
    val scanHeaderLength: Int = ((bytes[scanStart + 2].toInt() and 0xFF) shl 8) or (bytes[scanStart + 3].toInt() and 0xFF)
    val scanDataStart: Int = scanStart + 2 + scanHeaderLength
    val truncated: File = File(directory, fileName)
    truncated.writeBytes(bytes.copyOf(scanDataStart + (bytes.size - scanDataStart) / 2))
    return truncated
}

private fun ByteArray.indexOfSequence(sequence: ByteArray): Int = (0..size - sequence.size).firstOrNull { index: Int ->
    sequence.indices.all { offset: Int -> this[index + offset] == sequence[offset] }
} ?: -1

/** A decoded color of the wallpaper image [file] at its center. */
fun wallpaperCenterColor(file: File): Int {
    val bitmap: Bitmap = requireNotNull(BitmapFactory.decodeFile(file.absolutePath))
    return bitmap.getPixel(bitmap.width / 2, bitmap.height / 2)
}

/** A real [IThemeWallpaperStore] over [context]'s private files, reading providers on [scope] and [dispatcher]. */
fun createThemeWallpaperStore(
    context: Context,
    dispatcher: CoroutineDispatcher,
    scope: CoroutineScope = CoroutineScope(dispatcher),
    currentTimeMillis: () -> Long = System::currentTimeMillis
): IThemeWallpaperStore = IThemeWallpaperStoreImpl(
    context = context,
    scope = scope,
    dispatcher = dispatcher,
    currentTimeMillis = currentTimeMillis
)

/** A MockK [IThemeWallpaperStore] returning [importResult], [file] and [persistFile] for what tests need. */
fun createThemeWallpaperStoreMock(
    importResult: WallpaperImportResult = WallpaperImportResult.Imported(TEST_WALLPAPER_DRAFT_NAME),
    file: (ThemeWallpaper) -> File? = { null },
    usableFile: (ThemeWallpaper) -> File? = { wallpaper: ThemeWallpaper -> file(wallpaper) },
    persistFile: (File) -> ThemeWallpaper.Stored? = { ThemeWallpaper.Stored(TEST_WALLPAPER_STORED_NAME) }
): IThemeWallpaperStore {
    val mockThemeWallpaperStore: IThemeWallpaperStore = mockk()
    coEvery { mockThemeWallpaperStore.importPickedImage(any()) } returns importResult
    every { mockThemeWallpaperStore.file(any()) } answers { file(firstArg()) }
    coEvery { mockThemeWallpaperStore.usableFile(any()) } answers { usableFile(firstArg()) }
    coEvery { mockThemeWallpaperStore.persistFile(any()) } answers { persistFile(firstArg()) }
    coEvery { mockThemeWallpaperStore.deleteStored(any()) } just Runs
    every { mockThemeWallpaperStore.retainDraft(any()) } just Runs
    every { mockThemeWallpaperStore.deleteDraft(any()) } just Runs
    coEvery { mockThemeWallpaperStore.pruneStored(any()) } just Runs
    return mockThemeWallpaperStore
}

/** A MockK [IWallpaperSource] returning [result] for every target. */
fun createWallpaperSourceMock(result: Boolean = true): IWallpaperSource = createWallpaperSourceRecording(result = result) { _, _ -> }

/** A MockK [IWallpaperSource] reporting each [setWallpaper] call to [onSet] and returning [result]. */
fun createWallpaperSourceRecording(result: Boolean = true, onSet: (File, WallpaperTarget) -> Unit): IWallpaperSource {
    val mockWallpaperSource: IWallpaperSource = mockk()
    coEvery { mockWallpaperSource.setWallpaper(any(), any()) } answers {
        onSet(firstArg(), secondArg())
        result
    }
    return mockWallpaperSource
}
