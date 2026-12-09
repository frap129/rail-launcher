package core.data.accessibility

import android.content.ComponentName
import android.content.Context
import android.os.Looper
import android.provider.Settings
import android.view.accessibility.AccessibilityManager
import app.cash.turbine.test
import core.data.testing.RAIL_PACKAGE_NAME
import core.data.testing.TEST_LOCK_SCREEN_SERVICE_COMPONENT
import core.data.testing.TEST_SDK
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

private const val OTHER_SERVICE_CLASS_NAME: String = "com.example.other.OtherAccessibilityService"

@RunWith(RobolectricTestRunner::class)
@Config(manifest = Config.NONE, sdk = [TEST_SDK])
class ILockScreenSourceImplTest {
    private val context: Context = RuntimeEnvironment.getApplication()
    private val accessibilityManager: AccessibilityManager = context.getSystemService(AccessibilityManager::class.java)
    private val serviceComponent: ComponentName = TEST_LOCK_SCREEN_SERVICE_COMPONENT

    @Test
    fun `reports the service disabled while accessibility is off`() = runTest {
        val source: ILockScreenSource = createSource()

        val actualEnabled: Boolean = source.isServiceEnabled.first()

        assertFalse(actualEnabled)
    }

    @Test
    fun `reports the service enabled when the secure setting lists it`() = runTest {
        setAccessibilityService(component = serviceComponent)
        val source: ILockScreenSource = createSource()

        val actualEnabled: Boolean = source.isServiceEnabled.first()

        assertTrue(actualEnabled)
    }

    @Test
    fun `reports the service disabled when the secure setting lists another service`() = runTest {
        setAccessibilityService(component = ComponentName(RAIL_PACKAGE_NAME, OTHER_SERVICE_CLASS_NAME))
        val source: ILockScreenSource = createSource()

        val actualEnabled: Boolean = source.isServiceEnabled.first()

        assertFalse(actualEnabled)
    }

    @Test
    fun `reports the service enabled after the user toggles it on`() = runTest {
        val source: ILockScreenSource = createSource()
        val enabledStates: Flow<Boolean> = source.isServiceEnabled

        enabledStates.test {
            assertFalse(awaitItem())

            setAccessibilityService(component = serviceComponent)
            shadowOf(Looper.getMainLooper()).idle()

            assertTrue(awaitItem())
            cancelAndIgnoreRemainingEvents()
        }
    }

    @Test
    fun `requests the lock from the attached action`() {
        var actualRequests: Int = 0
        val source: ILockScreenSource = createSource()
        source.attach(lockScreen = {
            actualRequests++
            true
        })

        source.requestLock()

        assertEquals(1, actualRequests)
    }

    @Test
    fun `does not request the lock after the action detaches`() {
        var actualRequests: Int = 0
        val source: ILockScreenSource = createSource()
        source.attach(lockScreen = {
            actualRequests++
            true
        })
        source.detach()

        source.requestLock()

        assertEquals(0, actualRequests)
    }

    @Test
    fun `reports no touch exploration while a screen reader is off`() = runTest {
        val inputSource: ILockScreenSource = createSource()

        val actualEnabled: Boolean = inputSource.isTouchExplorationEnabled.first()

        assertFalse(actualEnabled)
    }

    @Test
    fun `reports touch exploration while a screen reader enables it`() = runTest {
        setTouchExplorationEnabled(enabled = true)
        val inputSource: ILockScreenSource = createSource()

        val actualEnabled: Boolean = inputSource.isTouchExplorationEnabled.first()

        assertTrue(actualEnabled)
    }

    @Test
    fun `reports touch exploration after the screen reader toggles it`() = runTest {
        val inputSource: ILockScreenSource = createSource()

        inputSource.isTouchExplorationEnabled.test {
            assertFalse(awaitItem())

            setTouchExplorationEnabled(enabled = true)

            assertTrue(awaitItem())
            cancelAndIgnoreRemainingEvents()
        }
    }

    private fun createSource(): ILockScreenSource = ILockScreenSourceImpl(context = context, serviceComponent = serviceComponent)

    private fun setTouchExplorationEnabled(enabled: Boolean) {
        shadowOf(accessibilityManager).setTouchExplorationEnabled(enabled)
    }

    private fun setAccessibilityService(component: ComponentName) {
        Settings.Secure.putInt(context.contentResolver, Settings.Secure.ACCESSIBILITY_ENABLED, 1)
        Settings.Secure.putString(
            context.contentResolver,
            Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES,
            component.flattenToString()
        )
    }
}
