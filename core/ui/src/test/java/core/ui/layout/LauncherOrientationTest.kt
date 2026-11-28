package core.ui.layout

import android.content.pm.ActivityInfo
import core.data.testing.TEST_SDK
import core.data.testing.TEST_SDK_36
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [TEST_SDK])
class LauncherOrientationTest {
    @Test
    fun `locks phone-sized screens to portrait`() {
        val inputSmallestScreenWidthDp: Int = 411
        val expectedRequestedOrientation: Int = ActivityInfo.SCREEN_ORIENTATION_PORTRAIT
        val actualRequestedOrientation: Int = resolveRequestedOrientation(
            smallestScreenWidthDp = inputSmallestScreenWidthDp,
            rotateHome = null,
            sdkInt = TEST_SDK
        )
        assertEquals(expectedRequestedOrientation, actualRequestedOrientation)
    }

    @Test
    fun `lets tablet-sized screens follow system rotation`() {
        val inputSmallestScreenWidthDp: Int = 600
        val expectedRequestedOrientation: Int = ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED
        val actualRequestedOrientation: Int = resolveRequestedOrientation(
            smallestScreenWidthDp = inputSmallestScreenWidthDp,
            rotateHome = null,
            sdkInt = TEST_SDK
        )
        assertEquals(expectedRequestedOrientation, actualRequestedOrientation)
    }

    @Test
    fun `honors Rotate Home on a phone-sized screen`() {
        val inputSmallestScreenWidthDp: Int = 411
        val expectedRequestedOrientation: Int = ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED
        val actualRequestedOrientation: Int = resolveRequestedOrientation(
            smallestScreenWidthDp = inputSmallestScreenWidthDp,
            rotateHome = true,
            sdkInt = TEST_SDK
        )
        assertEquals(expectedRequestedOrientation, actualRequestedOrientation)
    }

    @Test
    fun `locks Android 15 large screens to portrait when Rotate Home is off`() {
        val inputSmallestScreenWidthDp: Int = 600
        val expectedRequestedOrientation: Int = ActivityInfo.SCREEN_ORIENTATION_PORTRAIT
        val actualRequestedOrientation: Int = resolveRequestedOrientation(
            smallestScreenWidthDp = inputSmallestScreenWidthDp,
            rotateHome = false,
            sdkInt = TEST_SDK
        )
        assertEquals(expectedRequestedOrientation, actualRequestedOrientation)
    }

    @Test
    fun `allows rotation on Android 16 large screens when Rotate Home is off`() {
        val inputSmallestScreenWidthDp: Int = 600
        val expectedRequestedOrientation: Int = ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED
        val actualRequestedOrientation: Int = resolveRequestedOrientation(
            smallestScreenWidthDp = inputSmallestScreenWidthDp,
            rotateHome = false,
            sdkInt = TEST_SDK_36
        )
        assertEquals(expectedRequestedOrientation, actualRequestedOrientation)
    }

    @Test
    fun `locks Android 16 phone-sized screens to portrait when Rotate Home is off`() {
        val inputSmallestScreenWidthDp: Int = 411
        val expectedRequestedOrientation: Int = ActivityInfo.SCREEN_ORIENTATION_PORTRAIT
        val actualRequestedOrientation: Int = resolveRequestedOrientation(
            smallestScreenWidthDp = inputSmallestScreenWidthDp,
            rotateHome = false,
            sdkInt = TEST_SDK_36
        )
        assertEquals(expectedRequestedOrientation, actualRequestedOrientation)
    }

    @Test
    fun `forces rotation on Android 16 large screens`() {
        val inputSmallestScreenWidthDp: Int = 600
        val inputSdkInt: Int = TEST_SDK_36
        val actualIsRotationForced: Boolean = isRotationForced(
            smallestScreenWidthDp = inputSmallestScreenWidthDp,
            sdkInt = inputSdkInt
        )
        assertTrue(actualIsRotationForced)
    }

    @Test
    fun `defaults Rotate Home off below 600dp`() {
        val inputSmallestScreenWidthDp: Int = 599
        val actualRotateHome: Boolean = resolveRotateHome(
            rotateHome = null,
            smallestScreenWidthDp = inputSmallestScreenWidthDp,
            sdkInt = TEST_SDK
        )
        assertFalse(actualRotateHome)
    }

    @Test
    fun `defaults Rotate Home on at 600dp`() {
        val inputSmallestScreenWidthDp: Int = 600
        val actualRotateHome: Boolean = resolveRotateHome(
            rotateHome = null,
            smallestScreenWidthDp = inputSmallestScreenWidthDp,
            sdkInt = TEST_SDK
        )
        assertTrue(actualRotateHome)
    }

    @Test
    fun `keeps Rotate Home off on a large screen when the user locked it`() {
        val inputRotateHome: Boolean = false
        val inputSmallestScreenWidthDp: Int = 600
        val actualRotateHome: Boolean = resolveRotateHome(
            rotateHome = inputRotateHome,
            smallestScreenWidthDp = inputSmallestScreenWidthDp,
            sdkInt = TEST_SDK
        )
        assertFalse(actualRotateHome)
    }

    @Test
    fun `keeps Rotate Home enabled on a phone when the user chose it`() {
        val inputRotateHome: Boolean = true
        val inputSmallestScreenWidthDp: Int = 411
        val actualRotateHome: Boolean = resolveRotateHome(
            rotateHome = inputRotateHome,
            smallestScreenWidthDp = inputSmallestScreenWidthDp,
            sdkInt = TEST_SDK
        )
        assertTrue(actualRotateHome)
    }
}
