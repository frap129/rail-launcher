package core.data.launchables

import android.content.ComponentName
import core.data.apps.model.App
import core.data.launchables.model.Launchable
import core.data.launches.LaunchCountRecord
import core.data.profiles.ProfileKind
import core.data.profiles.ProfileToken
import core.data.profiles.toProfileToken
import core.data.shortcuts.ShortcutKey
import core.data.testing.PERSONAL_USER_ID
import core.data.testing.PRIVATE_USER_ID
import core.data.testing.TEST_SDK
import core.data.testing.WORK_USER_ID
import core.data.testing.afterActivityAliasSwap
import core.data.testing.createApp
import core.data.testing.createLaunchableState
import core.data.testing.createLoadedLaunchableState
import core.data.testing.createProfileInfo
import core.data.testing.createUserHandle
import core.data.testing.packageLevelKey
import kotlinx.coroutines.Deferred
import kotlinx.coroutines.async
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

private const val APP_PACKAGE_NAME: String = "com.example.app"
private const val SHORTCUT_ID: String = "shortcut-id"

@RunWith(RobolectricTestRunner::class)
@Config(manifest = Config.NONE, sdk = [TEST_SDK])
class StoredLaunchableKeysTest {
    private val inputProfile = createUserHandle(userId = PRIVATE_USER_ID)
    private val inputToken: ProfileToken = inputProfile.toProfileToken()

    @Test
    fun `reads the Profile token of an activity App key`() {
        assertEquals(inputToken, "com.example.app/com.example.app.MainActivity_$inputProfile".profileToken())
    }

    @Test
    fun `reads the Profile token of a package-level key`() {
        assertEquals(inputToken, "com.example.app_$inputProfile".profileToken())
    }

    @Test
    fun `reads the Profile token of a Shortcut key`() {
        val inputKey: String = ShortcutKey(packageName = APP_PACKAGE_NAME, id = SHORTCUT_ID, profile = inputProfile).format()

        assertEquals(inputToken, inputKey.profileToken())
    }

    @Test
    fun `returns no token for a key without a Profile`() {
        assertNull("rail://maps".profileToken())
        assertNull("com.example.app_gone".profileToken())
        assertNull("com.example.app_UserHandle{}".profileToken())
        assertNull("com.example.app_UserHandle{abc}".profileToken())
    }

    @Test
    fun `returns no token for a malformed Shortcut key`() {
        assertNull("shortcut:malformed".profileToken())
        assertNull("shortcut:com.example.app:shortcut-id".profileToken())
    }

    @Test
    fun `resolves a stored key to the single remaining activity of its package and Profile`() {
        val inputOriginalApp: App = createApp(packageName = APP_PACKAGE_NAME)
        val inputRemainingApp: App = inputOriginalApp.afterActivityAliasSwap().copy(isPackageRepresentative = false)
        val inputState: LaunchableState = createLoadedLaunchableState(launchables = listOf(inputRemainingApp))

        val actualLaunchable: Launchable? = inputState.launchableFor(key = inputOriginalApp.key)

        assertEquals(inputRemainingApp.key, actualLaunchable?.key)
    }

    @Test
    fun `does not resolve a stored key when no activity of its package remains`() {
        val inputOriginalApp: App = createApp(packageName = APP_PACKAGE_NAME)
        val inputOtherApp: App = createApp(packageName = "com.example.other")
        val inputState: LaunchableState = createLoadedLaunchableState(launchables = listOf(inputOtherApp))

        val actualLaunchable: Launchable? = inputState.launchableFor(key = inputOriginalApp.key)

        assertNull(actualLaunchable)
    }

    @Test
    fun `does not resolve a stored key when several activities of its package remain`() {
        val inputOriginalApp: App = createApp(packageName = APP_PACKAGE_NAME)
        val inputFirstRemainingApp: App = inputOriginalApp.afterActivityAliasSwap()
        val inputSecondRemainingApp: App = inputOriginalApp.copy(
            componentName = ComponentName(APP_PACKAGE_NAME, "$APP_PACKAGE_NAME.OtherActivity")
        )
        val inputState: LaunchableState = createLoadedLaunchableState(
            launchables = listOf(inputFirstRemainingApp, inputSecondRemainingApp)
        )

        val actualLaunchable: Launchable? = inputState.launchableFor(key = inputOriginalApp.key)

        assertNull(actualLaunchable)
    }

    @Test
    fun `does not resolve a stored key to an activity of another Profile`() {
        val inputPersonalProfile = createProfileInfo(userId = PERSONAL_USER_ID)
        val inputWorkProfile = createProfileInfo(userId = WORK_USER_ID, kind = ProfileKind.Work)
        val inputOriginalApp: App = createApp(packageName = APP_PACKAGE_NAME, profileInfo = inputPersonalProfile)
        val inputWorkApp: App = createApp(packageName = APP_PACKAGE_NAME, profileInfo = inputWorkProfile).afterActivityAliasSwap()
        val inputState: LaunchableState = createLoadedLaunchableState(launchables = listOf(inputWorkApp))

        val actualLaunchable: Launchable? = inputState.launchableFor(key = inputOriginalApp.key)

        assertNull(actualLaunchable)
    }

    @Test
    fun `does not resolve a package-level key to a remaining activity`() {
        val inputOriginalApp: App = createApp(packageName = APP_PACKAGE_NAME)
        val inputRemainingApp: App = inputOriginalApp.afterActivityAliasSwap()
        val inputState: LaunchableState = createLoadedLaunchableState(launchables = listOf(inputRemainingApp))

        val actualLaunchable: Launchable? = inputState.launchableFor(key = inputOriginalApp.packageLevelKey())

        assertNull(actualLaunchable)
    }

    @Test
    fun `does not resolve a Shortcut key to a remaining activity`() {
        val inputOriginalApp: App = createApp(packageName = APP_PACKAGE_NAME)
        val inputRemainingApp: App = inputOriginalApp.afterActivityAliasSwap()
        val inputState: LaunchableState = createLoadedLaunchableState(launchables = listOf(inputRemainingApp))
        val inputKey: String = ShortcutKey(
            packageName = APP_PACKAGE_NAME,
            id = SHORTCUT_ID,
            profile = inputRemainingApp.profile
        ).format()

        val actualLaunchable: Launchable? = inputState.launchableFor(key = inputKey)

        assertNull(actualLaunchable)
    }

    @Test
    fun `keeps a resolved Hidden app hidden when looked up under its stored key`() {
        val inputOriginalApp: App = createApp(packageName = APP_PACKAGE_NAME)
        val inputRemainingApp: App = inputOriginalApp.afterActivityAliasSwap()
        val inputState: LaunchableState = createLoadedLaunchableState(
            launchables = listOf(inputRemainingApp),
            hiddenKeys = setOf(inputRemainingApp.key)
        )

        assertTrue(inputState.isHidden(launchable = inputRemainingApp))
        assertNull(inputState.visibleLaunchableFor(key = inputOriginalApp.key))
        assertEquals(listOf(inputRemainingApp.key), inputState.hiddenApps.map { launchable -> launchable.key })
    }

    @Test
    fun `resolves a stored key to its remaining activity key`() {
        val inputOriginalApp: App = createApp(packageName = APP_PACKAGE_NAME)
        val inputRemainingApp: App = inputOriginalApp.afterActivityAliasSwap()
        val inputState: LaunchableState = createLoadedLaunchableState(launchables = listOf(inputRemainingApp))

        assertEquals(inputRemainingApp.key, inputState.resolvedKey(key = inputOriginalApp.key))
        assertEquals(inputRemainingApp.key, inputState.resolvedKey(key = inputRemainingApp.key))
        assertEquals("com.example.other_UserHandle{0}", inputState.resolvedKey(key = "com.example.other_UserHandle{0}"))
    }

    @Test
    fun `reports whether a stored key resolves to a target key`() {
        val inputOriginalApp: App = createApp(packageName = APP_PACKAGE_NAME)
        val inputRemainingApp: App = inputOriginalApp.afterActivityAliasSwap()
        val inputState: LaunchableState = createLoadedLaunchableState(launchables = listOf(inputRemainingApp))

        assertTrue(inputState.resolvesTo(storedKey = inputOriginalApp.key, targetKey = inputRemainingApp.key))
        assertTrue(inputState.resolvesTo(storedKey = inputRemainingApp.key, targetKey = inputRemainingApp.key))
        assertFalse(inputState.resolvesTo(storedKey = inputOriginalApp.key, targetKey = inputOriginalApp.key))
        assertFalse(inputState.resolvesTo(storedKey = "com.example.other_UserHandle{0}", targetKey = inputRemainingApp.key))
    }

    @Test
    fun `lists the stored keys resolving to a target key`() {
        val inputOriginalApp: App = createApp(packageName = APP_PACKAGE_NAME)
        val inputRemainingApp: App = inputOriginalApp.afterActivityAliasSwap()
        val inputOtherApp: App = createApp(packageName = "com.example.other")
        val inputState: LaunchableState = createLoadedLaunchableState(launchables = listOf(inputRemainingApp, inputOtherApp))

        val actualKeys: List<String> = inputState.storedKeysResolvingTo(
            candidates = listOf(inputOriginalApp.key, inputRemainingApp.key, inputOtherApp.key),
            targetKey = inputRemainingApp.key
        )

        assertEquals(listOf(inputOriginalApp.key, inputRemainingApp.key), actualKeys)
    }

    @Test
    fun `lists only the stored keys resolving to a target key`() {
        val inputOriginalApp: App = createApp(packageName = APP_PACKAGE_NAME)
        val inputRemainingApp: App = inputOriginalApp.afterActivityAliasSwap()
        val inputOtherApp: App = createApp(packageName = "com.example.other")
        val inputState: LaunchableState = createLoadedLaunchableState(
            launchables = listOf(inputRemainingApp, inputOtherApp)
        )

        val actualKeys: List<String> = inputState.resolvingStoredKeys(
            candidates = listOf(inputOriginalApp.key, inputRemainingApp.key, inputOtherApp.key),
            targetKey = inputRemainingApp.key
        )
        val actualUnresolvedKeys: List<String> = inputState.resolvingStoredKeys(
            candidates = listOf(inputOtherApp.key),
            targetKey = inputRemainingApp.key
        )

        assertEquals(listOf(inputOriginalApp.key, inputRemainingApp.key), actualKeys)
        assertEquals(emptyList<String>(), actualUnresolvedKeys)
    }

    @Test
    fun `falls back to the target key when no stored key resolves to it`() {
        val inputRemainingApp: App = createApp(packageName = APP_PACKAGE_NAME)
        val inputState: LaunchableState = createLoadedLaunchableState(launchables = listOf(inputRemainingApp))

        val actualKeys: List<String> = inputState.storedKeysResolvingTo(
            candidates = listOf("com.example.other_UserHandle{0}"),
            targetKey = inputRemainingApp.key
        )

        assertEquals(listOf(inputRemainingApp.key), actualKeys)
    }

    @Test
    fun `prefers the current key for a write when both keys are stored`() {
        val inputOriginalApp: App = createApp(packageName = APP_PACKAGE_NAME)
        val inputRemainingApp: App = inputOriginalApp.afterActivityAliasSwap()
        val inputState: LaunchableState = createLoadedLaunchableState(launchables = listOf(inputRemainingApp))

        val actualWriteKey: String = inputState.storedWriteKey(
            candidates = listOf(inputOriginalApp.key, inputRemainingApp.key),
            targetKey = inputRemainingApp.key
        )

        assertEquals(inputRemainingApp.key, actualWriteKey)
    }

    @Test
    fun `uses the stored key resolving to the target for a write`() {
        val inputOriginalApp: App = createApp(packageName = APP_PACKAGE_NAME)
        val inputRemainingApp: App = inputOriginalApp.afterActivityAliasSwap()
        val inputState: LaunchableState = createLoadedLaunchableState(launchables = listOf(inputRemainingApp))

        val actualWriteKey: String = inputState.storedWriteKey(
            candidates = listOf(inputOriginalApp.key, "com.example.other_UserHandle{0}"),
            targetKey = inputRemainingApp.key
        )

        assertEquals(inputOriginalApp.key, actualWriteKey)
    }

    @Test
    fun `falls back to the target key for a write when no stored key resolves to it`() {
        val inputRemainingApp: App = createApp(packageName = APP_PACKAGE_NAME)
        val inputState: LaunchableState = createLoadedLaunchableState(launchables = listOf(inputRemainingApp))

        val actualWriteKey: String = inputState.storedWriteKey(
            candidates = listOf("com.example.other_UserHandle{0}"),
            targetKey = inputRemainingApp.key
        )

        assertEquals(inputRemainingApp.key, actualWriteKey)
    }

    @Test
    fun `groups launch counts by the resolved key of each stored key`() {
        val inputOriginalApp: App = createApp(packageName = APP_PACKAGE_NAME)
        val inputRemainingApp: App = inputOriginalApp.afterActivityAliasSwap()
        val inputOtherApp: App = createApp(packageName = "com.example.other")
        val inputState: LaunchableState = createLoadedLaunchableState(
            launchables = listOf(inputRemainingApp, inputOtherApp)
        )
        val inputStoredRecord: LaunchCountRecord =
            LaunchCountRecord(key = inputOriginalApp.key, launchCount = 3, recentUseScore = 3.0, scoreUpdatedAt = 0L)
        val inputOtherRecord: LaunchCountRecord =
            LaunchCountRecord(key = inputOtherApp.key, launchCount = 1, recentUseScore = 1.0, scoreUpdatedAt = 0L)
        val inputCurrentRecord: LaunchCountRecord =
            LaunchCountRecord(key = inputRemainingApp.key, launchCount = 2, recentUseScore = 2.0, scoreUpdatedAt = 0L)

        val actualCountsByResolvedKey: Map<String, List<LaunchCountRecord>> = inputState.launchCountsByResolvedKey(
            launchCounts = listOf(inputStoredRecord, inputOtherRecord, inputCurrentRecord)
        )

        assertEquals(listOf(inputStoredRecord, inputCurrentRecord), actualCountsByResolvedKey[inputRemainingApp.key])
        assertEquals(listOf(inputOtherRecord), actualCountsByResolvedKey[inputOtherApp.key])
    }

    @Test
    fun `awaits a loaded Launchable State`() = runTest {
        val inputOriginalApp: App = createApp(packageName = APP_PACKAGE_NAME)
        val inputRemainingApp: App = inputOriginalApp.afterActivityAliasSwap()
        val inputState: MutableStateFlow<LaunchableState> = MutableStateFlow(
            LaunchableState(groups = emptyList(), launchables = emptyList(), readiness = LaunchableReadiness.Loading)
        )
        val actualLoaded: Deferred<LaunchableState> = async { inputState.awaitLoadedLaunchableState() }
        runCurrent()

        assertFalse(actualLoaded.isCompleted)

        inputState.value = createLoadedLaunchableState(launchables = listOf(inputRemainingApp))

        assertEquals(inputRemainingApp.key, actualLoaded.await().launchableFor(key = inputOriginalApp.key)?.key)
    }

    @Test
    fun `matches only keys of kept Profiles`() {
        val inputState: LaunchableState = createLaunchableState(groups = emptyList(), keptKeys = setOf(inputToken))

        assertTrue(inputState.isKeptKey("com.example.app_$inputProfile"))
        assertTrue(inputState.isKeptKey(ShortcutKey(packageName = APP_PACKAGE_NAME, id = SHORTCUT_ID, profile = inputProfile).format()))
        assertFalse(inputState.isKeptKey("com.example.app_${createUserHandle(userId = 10)}"))
    }
}
