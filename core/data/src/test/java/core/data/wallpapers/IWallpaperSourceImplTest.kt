package core.data.wallpapers

import android.app.WallpaperManager
import android.content.Context
import core.data.testing.TEST_SDK
import core.data.testing.createWallpaperImageFile
import java.io.File
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.runTest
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
@Config(manifest = Config.NONE, sdk = [TEST_SDK])
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class IWallpaperSourceImplTest {
    private val context: Context = RuntimeEnvironment.getApplication()
    private val manager: WallpaperManager = WallpaperManager.getInstance(context)
    private val shadowManager: ShadowWallpaperManager = shadowOf(manager)
    private val source: IWallpaperSource = IWallpaperSourceImpl(context = context, dispatcher = UnconfinedTestDispatcher())
    private val inputFile: File by lazy { createWallpaperImageFile(directory = context.cacheDir, width = 32, height = 32) }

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
    }

    @Test
    fun `sets the wallpaper on both screens`() = runTest {
        val actualResult: Boolean = source.setWallpaper(file = inputFile, target = WallpaperTarget.BOTH)
        assertTrue(actualResult)
        assertNotNull(shadowManager.getBitmap(WallpaperManager.FLAG_SYSTEM))
        assertNotNull(shadowManager.getBitmap(WallpaperManager.FLAG_LOCK))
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
