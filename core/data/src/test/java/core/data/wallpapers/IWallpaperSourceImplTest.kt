package core.data.wallpapers

import android.app.WallpaperManager
import android.content.Context
import android.content.ContextWrapper
import android.graphics.Rect
import core.data.testing.TEST_SDK
import core.data.testing.createWallpaperImageFile
import java.io.File
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import org.robolectric.shadows.ShadowWallpaperManager

@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
@Config(manifest = Config.NONE, sdk = [TEST_SDK], qualifiers = "w360dp-h800dp-mdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class IWallpaperSourceImplTest {
    private val context: Context = RuntimeEnvironment.getApplication()
    private val manager: WallpaperManager = WallpaperManager.getInstance(context)
    private val shadowManager: ShadowWallpaperManager = shadowOf(manager)
    private val source: IWallpaperSource = IWallpaperSourceImpl(context = context, dispatcher = UnconfinedTestDispatcher())
    private val inputFile: File by lazy { createWallpaperImageFile(directory = context.cacheDir, width = 32, height = 32) }
    private val mockContextWithoutDisplay: Context = object : ContextWrapper(context) {
        override fun getApplicationContext(): Context = this

        override fun getSystemService(name: String): Any? = if (name == Context.DISPLAY_SERVICE) null else super.getSystemService(name)
    }
    private val expectedSquareCropHint: Rect = Rect(9, 0, 23, 32)

    @Before
    fun allowWallpapers() {
        shadowManager.setIsWallpaperSupported(true)
        shadowManager.setIsSetWallpaperAllowed(true)
    }

    @Test
    fun `sets the wallpaper on Home only`() = runTest {
        val actualResult: Boolean = source.setWallpaper(file = inputFile, target = WallpaperTarget.HOME)
        assertTrue(actualResult)
        assertNotNull(shadowManager.getBitmap(WallpaperManager.FLAG_SYSTEM))
        assertNull(shadowManager.getBitmap(WallpaperManager.FLAG_LOCK))
        assertEquals(expectedSquareCropHint, shadowManager.getVisibleCropHint(WallpaperManager.FLAG_SYSTEM))
        assertNull(shadowManager.getVisibleCropHint(WallpaperManager.FLAG_LOCK))
    }

    @Test
    fun `sets the wallpaper on both screens`() = runTest {
        val actualResult: Boolean = source.setWallpaper(file = inputFile, target = WallpaperTarget.BOTH)
        assertTrue(actualResult)
        assertNotNull(shadowManager.getBitmap(WallpaperManager.FLAG_SYSTEM))
        assertNotNull(shadowManager.getBitmap(WallpaperManager.FLAG_LOCK))
        assertEquals(expectedSquareCropHint, shadowManager.getVisibleCropHint(WallpaperManager.FLAG_SYSTEM))
        assertEquals(expectedSquareCropHint, shadowManager.getVisibleCropHint(WallpaperManager.FLAG_LOCK))
    }

    @Test
    fun `applies the wallpaper without a crop hint when the display mode is unavailable`() = runTest {
        val sourceWithoutDisplay: IWallpaperSource = IWallpaperSourceImpl(
            context = mockContextWithoutDisplay,
            dispatcher = UnconfinedTestDispatcher()
        )

        val actualResult: Boolean = sourceWithoutDisplay.setWallpaper(file = inputFile, target = WallpaperTarget.HOME)

        assertTrue(actualResult)
        assertNotNull(shadowManager.getBitmap(WallpaperManager.FLAG_SYSTEM))
        assertNull(shadowManager.getVisibleCropHint(WallpaperManager.FLAG_SYSTEM))
    }

    @Test
    fun `passes a centred screen-shaped crop hint for a wide wallpaper`() = runTest {
        val inputWideFile: File = createWallpaperImageFile(
            directory = context.cacheDir,
            fileName = "wide.jpg",
            width = 1200,
            height = 1600
        )
        val expectedCropHint: Rect = Rect(240, 0, 960, 1600)

        val actualResult: Boolean = source.setWallpaper(file = inputWideFile, target = WallpaperTarget.BOTH)

        assertTrue(actualResult)
        assertEquals(expectedCropHint, shadowManager.getVisibleCropHint(WallpaperManager.FLAG_SYSTEM))
        assertEquals(expectedCropHint, shadowManager.getVisibleCropHint(WallpaperManager.FLAG_LOCK))
    }

    @Test
    fun `reports failure when wallpaper is unsupported or disallowed`() = runTest {
        shadowManager.setIsWallpaperSupported(false)
        assertFalse(source.setWallpaper(file = inputFile, target = WallpaperTarget.BOTH))
        shadowManager.setIsWallpaperSupported(true)
        shadowManager.setIsSetWallpaperAllowed(false)
        assertFalse(source.setWallpaper(file = inputFile, target = WallpaperTarget.BOTH))
    }

    @Test
    fun `reports failure when the image cannot be read`() = runTest {
        val actualResult: Boolean = source.setWallpaper(
            file = File(context.cacheDir, "missing.jpg"),
            target = WallpaperTarget.HOME
        )
        assertFalse(actualResult)
    }
}
