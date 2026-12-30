package core.data.prefs

import app.cash.turbine.TurbineTestContext
import app.cash.turbine.test
import core.data.apps.model.App
import core.data.cleanup.IStoredKeyClassifier
import core.data.cleanup.StoredKeyState
import core.data.folders.Folder
import core.data.launchables.LaunchableReadiness
import core.data.launchables.LaunchableState
import core.data.profiles.toProfileToken
import core.data.shortcuts.IShortcutSource
import core.data.shortcuts.ShortcutKey
import core.data.shortcuts.ShortcutLaunchable
import core.data.shortcuts.ShortcutResolution
import core.data.testing.TEST_SDK
import core.data.testing.createApp
import core.data.testing.createEnabledFloatingButtonSettings
import core.data.testing.createFloatingButtonTargetResolver
import core.data.testing.createLaunchableRepositoryMock
import core.data.testing.createLoadedLaunchableState
import core.data.testing.createPrivateApp
import core.data.testing.createShortcut
import core.data.testing.createShortcutPlaceholderMarkDaoMock
import core.data.testing.createShortcutSourceMock
import io.mockk.every
import io.mockk.mockk
import io.mockk.verify
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(manifest = Config.NONE, sdk = [TEST_SDK])
class IFloatingButtonTargetResolverImplTest {
    private val inputApp: App = createApp(name = "Maps", packageName = "com.example.maps")
    private val inputShortcut: ShortcutLaunchable = createShortcut(
        packageName = "com.example.messages",
        longLabel = "New message"
    )
    private val inputShortcutKey: ShortcutKey = checkNotNull(ShortcutKey.parse(inputShortcut.key))

    @Test
    fun `resolves an App Tap action from the Launchables`() = runTest {
        val inputSettings: FloatingButtonSettings = createEnabledFloatingButtonSettings(key = inputApp.key)
        val mockLaunchableRepository = createLaunchableRepositoryMock(launchables = listOf(inputApp))
        val resolver: IFloatingButtonTargetResolver =
            createFloatingButtonTargetResolver(launchableRepository = mockLaunchableRepository)

        resolver.observe(flowOf(inputSettings)).test {
            assertEquals(
                FloatingButtonResolution(
                    settings = inputSettings,
                    target = FloatingButtonTarget.LaunchableTarget(launchable = inputApp)
                ),
                awaitItem()
            )
        }
    }

    @Test
    fun `resolves an App's Shortcut through the Shortcut source`() = runTest {
        val inputSettings: FloatingButtonSettings = createEnabledFloatingButtonSettings(key = inputShortcut.key)
        val mockLaunchableRepository = createLaunchableRepositoryMock(launchables = listOf(inputApp))
        val resolver: IFloatingButtonTargetResolver = createFloatingButtonTargetResolver(
            launchableRepository = mockLaunchableRepository,
            shortcutSource = createShortcutSourceMock(
                resolution = MutableStateFlow(ShortcutResolution(shortcuts = mapOf(inputShortcutKey to inputShortcut)))
            )
        )

        resolver.observe(flowOf(inputSettings)).test {
            assertEquals(
                FloatingButtonResolution(
                    settings = inputSettings,
                    target = FloatingButtonTarget.LaunchableTarget(launchable = inputShortcut)
                ),
                awaitResolvedResolution()
            )
            cancelAndIgnoreRemainingEvents()
        }
    }

    @Test
    fun `prefers the Standalone shortcut when an App's Shortcut has the same key`() = runTest {
        val inputStandaloneShortcut: ShortcutLaunchable = inputShortcut.copy(
            shortLabel = "Renamed",
            longLabel = "Renamed",
            name = "Renamed"
        )
        val inputSettings: FloatingButtonSettings = createEnabledFloatingButtonSettings(key = inputShortcut.key)
        val mockLaunchableRepository = createLaunchableRepositoryMock(
            launchables = listOf(inputApp, inputStandaloneShortcut)
        )
        val resolver: IFloatingButtonTargetResolver = createFloatingButtonTargetResolver(
            launchableRepository = mockLaunchableRepository,
            shortcutSource = createShortcutSourceMock(
                resolution = MutableStateFlow(ShortcutResolution(shortcuts = mapOf(inputShortcutKey to inputShortcut)))
            )
        )

        resolver.observe(flowOf(inputSettings)).test {
            assertEquals(
                FloatingButtonResolution(
                    settings = inputSettings,
                    target = FloatingButtonTarget.LaunchableTarget(launchable = inputStandaloneShortcut)
                ),
                awaitItem()
            )
        }
    }

    @Test
    fun `resolves a disabled Shortcut as an unavailable target`() = runTest {
        val inputDisabledShortcut: ShortcutLaunchable = inputShortcut.copy(isEnabled = false)
        val inputSettings: FloatingButtonSettings = createEnabledFloatingButtonSettings(key = inputShortcut.key)
        val resolver: IFloatingButtonTargetResolver = createFloatingButtonTargetResolver(
            launchableRepository = createLaunchableRepositoryMock(launchables = listOf(inputApp)),
            shortcutSource = createShortcutSourceMock(
                resolution = MutableStateFlow(ShortcutResolution(shortcuts = mapOf(inputShortcutKey to inputDisabledShortcut)))
            )
        )

        resolver.observe(flowOf(inputSettings)).test {
            val actualResolution: FloatingButtonResolution = awaitResolvedResolution()
            val actualTarget: FloatingButtonTarget.LaunchableTarget =
                actualResolution.target as? FloatingButtonTarget.LaunchableTarget ?: error("Expected a Shortcut target")
            assertEquals(inputDisabledShortcut, actualTarget.launchable)
            assertTrue(actualTarget.launchable.isDisabled)
            cancelAndIgnoreRemainingEvents()
        }
    }

    @Test
    fun `shows a Shortcut placeholder for a restored Shortcut key`() = runTest {
        val inputSettings: FloatingButtonSettings = createEnabledFloatingButtonSettings(key = inputShortcut.key)
        val mockLaunchableRepository = createLaunchableRepositoryMock(
            state = MutableStateFlow(
                createLoadedLaunchableState(
                    launchables = listOf(inputApp),
                    profileUsers = setOf(inputShortcut.profile)
                )
            )
        )
        val resolver: IFloatingButtonTargetResolver = createFloatingButtonTargetResolver(
            launchableRepository = mockLaunchableRepository,
            shortcutPlaceholderMarkDao = createShortcutPlaceholderMarkDaoMock(MutableStateFlow(setOf(inputShortcut.key)))
        )

        resolver.observe(flowOf(inputSettings)).test {
            val actualTarget: FloatingButtonTarget.LaunchableTarget =
                awaitResolvedResolution().target as? FloatingButtonTarget.LaunchableTarget ?: error("Expected a Shortcut placeholder")
            assertTrue((actualTarget.launchable as? ShortcutLaunchable)?.isPlaceholder == true)
            cancelAndIgnoreRemainingEvents()
        }
    }

    @Test
    fun `shows a placeholder for an unresolved Shortcut while keeping its place`() = runTest {
        val inputSettings: FloatingButtonSettings = createEnabledFloatingButtonSettings(key = inputShortcut.key)
        val mockLaunchableRepository = createLaunchableRepositoryMock(launchables = listOf(inputApp))
        val resolver: IFloatingButtonTargetResolver =
            createFloatingButtonTargetResolver(launchableRepository = mockLaunchableRepository)

        resolver.observe(flowOf(inputSettings)).test {
            assertEquals(FloatingButtonTarget.Placeholder, awaitResolvedResolution().target)
            cancelAndIgnoreRemainingEvents()
        }
    }

    @Test
    fun `shows a placeholder for a gone Shortcut`() = runTest {
        val inputSettings: FloatingButtonSettings = createEnabledFloatingButtonSettings(key = inputShortcut.key)
        val mockLaunchableRepository = createLaunchableRepositoryMock(launchables = listOf(inputApp))
        val resolver: IFloatingButtonTargetResolver = createFloatingButtonTargetResolver(
            launchableRepository = mockLaunchableRepository,
            shortcutSource = createShortcutSourceMock(
                resolution = MutableStateFlow(ShortcutResolution(goneKeys = setOf(inputShortcutKey)))
            )
        )

        resolver.observe(flowOf(inputSettings)).test {
            assertEquals(FloatingButtonTarget.Placeholder, awaitResolvedResolution().target)
            cancelAndIgnoreRemainingEvents()
        }
    }

    @Test
    fun `does not resolve a Locked private Shortcut`() = runTest {
        val inputPrivateApp: App = createPrivateApp(name = "Secret")
        val inputPrivateShortcut: ShortcutLaunchable = createShortcut(
            packageName = inputPrivateApp.packageName,
            profile = inputPrivateApp.profile,
            longLabel = "Secret action"
        )
        val inputPrivateKey: ShortcutKey = checkNotNull(ShortcutKey.parse(inputPrivateShortcut.key))
        val inputSettings: FloatingButtonSettings = createEnabledFloatingButtonSettings(key = inputPrivateShortcut.key)
        val mockLaunchableRepository = createLaunchableRepositoryMock(
            state = MutableStateFlow(
                createLoadedLaunchableState(
                    launchables = emptyList(),
                    keptKeys = setOf(inputPrivateApp.profile.toProfileToken())
                )
            )
        )
        val resolver: IFloatingButtonTargetResolver = createFloatingButtonTargetResolver(
            launchableRepository = mockLaunchableRepository,
            shortcutSource = createShortcutSourceMock(
                resolution = MutableStateFlow(ShortcutResolution(shortcuts = mapOf(inputPrivateKey to inputPrivateShortcut)))
            )
        )

        resolver.observe(flowOf(inputSettings)).test {
            assertEquals(FloatingButtonTarget.Placeholder, awaitItem().target)
            cancelAndIgnoreRemainingEvents()
        }
    }

    @Test
    fun `emits Loading until a Shortcut resolves`() = runTest {
        val inputSettings: FloatingButtonSettings = createEnabledFloatingButtonSettings(key = inputShortcut.key)
        val resolutionFlow: MutableSharedFlow<ShortcutResolution> = MutableSharedFlow()
        val mockShortcutSource: IShortcutSource = mockk()
        every { mockShortcutSource.resolve(any()) } returns resolutionFlow
        val resolver: IFloatingButtonTargetResolver = createFloatingButtonTargetResolver(
            launchableRepository = createLaunchableRepositoryMock(launchables = listOf(inputApp)),
            shortcutSource = mockShortcutSource
        )

        resolver.observe(flowOf(inputSettings)).test {
            assertEquals(FloatingButtonResolution(settings = inputSettings, target = FloatingButtonTarget.Loading), awaitItem())
            resolutionFlow.emit(ShortcutResolution(shortcuts = mapOf(inputShortcutKey to inputShortcut)))
            assertEquals(
                FloatingButtonResolution(
                    settings = inputSettings,
                    target = FloatingButtonTarget.LaunchableTarget(launchable = inputShortcut)
                ),
                awaitItem()
            )
            cancelAndIgnoreRemainingEvents()
        }
    }

    @Test
    fun `emits Loading for a Launchable action while Launchables load`() = runTest {
        val inputFolder: Folder = Folder(folderId = 1L, name = "Work")
        val inputCases = listOf(
            Triple(
                inputApp,
                createLoadedLaunchableState(launchables = listOf(inputApp), readiness = LaunchableReadiness.Loading),
                createLoadedLaunchableState(launchables = listOf(inputApp))
            ),
            Triple(
                inputFolder,
                createLoadedLaunchableState(launchables = emptyList(), readiness = LaunchableReadiness.Loading),
                createLoadedLaunchableState(launchables = emptyList(), folders = listOf(inputFolder))
            )
        )

        for ((inputTarget, inputLoadingState, inputLoadedState) in inputCases) {
            val inputSettings: FloatingButtonSettings = createEnabledFloatingButtonSettings(key = inputTarget.key)
            val inputState: MutableStateFlow<LaunchableState> = MutableStateFlow(inputLoadingState)
            val resolver: IFloatingButtonTargetResolver =
                createFloatingButtonTargetResolver(launchableRepository = createLaunchableRepositoryMock(inputState))

            resolver.observe(flowOf(inputSettings)).test {
                assertEquals(FloatingButtonResolution(settings = inputSettings, target = FloatingButtonTarget.Loading), awaitItem())
                inputState.value = inputLoadedState
                assertEquals(
                    FloatingButtonResolution(
                        settings = inputSettings,
                        target = FloatingButtonTarget.LaunchableTarget(launchable = inputTarget)
                    ),
                    awaitItem()
                )
                cancelAndIgnoreRemainingEvents()
            }
        }
    }

    @Test
    fun `shows a fixed choice before Home is ready`() = runTest {
        val inputSettings: FloatingButtonSettings = FloatingButtonSettings(enabled = true, tapAction = TapAction.OpenSearch)
        val inputState: MutableStateFlow<LaunchableState> = MutableStateFlow(
            createLoadedLaunchableState(launchables = emptyList(), readiness = LaunchableReadiness.Loading)
        )
        val resolver: IFloatingButtonTargetResolver =
            createFloatingButtonTargetResolver(launchableRepository = createLaunchableRepositoryMock(inputState))

        resolver.observe(flowOf(inputSettings)).test {
            assertEquals(
                FloatingButtonResolution(settings = inputSettings, target = FloatingButtonTarget.NotLaunchable),
                awaitItem()
            )
            cancelAndIgnoreRemainingEvents()
        }
    }

    @Test
    fun `emits Loading until Home is ready for an unset action`() = runTest {
        val inputSettings: FloatingButtonSettings = FloatingButtonSettings(enabled = true)
        val inputState: MutableStateFlow<LaunchableState> = MutableStateFlow(
            createLoadedLaunchableState(launchables = emptyList(), readiness = LaunchableReadiness.Loading)
        )
        val resolver: IFloatingButtonTargetResolver =
            createFloatingButtonTargetResolver(launchableRepository = createLaunchableRepositoryMock(inputState))

        resolver.observe(flowOf(inputSettings)).test {
            assertEquals(FloatingButtonResolution(settings = inputSettings, target = FloatingButtonTarget.Loading), awaitItem())
            inputState.value = createLoadedLaunchableState(launchables = emptyList())
            assertEquals(
                FloatingButtonResolution(settings = inputSettings, target = FloatingButtonTarget.NotLaunchable),
                awaitItem()
            )
            cancelAndIgnoreRemainingEvents()
        }
    }

    @Test
    fun `resolves a Folder Tap action without asking for Shortcuts`() = runTest {
        val inputFolder: Folder = Folder(folderId = 1L, name = "Work")
        val inputSettings: FloatingButtonSettings = createEnabledFloatingButtonSettings(key = inputFolder.key)
        val mockLaunchableRepository = createLaunchableRepositoryMock(
            state = MutableStateFlow(createLoadedLaunchableState(launchables = emptyList(), folders = listOf(inputFolder)))
        )
        val mockShortcutSource: IShortcutSource = createShortcutSourceMock()
        val resolver: IFloatingButtonTargetResolver = createFloatingButtonTargetResolver(
            launchableRepository = mockLaunchableRepository,
            shortcutSource = mockShortcutSource
        )

        resolver.observe(flowOf(inputSettings)).test {
            assertEquals(
                FloatingButtonResolution(
                    settings = inputSettings,
                    target = FloatingButtonTarget.LaunchableTarget(launchable = inputFolder)
                ),
                awaitItem()
            )
            verify(exactly = 0) { mockShortcutSource.resolve(any()) }
        }
    }

    @Test
    fun `keeps a resolved Shortcut while the Launchables change`() = runTest {
        val inputSettings: FloatingButtonSettings = createEnabledFloatingButtonSettings(key = inputShortcut.key)
        val inputUpdatedShortcut: ShortcutLaunchable = inputShortcut.copy(longLabel = "Updated", name = "Updated")
        val inputState: MutableStateFlow<LaunchableState> =
            MutableStateFlow(createLoadedLaunchableState(launchables = listOf(inputApp)))
        val inputResolution: MutableStateFlow<ShortcutResolution> =
            MutableStateFlow(ShortcutResolution(shortcuts = mapOf(inputShortcutKey to inputShortcut)))
        val mockShortcutSource: IShortcutSource = createShortcutSourceMock(resolution = inputResolution)
        val resolver: IFloatingButtonTargetResolver = createFloatingButtonTargetResolver(
            launchableRepository = createLaunchableRepositoryMock(inputState),
            shortcutSource = mockShortcutSource
        )

        resolver.observe(flowOf(inputSettings)).test {
            assertEquals(
                FloatingButtonResolution(
                    settings = inputSettings,
                    target = FloatingButtonTarget.LaunchableTarget(launchable = inputShortcut)
                ),
                awaitResolvedResolution()
            )
            inputState.value = createLoadedLaunchableState(
                launchables = listOf(inputApp, createApp(name = "Other", packageName = "com.example.other"))
            )
            inputResolution.value = ShortcutResolution(shortcuts = mapOf(inputShortcutKey to inputUpdatedShortcut))
            assertEquals(
                FloatingButtonResolution(
                    settings = inputSettings,
                    target = FloatingButtonTarget.LaunchableTarget(launchable = inputUpdatedShortcut)
                ),
                awaitItem()
            )
            verify(exactly = 1) { mockShortcutSource.resolve(any()) }
            cancelAndIgnoreRemainingEvents()
        }
    }

    @Test
    fun `does not re-resolve an unchanged Shortcut when the button toggles`() = runTest {
        val inputSettings: MutableStateFlow<FloatingButtonSettings> =
            MutableStateFlow(createEnabledFloatingButtonSettings(key = inputShortcut.key))
        val mockShortcutSource: IShortcutSource = createShortcutSourceMock(
            resolution = MutableStateFlow(ShortcutResolution(shortcuts = mapOf(inputShortcutKey to inputShortcut)))
        )
        val resolver: IFloatingButtonTargetResolver = createFloatingButtonTargetResolver(
            launchableRepository = createLaunchableRepositoryMock(launchables = listOf(inputApp)),
            shortcutSource = mockShortcutSource
        )

        resolver.observe(inputSettings).test {
            val expectedTarget: FloatingButtonTarget = FloatingButtonTarget.LaunchableTarget(launchable = inputShortcut)
            assertEquals(
                FloatingButtonResolution(settings = inputSettings.value, target = expectedTarget),
                awaitResolvedResolution()
            )
            inputSettings.value = inputSettings.value.copy(enabled = false)
            assertEquals(
                FloatingButtonResolution(settings = inputSettings.value, target = expectedTarget),
                awaitItem()
            )
            verify(exactly = 1) { mockShortcutSource.resolve(any()) }
            cancelAndIgnoreRemainingEvents()
        }
    }

    @Test
    fun `does not name a Locked private Shortcut from a stale classification`() = runTest {
        val inputPrivateApp: App = createPrivateApp(name = "Secret")
        val inputPrivateShortcut: ShortcutLaunchable = createShortcut(
            packageName = inputPrivateApp.packageName,
            profile = inputPrivateApp.profile,
            longLabel = "Secret action"
        )
        val inputState: MutableStateFlow<LaunchableState> =
            MutableStateFlow(createLoadedLaunchableState(launchables = emptyList()))
        val mockClassifier: IStoredKeyClassifier = mockk()
        every { mockClassifier.observe(any()) } returns flowOf(
            mapOf(inputPrivateShortcut.key to StoredKeyState.Present(launchable = inputPrivateShortcut))
        )
        val resolver: IFloatingButtonTargetResolver = IFloatingButtonTargetResolverImpl(
            launchableRepository = createLaunchableRepositoryMock(inputState),
            storedKeyClassifier = mockClassifier
        )
        val inputSettings: FloatingButtonSettings = createEnabledFloatingButtonSettings(key = inputPrivateShortcut.key)

        resolver.observe(flowOf(inputSettings)).test {
            assertEquals(
                FloatingButtonResolution(
                    settings = inputSettings,
                    target = FloatingButtonTarget.LaunchableTarget(launchable = inputPrivateShortcut)
                ),
                awaitResolvedResolution()
            )
            inputState.value = createLoadedLaunchableState(
                launchables = emptyList(),
                keptKeys = setOf(inputPrivateApp.profile.toProfileToken())
            )
            assertEquals(
                FloatingButtonResolution(settings = inputSettings, target = FloatingButtonTarget.Placeholder),
                awaitItem()
            )
            cancelAndIgnoreRemainingEvents()
        }
    }

    private suspend fun TurbineTestContext<FloatingButtonResolution>.awaitResolvedResolution(): FloatingButtonResolution {
        assertEquals(FloatingButtonTarget.Loading, awaitItem().target)
        return awaitItem()
    }
}
