package core.data.cleanup

import app.cash.turbine.test
import core.data.icons.model.Icon
import core.data.launchables.LaunchableReadiness
import core.data.launchables.LaunchableState
import core.data.prefs.IPreferencesRepository
import core.data.prefs.Settings
import core.data.profiles.ProfileKind
import core.data.profiles.toProfileToken
import core.data.room.dao.ShortcutPlaceholderMarkDao
import core.data.shortcuts.IShortcutSource
import core.data.shortcuts.ShortcutKey
import core.data.shortcuts.ShortcutLaunchable
import core.data.shortcuts.ShortcutResolution
import core.data.testing.FIRST_SHORTCUT_ID
import core.data.testing.PERSONAL_USER_ID
import core.data.testing.PRIVATE_USER_ID
import core.data.testing.ShortcutAppearanceCase
import core.data.testing.TEST_CUSTOM_ICON_DRAWABLE_NAME
import core.data.testing.TEST_ICON_PACK_PACKAGE
import core.data.testing.TEST_SDK
import core.data.testing.createApp
import core.data.testing.createLaunchableRepositoryMock
import core.data.testing.createLaunchableState
import core.data.testing.createLoadedLaunchableState
import core.data.testing.createPlainIconAppearancePreferencesRepositoryMock
import core.data.testing.createPreferencesRepositoryMock
import core.data.testing.createProfileInfo
import core.data.testing.createShortcut
import core.data.testing.createShortcutIcon
import core.data.testing.createShortcutPlaceholderMarkDaoMock
import core.data.testing.createShortcutSourceMock
import core.data.testing.createStoredKeyClassifier
import core.data.testing.createUserHandle
import core.data.testing.shortcutAppearanceCases
import io.mockk.verify
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

private const val APP_PACKAGE_NAME: String = "com.example.app"
private const val POPUP_PACKAGE_NAME: String = "com.example.popup"
private const val PRIVATE_PACKAGE_NAME: String = "com.example.private"

@RunWith(RobolectricTestRunner::class)
@Config(manifest = Config.NONE, sdk = [TEST_SDK])
class IStoredKeyClassifierImplTest {
    private val inputProfile = createUserHandle(userId = PERSONAL_USER_ID)

    @Test
    fun `emits null until the live Launchables load`() = runTest {
        val inputStates: List<LaunchableState> = listOf(
            createLaunchableState(groups = emptyList(), readiness = LaunchableReadiness.Loading),
            createLaunchableState(groups = emptyList(), readiness = LaunchableReadiness.LastKnownHomeReady),
            createLaunchableState(groups = emptyList(), readiness = LaunchableReadiness.LastKnownAppListReady)
        )
        inputStates.forEach { inputState ->
            val classifier: IStoredKeyClassifier = createClassifier(state = MutableStateFlow(inputState))

            val actualStates: Map<String, StoredKeyState>? = classifier.observe(flowOf(setOf("key"))).first()

            assertNull(actualStates)
        }
    }

    @Test
    fun `does not resubscribe Shortcut resolution when the Launchables change with unchanged stored keys`() = runTest {
        val inputShortcutKey = ShortcutKey(packageName = APP_PACKAGE_NAME, id = FIRST_SHORTCUT_ID, profile = inputProfile)
        val inputState: MutableStateFlow<LaunchableState> =
            MutableStateFlow(createLoadedLaunchableState(launchables = emptyList()))
        val mockShortcutSource: IShortcutSource = createShortcutSourceMock()
        val classifier: IStoredKeyClassifier = createClassifier(state = inputState, shortcutSource = mockShortcutSource)

        classifier.observe(flowOf(setOf(inputShortcutKey.format()))).test {
            assertEquals(StoredKeyState.Stale, awaitItem()?.get(inputShortcutKey.format()))

            inputState.value = createLoadedLaunchableState(launchables = listOf(createApp(packageName = APP_PACKAGE_NAME)))

            assertEquals(StoredKeyState.Unresolved, awaitItem()?.get(inputShortcutKey.format()))
            verify(exactly = 1) { mockShortcutSource.resolve(any()) }
            cancelAndIgnoreRemainingEvents()
        }
    }

    @Test
    fun `resolves a stored Shortcut in the current Icon appearance and updates live without requerying`() = runTest {
        val inputShortcutKey = ShortcutKey(packageName = APP_PACKAGE_NAME, id = FIRST_SHORTCUT_ID, profile = inputProfile)
        val inputShortcut = createShortcut(packageName = APP_PACKAGE_NAME, profile = inputProfile)
        val inputShortcutIcon: Icon = createShortcutIcon(
            packageName = APP_PACKAGE_NAME,
            shortcutId = FIRST_SHORTCUT_ID,
            profile = inputProfile
        )
        val inputCases: List<ShortcutAppearanceCase> = shortcutAppearanceCases(baseIcon = inputShortcutIcon)
        val inputSettings: MutableStateFlow<Settings> = MutableStateFlow(inputCases.first().settings)
        val mockShortcutSource: IShortcutSource = createShortcutSourceMock(
            resolution = MutableStateFlow(ShortcutResolution(shortcuts = mapOf(inputShortcutKey to inputShortcut)))
        )
        val classifier: IStoredKeyClassifier = createClassifier(
            state = MutableStateFlow(createLoadedLaunchableState(launchables = emptyList())),
            shortcutSource = mockShortcutSource,
            preferencesRepository = createPreferencesRepositoryMock(settingsFlow = inputSettings)
        )
        classifier.observe(flowOf(setOf(inputShortcutKey.format()))).test {
            for ((index: Int, inputCase: ShortcutAppearanceCase) in inputCases.withIndex()) {
                if (index > 0) {
                    inputSettings.value = inputCase.settings
                }
                assertEquals(
                    StoredKeyState.Present(launchable = inputShortcut.copy(icon = inputCase.expectedIcon)),
                    awaitItem()?.get(inputShortcutKey.format())
                )
            }
            verify(exactly = 1) { mockShortcutSource.resolve(any()) }
            cancelAndIgnoreRemainingEvents()
        }
    }

    @Test
    fun `classifies a present Launchable and a present Shortcut`() = runTest {
        val inputApp = createApp(packageName = APP_PACKAGE_NAME)
        val inputShortcutKey = ShortcutKey(packageName = APP_PACKAGE_NAME, id = FIRST_SHORTCUT_ID, profile = inputProfile)
        val inputShortcut = createShortcut(packageName = APP_PACKAGE_NAME, profile = inputProfile)
        val classifier: IStoredKeyClassifier = createClassifier(
            state = MutableStateFlow(createLoadedLaunchableState(launchables = listOf(inputApp))),
            resolution = MutableStateFlow(ShortcutResolution(shortcuts = mapOf(inputShortcutKey to inputShortcut)))
        )

        val actualStates: Map<String, StoredKeyState> = requireNotNull(
            classifier.observe(flowOf(setOf(inputApp.key, inputShortcutKey.format()))).first()
        )

        assertEquals(StoredKeyState.Present(launchable = inputApp), actualStates[inputApp.key])
        assertEquals(StoredKeyState.Present(launchable = inputShortcut), actualStates[inputShortcutKey.format()])
    }

    @Test
    fun `classifies kept, retained and unresolved Shortcut keys`() = runTest {
        val inputPrivateProfile = createProfileInfo(userId = PRIVATE_USER_ID, kind = ProfileKind.Private)
        val inputPrivateApp = createApp(packageName = PRIVATE_PACKAGE_NAME, profileInfo = inputPrivateProfile)
        val inputRetainedKey = ShortcutKey(packageName = APP_PACKAGE_NAME, id = FIRST_SHORTCUT_ID, profile = inputProfile)
        val inputPopupApp = createApp(packageName = POPUP_PACKAGE_NAME)
        val inputPopupKey = ShortcutKey(packageName = POPUP_PACKAGE_NAME, id = FIRST_SHORTCUT_ID, profile = inputProfile)
        val inputState: LaunchableState = createLoadedLaunchableState(
            launchables = listOf(inputPopupApp),
            keptKeys = setOf(inputPrivateProfile.user.toProfileToken()),
            retainedKeys = setOf(inputRetainedKey.format())
        )
        val classifier: IStoredKeyClassifier = createClassifier(state = MutableStateFlow(inputState))

        val actualStates: Map<String, StoredKeyState> = requireNotNull(
            classifier.observe(flowOf(setOf(inputPrivateApp.key, inputRetainedKey.format(), inputPopupKey.format()))).first()
        )

        assertEquals(StoredKeyState.Kept, actualStates[inputPrivateApp.key])
        assertEquals(StoredKeyState.Unresolved, actualStates[inputRetainedKey.format()])
        assertEquals(StoredKeyState.Unresolved, actualStates[inputPopupKey.format()])
    }

    @Test
    fun `classifies gone Shortcuts, missing Apps and missing Launchables as stale`() = runTest {
        val inputInstalledApp = createApp(packageName = APP_PACKAGE_NAME)
        val inputGoneKey = ShortcutKey(packageName = APP_PACKAGE_NAME, id = FIRST_SHORTCUT_ID, profile = inputProfile)
        val inputMissingAppKey = ShortcutKey(packageName = "com.example.missing", id = FIRST_SHORTCUT_ID, profile = inputProfile)
        val classifier: IStoredKeyClassifier = createClassifier(
            state = MutableStateFlow(createLoadedLaunchableState(launchables = listOf(inputInstalledApp))),
            resolution = MutableStateFlow(ShortcutResolution(goneKeys = setOf(inputGoneKey)))
        )

        val actualStates: Map<String, StoredKeyState> = requireNotNull(
            classifier.observe(flowOf(setOf(inputGoneKey.format(), inputMissingAppKey.format(), "com.example.gone"))).first()
        )

        assertEquals(StoredKeyState.Stale, actualStates[inputGoneKey.format()])
        assertEquals(StoredKeyState.Stale, actualStates[inputMissingAppKey.format()])
        assertEquals(StoredKeyState.Stale, actualStates["com.example.gone"])
    }

    @Test
    fun `does not emit null again after the first classification`() = runTest {
        val inputApp = createApp(packageName = APP_PACKAGE_NAME)
        val inputState: MutableStateFlow<LaunchableState> =
            MutableStateFlow(createLoadedLaunchableState(launchables = listOf(inputApp)))
        val classifier: IStoredKeyClassifier = createClassifier(state = inputState)

        classifier.observe(flowOf(setOf(inputApp.key))).test {
            assertEquals(StoredKeyState.Present(launchable = inputApp), awaitItem()?.get(inputApp.key))
            inputState.value = createLaunchableState(groups = emptyList(), readiness = LaunchableReadiness.Loading)
            expectNoEvents()
            cancelAndIgnoreRemainingEvents()
        }
    }

    @Test
    fun `classifies a Locked private Shortcut as Kept`() = runTest {
        val inputPrivateProfile = createProfileInfo(userId = PRIVATE_USER_ID, kind = ProfileKind.Private)
        val inputPrivateShortcut = ShortcutKey(
            packageName = PRIVATE_PACKAGE_NAME,
            id = FIRST_SHORTCUT_ID,
            profile = inputPrivateProfile.user
        )
        val inputShortcut: ShortcutLaunchable = createShortcut(
            packageName = PRIVATE_PACKAGE_NAME,
            profile = inputPrivateProfile.user
        )
        val classifier: IStoredKeyClassifier = createClassifier(
            state = MutableStateFlow(
                createLoadedLaunchableState(
                    launchables = emptyList(),
                    keptKeys = setOf(inputPrivateProfile.user.toProfileToken())
                )
            ),
            resolution = MutableStateFlow(ShortcutResolution(shortcuts = mapOf(inputPrivateShortcut to inputShortcut)))
        )

        val actualStates: Map<String, StoredKeyState> = requireNotNull(
            classifier.observe(flowOf(setOf(inputPrivateShortcut.format()))).first()
        )

        assertEquals(StoredKeyState.Kept, actualStates[inputPrivateShortcut.format()])
    }

    @Test
    fun `classifies a stored Shortcut with the Launchable its Custom icon resolved to`() = runTest {
        val inputShortcutKey = ShortcutKey(packageName = APP_PACKAGE_NAME, id = FIRST_SHORTCUT_ID, profile = inputProfile)
        val inputShortcut = createShortcut(packageName = APP_PACKAGE_NAME, profile = inputProfile)
        val inputResolvedShortcut = inputShortcut.copy(
            icon = Icon.PackDrawableIcon(packPackageName = TEST_ICON_PACK_PACKAGE, drawableName = TEST_CUSTOM_ICON_DRAWABLE_NAME)
        )
        val classifier: IStoredKeyClassifier = createClassifier(
            state = MutableStateFlow(createLoadedLaunchableState(launchables = listOf(inputResolvedShortcut))),
            resolution = MutableStateFlow(ShortcutResolution(shortcuts = mapOf(inputShortcutKey to inputShortcut)))
        )

        val actualStates: Map<String, StoredKeyState> = requireNotNull(
            classifier.observe(flowOf(setOf(inputShortcutKey.format()))).first()
        )

        assertEquals(StoredKeyState.Present(launchable = inputResolvedShortcut), actualStates[inputShortcutKey.format()])
    }

    @Test
    fun `trusts a resolved Shortcut even when its publisher has no launcher activity`() = runTest {
        val inputShortcutKey = ShortcutKey(packageName = "com.example.site", id = FIRST_SHORTCUT_ID, profile = inputProfile)
        val inputShortcut = createShortcut(packageName = "com.example.site", profile = inputProfile)
        val classifier: IStoredKeyClassifier = createClassifier(
            state = MutableStateFlow(createLoadedLaunchableState(launchables = emptyList())),
            resolution = MutableStateFlow(ShortcutResolution(shortcuts = mapOf(inputShortcutKey to inputShortcut)))
        )

        val actualStates: Map<String, StoredKeyState> = requireNotNull(
            classifier.observe(flowOf(setOf(inputShortcutKey.format()))).first()
        )

        assertEquals(StoredKeyState.Present(launchable = inputShortcut), actualStates[inputShortcutKey.format()])
    }

    @Test
    fun `classifies a restored Shortcut by whether its Profile still exists`() = runTest {
        val inputKey: ShortcutKey = ShortcutKey(packageName = APP_PACKAGE_NAME, id = FIRST_SHORTCUT_ID, profile = inputProfile)
        val inputState: MutableStateFlow<LaunchableState> = MutableStateFlow(
            createLoadedLaunchableState(launchables = emptyList(), profileUsers = setOf(inputProfile))
        )
        val classifier: IStoredKeyClassifier = createClassifier(
            state = inputState,
            shortcutPlaceholderMarkDao = createShortcutPlaceholderMarkDaoMock(MutableStateFlow(setOf(inputKey.format())))
        )

        val actualPresentState: Map<String, StoredKeyState> = requireNotNull(
            classifier.observe(flowOf(setOf(inputKey.format()))).first()
        )
        val actualLaunchable: ShortcutLaunchable =
            (actualPresentState[inputKey.format()] as? StoredKeyState.Present)?.launchable as? ShortcutLaunchable
                ?: throw AssertionError("Missing placeholder")
        assertTrue(actualLaunchable.isPlaceholder)

        inputState.value = createLoadedLaunchableState(launchables = emptyList(), profileUsers = emptySet())
        val actualStaleState: Map<String, StoredKeyState> = requireNotNull(
            classifier.observe(flowOf(setOf(inputKey.format()))).first()
        )
        assertEquals(StoredKeyState.Stale, actualStaleState[inputKey.format()])
    }

    @Test
    fun `classifies a restored key without a Launchable as stale`() = runTest {
        val classifier: IStoredKeyClassifier =
            createClassifier(state = MutableStateFlow(createLoadedLaunchableState(launchables = emptyList())))

        val actualStates: Map<String, StoredKeyState> = requireNotNull(
            classifier.observe(flowOf(setOf("com.example.restored"))).first()
        )

        assertEquals(StoredKeyState.Stale, actualStates["com.example.restored"])
    }

    private fun createClassifier(
        state: MutableStateFlow<LaunchableState>,
        resolution: MutableStateFlow<ShortcutResolution> = MutableStateFlow(ShortcutResolution()),
        shortcutSource: IShortcutSource = createShortcutSourceMock(resolution = resolution),
        shortcutPlaceholderMarkDao: ShortcutPlaceholderMarkDao = createShortcutPlaceholderMarkDaoMock(),
        preferencesRepository: IPreferencesRepository = createPlainIconAppearancePreferencesRepositoryMock()
    ): IStoredKeyClassifier = createStoredKeyClassifier(
        launchableRepository = createLaunchableRepositoryMock(state),
        shortcutSource = shortcutSource,
        shortcutPlaceholderMarkDao = shortcutPlaceholderMarkDao,
        preferencesRepository = preferencesRepository
    )
}
