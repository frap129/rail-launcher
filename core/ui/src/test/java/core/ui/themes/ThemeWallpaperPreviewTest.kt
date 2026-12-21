package core.ui.themes

import android.content.Context
import android.graphics.Bitmap
import androidx.compose.material3.Text
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.ComposeContentTestRule
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import core.data.testing.TEST_SDK
import core.data.testing.TimberLogRecorder
import core.data.testing.createTruncatedJpeg
import core.data.testing.createWallpaperImageFile
import core.ui.testing.UI_WAIT_TIMEOUT_MILLIS
import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

private const val SOURCE_WIDTH: Int = 400
private const val SOURCE_HEIGHT: Int = 300
private const val TARGET_WIDTH: Int = 100
private const val TARGET_HEIGHT: Int = 100
private const val EXPECTED_DECODED_WIDTH: Int = 100
private const val EXPECTED_DECODED_HEIGHT: Int = 75

@RunWith(RobolectricTestRunner::class)
@Config(manifest = Config.NONE, sdk = [TEST_SDK])
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class ThemeWallpaperPreviewTest {
    @get:Rule
    val composeRule: ComposeContentTestRule = createComposeRule()

    @Test
    fun `decodes a wallpaper downsampled for the preview`() {
        val inputFile: File = createWallpaperImageFile(
            directory = RuntimeEnvironment.getApplication().cacheDir,
            fileName = "preview-decode.png",
            width = SOURCE_WIDTH,
            height = SOURCE_HEIGHT
        )
        val actualBitmap: Bitmap? = decodeDownsampledWallpaper(
            file = inputFile,
            targetWidth = TARGET_WIDTH,
            targetHeight = TARGET_HEIGHT
        )
        assertEquals(EXPECTED_DECODED_WIDTH, actualBitmap?.width)
        assertEquals(EXPECTED_DECODED_HEIGHT, actualBitmap?.height)
    }

    @Test
    fun `reports a missing or corrupt wallpaper as unavailable`() {
        val inputDirectory: File = RuntimeEnvironment.getApplication().cacheDir
        val inputCorrupt: File = File(inputDirectory, "corrupt-preview.jpg").apply { writeText("not an image") }
        assertEquals(
            ThemeWallpaperPreview.Unavailable,
            loadWallpaperPreview(file = File(inputDirectory, "missing.jpg"), targetWidth = TARGET_WIDTH, targetHeight = TARGET_HEIGHT)
        )
        assertEquals(
            ThemeWallpaperPreview.Unavailable,
            loadWallpaperPreview(file = inputCorrupt, targetWidth = TARGET_WIDTH, targetHeight = TARGET_HEIGHT)
        )
    }

    @Test
    fun `logs a wallpaper that cannot be decoded without its name`() {
        val inputCorrupt: File = File(RuntimeEnvironment.getApplication().cacheDir, "private-wallpaper.jpg").apply {
            writeText("not an image")
        }
        val recorder: TimberLogRecorder = TimberLogRecorder()

        recorder.record {
            loadWallpaperPreview(file = inputCorrupt, targetWidth = TARGET_WIDTH, targetHeight = TARGET_HEIGHT)
        }

        recorder.assertLoggedWithout("private-wallpaper", inputCorrupt.parent.orEmpty())
    }

    @Test
    fun `reports a truncated JPEG preview as unavailable`() {
        val inputTruncated: File = createTruncatedJpeg(directory = RuntimeEnvironment.getApplication().cacheDir)

        val actualPreview: ThemeWallpaperPreview = loadWallpaperPreview(
            file = inputTruncated,
            targetWidth = TARGET_WIDTH,
            targetHeight = TARGET_HEIGHT
        )

        assertEquals(ThemeWallpaperPreview.Unavailable, actualPreview)
    }

    @Test
    fun `remembers unavailable when a wallpaper is expected but its file is missing`() {
        composeRule.setContent {
            val actualPreview: ThemeWallpaperPreview = rememberThemeWallpaperPreview(file = null, hasWallpaper = true)
            Text(text = actualPreview::class.java.simpleName)
        }

        waitForPreviewType(typeName = "Unavailable")
    }

    @Test
    fun `loads a wallpaper preview ready with its bitmap`() {
        val inputFile: File = createWallpaperImageFile(
            directory = RuntimeEnvironment.getApplication().cacheDir,
            fileName = "preview-ready.png",
            width = SOURCE_WIDTH,
            height = SOURCE_HEIGHT
        )
        val actualPreview: ThemeWallpaperPreview = loadWallpaperPreview(
            file = inputFile,
            targetWidth = TARGET_WIDTH,
            targetHeight = TARGET_HEIGHT
        )
        assertTrue(actualPreview is ThemeWallpaperPreview.Ready)
        val actualReady: ThemeWallpaperPreview.Ready = actualPreview as ThemeWallpaperPreview.Ready
        assertEquals(EXPECTED_DECODED_WIDTH, actualReady.bitmap.width)
        assertEquals(EXPECTED_DECODED_HEIGHT, actualReady.bitmap.height)
    }

    @Test
    fun `remembers no wallpaper, a ready wallpaper and an unavailable corrupt wallpaper`() {
        val inputContext: Context = RuntimeEnvironment.getApplication()
        val inputHealthy: File = createWallpaperImageFile(
            directory = inputContext.cacheDir,
            fileName = "preview-remember-healthy.png",
            width = SOURCE_WIDTH,
            height = SOURCE_HEIGHT
        )
        val inputCorrupt: File = File(inputContext.cacheDir, "preview-remember-corrupt.jpg").apply {
            writeText("not an image")
        }
        val inputFileState: MutableState<File?> = mutableStateOf(null)
        composeRule.setContent {
            val actualPreview: ThemeWallpaperPreview = rememberThemeWallpaperPreview(
                file = inputFileState.value,
                hasWallpaper =
                inputFileState.value != null
            )
            Text(text = actualPreview::class.java.simpleName)
        }
        waitForPreviewType(typeName = "None")
        composeRule.runOnIdle { inputFileState.value = inputHealthy }
        waitForPreviewType(typeName = "Ready")
        composeRule.runOnIdle { inputFileState.value = inputCorrupt }
        waitForPreviewType(typeName = "Unavailable")
    }

    private fun waitForPreviewType(typeName: String) {
        composeRule.waitUntil(timeoutMillis = UI_WAIT_TIMEOUT_MILLIS) {
            runCatching { composeRule.onNodeWithText(typeName).assertIsDisplayed() }.isSuccess
        }
    }
}
