package core.data.prefs

import app.cash.turbine.TurbineTestContext
import app.cash.turbine.test
import core.data.apps.model.App
import core.data.cleanup.IStoredKeyClassifier
import core.data.cleanup.StoredKeyState
import core.data.folders.Folder
import core.data.icons.model.Icon
import core.data.launchables.LaunchableReadiness
import core.data.launchables.LaunchableState
import core.data.launchables.model.Launchable
import core.data.shortcuts.IShortcutSource
import core.data.shortcuts.ShortcutKey
import core.data.shortcuts.ShortcutLaunchable
import core.data.shortcuts.ShortcutResolution
import core.data.testing.SHORTCUT_PLACEHOLDER_PACKAGE_NAME
import core.data.testing.ShortcutAppearanceCase
import core.data.testing.ShortcutPlaceholderNameCase
import core.data.testing.TEST_SDK
import core.data.testing.createApp
import core.data.testing.createEnabledFloatingButtonSettings
import core.data.testing.createFloatingButtonTargetResolver
import core.data.testing.createLaunchableRepositoryMock
import core.data.testing.createLoadedLaunchableState
import core.data.testing.createLockedPrivateAppState
import core.data.testing.createMarkedShortcutPlaceholderMarkDao
import core.data.testing.createPreferencesRepositoryMock
import core.data.testing.createPrivateApp
import core.data.testing.createShortcut
import core.data.testing.createShortcutIcon
import core.data.testing.createShortcutSourceMock
import core.data.testing.shortcutAppearanceCases
import core.data.testing.shortcutPlaceholderNameCases
import core.data.testing.shortcutPlaceholderNameTransition
import core.data.testing.shortcutPlaceholderState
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
        packageName = SHORTCUT_PLACEHOLDER_PACKAGE_NAME,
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
                    tapTarget = FloatingButtonTarget.LaunchableTarget(launchable = inputApp),
                    swipeUpTarget = FloatingButtonTarget.NotLaunchable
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
                    tapTarget = FloatingButtonTarget.LaunchableTarget(launchable = inputShortcut),
                    swipeUpTarget = FloatingButtonTarget.NotLaunchable
                ),
                awaitResolvedResolution()
            )
            cancelAndIgnoreRemainingEvents()
        }
    }

    @Test
    fun `updates a Shortcut Tap action icon live with the Icon appearance without Loading`() = runTest {
        val inputShortcutIcon: Icon = createShortcutIcon(
            packageName = inputShortcut.packageName,
            shortcutId = inputShortcut.shortcutId,
            profile = inputShortcut.profile
        )
        val inputCases: List<ShortcutAppearanceCase> = shortcutAppearanceCases(baseIcon = inputShortcutIcon)
        val inputSettingsFlow: MutableStateFlow<Settings> = MutableStateFlow(inputCases.first().settings)
        val mockShortcutSource: IShortcutSource = createShortcutSourceMock(
            resolution = MutableStateFlow(ShortcutResolution(shortcuts = mapOf(inputShortcutKey to inputShortcut)))
        )
        val resolver: IFloatingButtonTargetResolver = createFloatingButtonTargetResolver(
            launchableRepository = createLaunchableRepositoryMock(launchables = listOf(inputApp)),
            shortcutSource = mockShortcutSource,
            preferencesRepository = createPreferencesRepositoryMock(settingsFlow = inputSettingsFlow)
        )
        val inputSettings: FloatingButtonSettings = createEnabledFloatingButtonSettings(key = inputShortcut.key)
        resolver.observe(flowOf(inputSettings)).test {
            for ((index: Int, inputCase: ShortcutAppearanceCase) in inputCases.withIndex()) {
                val expectedResolution: FloatingButtonResolution = FloatingButtonResolution(
                    settings = inputSettings,
                    tapTarget = FloatingButtonTarget.LaunchableTarget(
                        launchable = inputShortcut.copy(icon = inputCase.expectedIcon)
                    ),
                    swipeUpTarget = FloatingButtonTarget.NotLaunchable
                )
                if (index == 0) {
                    assertEquals(expectedResolution, awaitResolvedResolution())
                } else {
                    inputSettingsFlow.value = inputCase.settings
                    assertEquals(expectedResolution, awaitItem())
                }
            }
            verify(exactly = 1) { mockShortcutSource.resolve(any()) }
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
                    tapTarget = FloatingButtonTarget.LaunchableTarget(launchable = inputStandaloneShortcut),
                    swipeUpTarget = FloatingButtonTarget.NotLaunchable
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
                actualResolution.tapTarget as? FloatingButtonTarget.LaunchableTarget ?: error("Expected a Shortcut target")
            assertEquals(inputDisabledShortcut, actualTarget.launchable)
            assertTrue(actualTarget.launchable.isDisabled)
            cancelAndIgnoreRemainingEvents()
        }
    }

    @Test
    fun `shows a Shortcut placeholder for a restored Shortcut key`() = runTest {
        val inputState: MutableStateFlow<LaunchableState> = MutableStateFlow(
            shortcutPlaceholderState(launchables = listOf(inputApp))
        )
        val inputPlaceholder: PlaceholderResolverCase = createPlaceholderResolver(
            slot = FloatingButtonActionSlot.Tap,
            inputState = inputState
        )

        inputPlaceholder.resolver.observe(flowOf(inputPlaceholder.settings)).test {
            val actualTarget: FloatingButtonTarget.LaunchableTarget =
                awaitResolvedResolution().tapTarget as? FloatingButtonTarget.LaunchableTarget ?: error("Expected a Shortcut placeholder")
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
            assertEquals(FloatingButtonTarget.Placeholder, awaitResolvedResolution().tapTarget)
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
            assertEquals(FloatingButtonTarget.Placeholder, awaitResolvedResolution().tapTarget)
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
            state = MutableStateFlow(createLockedPrivateAppState(app = inputPrivateApp))
        )
        val resolver: IFloatingButtonTargetResolver = createFloatingButtonTargetResolver(
            launchableRepository = mockLaunchableRepository,
            shortcutSource = createShortcutSourceMock(
                resolution = MutableStateFlow(ShortcutResolution(shortcuts = mapOf(inputPrivateKey to inputPrivateShortcut)))
            )
        )

        resolver.observe(flowOf(inputSettings)).test {
            assertEquals(FloatingButtonTarget.Placeholder, awaitItem().tapTarget)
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
            assertEquals(
                FloatingButtonResolution(
                    settings = inputSettings,
                    tapTarget = FloatingButtonTarget.Loading,
                    swipeUpTarget = FloatingButtonTarget.NotLaunchable
                ),
                awaitItem()
            )
            resolutionFlow.emit(ShortcutResolution(shortcuts = mapOf(inputShortcutKey to inputShortcut)))
            assertEquals(
                FloatingButtonResolution(
                    settings = inputSettings,
                    tapTarget = FloatingButtonTarget.LaunchableTarget(launchable = inputShortcut),
                    swipeUpTarget = FloatingButtonTarget.NotLaunchable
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
                assertEquals(
                    FloatingButtonResolution(
                        settings = inputSettings,
                        tapTarget = FloatingButtonTarget.Loading,
                        swipeUpTarget = FloatingButtonTarget.NotLaunchable
                    ),
                    awaitItem()
                )
                inputState.value = inputLoadedState
                assertEquals(
                    FloatingButtonResolution(
                        settings = inputSettings,
                        tapTarget = FloatingButtonTarget.LaunchableTarget(launchable = inputTarget),
                        swipeUpTarget = FloatingButtonTarget.NotLaunchable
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
                FloatingButtonResolution(
                    settings = inputSettings,
                    tapTarget = FloatingButtonTarget.NotLaunchable,
                    swipeUpTarget = FloatingButtonTarget.NotLaunchable
                ),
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
            assertEquals(
                FloatingButtonResolution(
                    settings = inputSettings,
                    tapTarget = FloatingButtonTarget.Loading,
                    swipeUpTarget = FloatingButtonTarget.NotLaunchable
                ),
                awaitItem()
            )
            inputState.value = createLoadedLaunchableState(launchables = emptyList())
            assertEquals(
                FloatingButtonResolution(
                    settings = inputSettings,
                    tapTarget = FloatingButtonTarget.NotLaunchable,
                    swipeUpTarget = FloatingButtonTarget.NotLaunchable
                ),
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
                    tapTarget = FloatingButtonTarget.LaunchableTarget(launchable = inputFolder),
                    swipeUpTarget = FloatingButtonTarget.NotLaunchable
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
                    tapTarget = FloatingButtonTarget.LaunchableTarget(launchable = inputShortcut),
                    swipeUpTarget = FloatingButtonTarget.NotLaunchable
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
                    tapTarget = FloatingButtonTarget.LaunchableTarget(launchable = inputUpdatedShortcut),
                    swipeUpTarget = FloatingButtonTarget.NotLaunchable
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
                FloatingButtonResolution(
                    settings = inputSettings.value,
                    tapTarget = expectedTarget,
                    swipeUpTarget = FloatingButtonTarget.NotLaunchable
                ),
                awaitResolvedResolution()
            )
            inputSettings.value = inputSettings.value.copy(enabled = false)
            assertEquals(
                FloatingButtonResolution(
                    settings = inputSettings.value,
                    tapTarget = expectedTarget,
                    swipeUpTarget = FloatingButtonTarget.NotLaunchable
                ),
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
                    tapTarget = FloatingButtonTarget.LaunchableTarget(launchable = inputPrivateShortcut),
                    swipeUpTarget = FloatingButtonTarget.NotLaunchable
                ),
                awaitResolvedResolution()
            )
            inputState.value = createLockedPrivateAppState(app = inputPrivateApp)
            assertEquals(
                FloatingButtonResolution(
                    settings = inputSettings,
                    tapTarget = FloatingButtonTarget.Placeholder,
                    swipeUpTarget = FloatingButtonTarget.NotLaunchable
                ),
                awaitItem()
            )
            cancelAndIgnoreRemainingEvents()
        }
    }

    @Test
    fun `resolves every Launchable kind for the Swipe-up action`() = runTest {
        val inputFolder: Folder = Folder(folderId = 1L, name = "Work")
        val inputStandaloneShortcut: ShortcutLaunchable = inputShortcut.copy(longLabel = "Standalone", name = "Standalone")
        val inputLaunchables: List<Launchable> = listOf(inputApp, inputFolder, inputStandaloneShortcut)
        val inputState: MutableStateFlow<LaunchableState> = MutableStateFlow(
            createLoadedLaunchableState(launchables = inputLaunchables, folders = listOf(inputFolder))
        )
        val resolver: IFloatingButtonTargetResolver = createFloatingButtonTargetResolver(
            launchableRepository = createLaunchableRepositoryMock(inputState),
            shortcutSource = createShortcutSourceMock(
                resolution = MutableStateFlow(ShortcutResolution(shortcuts = mapOf(inputShortcutKey to inputShortcut)))
            )
        )

        for (inputTarget in inputLaunchables) {
            val inputSettings: FloatingButtonSettings = FloatingButtonSettings(
                enabled = true,
                tapAction = TapAction.OpenSearch,
                swipeUpAction = TapAction.Launchable(key = inputTarget.key)
            )
            resolver.observe(flowOf(inputSettings)).test {
                assertEquals(
                    FloatingButtonResolution(
                        settings = inputSettings,
                        tapTarget = FloatingButtonTarget.NotLaunchable,
                        swipeUpTarget = FloatingButtonTarget.LaunchableTarget(launchable = inputTarget)
                    ),
                    awaitItem()
                )
            }
        }
    }

    @Test
    fun `resolves an unset, None or fixed-choice Swipe-up action as not a Launchable without loading`() = runTest {
        val inputState: MutableStateFlow<LaunchableState> = MutableStateFlow(
            createLoadedLaunchableState(launchables = emptyList(), readiness = LaunchableReadiness.Loading)
        )
        val resolver: IFloatingButtonTargetResolver = createFloatingButtonTargetResolver(
            launchableRepository = createLaunchableRepositoryMock(inputState)
        )
        val inputSwipeUpActions: List<TapAction?> =
            listOf(null, TapAction.SystemDefault, TapAction.Nothing, TapAction.OpenSearch, TapAction.OpenAgenda)

        for (inputSwipeUpAction in inputSwipeUpActions) {
            val inputSettings: FloatingButtonSettings = FloatingButtonSettings(
                enabled = true,
                tapAction = TapAction.OpenSearch,
                swipeUpAction = inputSwipeUpAction
            )
            resolver.observe(flowOf(inputSettings)).test {
                assertEquals(
                    FloatingButtonResolution(
                        settings = inputSettings,
                        tapTarget = FloatingButtonTarget.NotLaunchable,
                        swipeUpTarget = FloatingButtonTarget.NotLaunchable
                    ),
                    awaitItem()
                )
                cancelAndIgnoreRemainingEvents()
            }
        }
    }

    @Test
    fun `shows a Swipe-up placeholder when its target is gone or Locked`() = runTest {
        val inputPrivateApp: App = createPrivateApp(name = "Secret")
        val inputCases: List<Pair<String, LaunchableState>> = listOf(
            "gone" to createLoadedLaunchableState(launchables = listOf(inputApp)),
            "Locked" to createLockedPrivateAppState(app = inputPrivateApp)
        )
        for ((inputKey, inputState) in inputCases) {
            val inputSettings: FloatingButtonSettings = FloatingButtonSettings(
                enabled = true,
                tapAction = TapAction.OpenSearch,
                swipeUpAction = TapAction.Launchable(key = inputKey)
            )
            val resolver: IFloatingButtonTargetResolver = createFloatingButtonTargetResolver(
                launchableRepository = createLaunchableRepositoryMock(MutableStateFlow(inputState))
            )
            resolver.observe(flowOf(inputSettings)).test {
                assertEquals(
                    FloatingButtonResolution(
                        settings = inputSettings,
                        tapTarget = FloatingButtonTarget.NotLaunchable,
                        swipeUpTarget = FloatingButtonTarget.Placeholder
                    ),
                    awaitItem()
                )
            }
        }
    }

    @Test
    fun `emits Loading until a Swipe-up Shortcut resolves`() = runTest {
        val inputSettings: FloatingButtonSettings = FloatingButtonSettings(
            enabled = true,
            tapAction = TapAction.OpenSearch,
            swipeUpAction = TapAction.Launchable(key = inputShortcut.key)
        )
        val resolutionFlow: MutableSharedFlow<ShortcutResolution> = MutableSharedFlow()
        val mockShortcutSource: IShortcutSource = mockk()
        every { mockShortcutSource.resolve(any()) } returns resolutionFlow
        val resolver: IFloatingButtonTargetResolver = createFloatingButtonTargetResolver(
            launchableRepository = createLaunchableRepositoryMock(launchables = listOf(inputApp)),
            shortcutSource = mockShortcutSource
        )

        resolver.observe(flowOf(inputSettings)).test {
            assertEquals(
                FloatingButtonResolution(
                    settings = inputSettings,
                    tapTarget = FloatingButtonTarget.NotLaunchable,
                    swipeUpTarget = FloatingButtonTarget.Loading
                ),
                awaitItem()
            )
            resolutionFlow.emit(ShortcutResolution(shortcuts = mapOf(inputShortcutKey to inputShortcut)))
            assertEquals(
                FloatingButtonResolution(
                    settings = inputSettings,
                    tapTarget = FloatingButtonTarget.NotLaunchable,
                    swipeUpTarget = FloatingButtonTarget.LaunchableTarget(launchable = inputShortcut)
                ),
                awaitItem()
            )
            cancelAndIgnoreRemainingEvents()
        }
    }

    @Test
    fun `does not return the Tap target to Loading when the Swipe-up action changes`() = runTest {
        val inputSettings: MutableStateFlow<FloatingButtonSettings> = MutableStateFlow(
            FloatingButtonSettings(
                enabled = true,
                tapAction = TapAction.Launchable(key = inputApp.key),
                swipeUpAction = TapAction.OpenSearch
            )
        )
        val resolver: IFloatingButtonTargetResolver = createFloatingButtonTargetResolver(
            launchableRepository = createLaunchableRepositoryMock(launchables = listOf(inputApp))
        )

        resolver.observe(inputSettings).test {
            assertEquals(
                FloatingButtonResolution(
                    settings = inputSettings.value,
                    tapTarget = FloatingButtonTarget.LaunchableTarget(launchable = inputApp),
                    swipeUpTarget = FloatingButtonTarget.NotLaunchable
                ),
                awaitItem()
            )
            inputSettings.value = inputSettings.value.copy(swipeUpAction = TapAction.OpenAgenda)
            assertEquals(
                FloatingButtonResolution(
                    settings = inputSettings.value,
                    tapTarget = FloatingButtonTarget.LaunchableTarget(launchable = inputApp),
                    swipeUpTarget = FloatingButtonTarget.NotLaunchable
                ),
                awaitItem()
            )
            cancelAndIgnoreRemainingEvents()
        }
    }

    @Test
    fun `does not return the Swipe-up target to Loading when the Tap action changes`() = runTest {
        val inputSettings: MutableStateFlow<FloatingButtonSettings> = MutableStateFlow(
            FloatingButtonSettings(
                enabled = true,
                tapAction = TapAction.OpenSearch,
                swipeUpAction = TapAction.Launchable(key = inputApp.key)
            )
        )
        val resolver: IFloatingButtonTargetResolver = createFloatingButtonTargetResolver(
            launchableRepository = createLaunchableRepositoryMock(launchables = listOf(inputApp))
        )

        resolver.observe(inputSettings).test {
            assertEquals(
                FloatingButtonResolution(
                    settings = inputSettings.value,
                    tapTarget = FloatingButtonTarget.NotLaunchable,
                    swipeUpTarget = FloatingButtonTarget.LaunchableTarget(launchable = inputApp)
                ),
                awaitItem()
            )
            inputSettings.value = inputSettings.value.copy(tapAction = TapAction.OpenAgenda)
            assertEquals(
                FloatingButtonResolution(
                    settings = inputSettings.value,
                    tapTarget = FloatingButtonTarget.NotLaunchable,
                    swipeUpTarget = FloatingButtonTarget.LaunchableTarget(launchable = inputApp)
                ),
                awaitItem()
            )
            cancelAndIgnoreRemainingEvents()
        }
    }

    @Test
    fun `does not return either action to Loading when the Launchables change`() = runTest {
        val inputFolder: Folder = Folder(folderId = 1L, name = "Work")
        val inputSettings: FloatingButtonSettings = FloatingButtonSettings(
            enabled = true,
            tapAction = TapAction.Launchable(key = inputApp.key),
            swipeUpAction = TapAction.Launchable(key = inputFolder.key)
        )
        val inputState: MutableStateFlow<LaunchableState> = MutableStateFlow(
            createLoadedLaunchableState(launchables = listOf(inputApp), folders = listOf(inputFolder))
        )
        val resolver: IFloatingButtonTargetResolver = createFloatingButtonTargetResolver(
            launchableRepository = createLaunchableRepositoryMock(inputState)
        )

        resolver.observe(flowOf(inputSettings)).test {
            assertEquals(
                FloatingButtonResolution(
                    settings = inputSettings,
                    tapTarget = FloatingButtonTarget.LaunchableTarget(launchable = inputApp),
                    swipeUpTarget = FloatingButtonTarget.LaunchableTarget(launchable = inputFolder)
                ),
                awaitItem()
            )
            val inputUpdatedApp: App = inputApp.copy(name = "Maps Updated")
            inputState.value = createLoadedLaunchableState(
                launchables = listOf(inputUpdatedApp),
                folders = listOf(inputFolder)
            )
            assertEquals(
                FloatingButtonResolution(
                    settings = inputSettings,
                    tapTarget = FloatingButtonTarget.LaunchableTarget(launchable = inputUpdatedApp),
                    swipeUpTarget = FloatingButtonTarget.LaunchableTarget(launchable = inputFolder)
                ),
                awaitItem()
            )
            cancelAndIgnoreRemainingEvents()
        }
    }

    @Test
    fun `names a restored Shortcut placeholder after its Package representative for each Floating button action`() = runTest {
        for (slot in FloatingButtonActionSlot.entries) {
            for (inputCase in shortcutPlaceholderNameCases()) {
                val inputState: MutableStateFlow<LaunchableState> = MutableStateFlow(
                    shortcutPlaceholderState(launchables = inputCase.launchables)
                )
                val inputPlaceholder: PlaceholderResolverCase = createPlaceholderResolver(slot = slot, inputState = inputState)

                inputPlaceholder.resolver.observe(flowOf(inputPlaceholder.settings)).test {
                    val actualResolution: FloatingButtonResolution = awaitResolvedResolution()

                    assertEquals(inputCase.expectedName, actualResolution.placeholderNameFor(slot = slot))
                    cancelAndIgnoreRemainingEvents()
                }
            }
        }
    }

    @Test
    fun `updates a Shortcut placeholder name live as its Package representative changes for each Floating button action`() = runTest {
        val inputTransition: List<ShortcutPlaceholderNameCase> = shortcutPlaceholderNameTransition()
        for (slot in FloatingButtonActionSlot.entries) {
            val mockShortcutSource: IShortcutSource = createShortcutSourceMock()
            val inputState: MutableStateFlow<LaunchableState> = MutableStateFlow(
                shortcutPlaceholderState(launchables = inputTransition.first().launchables)
            )
            val inputPlaceholder: PlaceholderResolverCase = createPlaceholderResolver(
                slot = slot,
                inputState = inputState,
                mockShortcutSource = mockShortcutSource
            )

            inputPlaceholder.resolver.observe(flowOf(inputPlaceholder.settings)).test {
                assertEquals(
                    inputTransition.first().expectedName,
                    awaitResolvedResolution().placeholderNameFor(slot = slot)
                )
                for (inputStep in inputTransition.drop(1)) {
                    inputState.value = shortcutPlaceholderState(launchables = inputStep.launchables)
                    assertEquals(inputStep.expectedName, awaitItem().placeholderNameFor(slot = slot))
                }
                verify(exactly = 1) { mockShortcutSource.resolve(any()) }
                cancelAndIgnoreRemainingEvents()
            }
        }
    }

    private fun createPlaceholderResolver(
        slot: FloatingButtonActionSlot,
        inputState: MutableStateFlow<LaunchableState>,
        mockShortcutSource: IShortcutSource = createShortcutSourceMock()
    ): PlaceholderResolverCase {
        val inputSettings: FloatingButtonSettings = FloatingButtonSettings(enabled = true).withAction(
            slot = slot,
            action = TapAction.Launchable(key = inputShortcut.key)
        )
        val mockLaunchableRepository = createLaunchableRepositoryMock(inputState)
        return PlaceholderResolverCase(
            settings = inputSettings,
            resolver = createFloatingButtonTargetResolver(
                launchableRepository = mockLaunchableRepository,
                shortcutSource = mockShortcutSource,
                shortcutPlaceholderMarkDao = createMarkedShortcutPlaceholderMarkDao(key = inputShortcutKey)
            )
        )
    }

    private suspend fun TurbineTestContext<FloatingButtonResolution>.awaitResolvedResolution(): FloatingButtonResolution {
        while (true) {
            val actualResolution: FloatingButtonResolution = awaitItem()
            if (actualResolution.tapTarget != FloatingButtonTarget.Loading &&
                actualResolution.swipeUpTarget != FloatingButtonTarget.Loading
            ) {
                return actualResolution
            }
        }
    }
}

private fun FloatingButtonResolution.placeholderNameFor(slot: FloatingButtonActionSlot): String? =
    (targetFor(slot = slot) as? FloatingButtonTarget.LaunchableTarget)
        ?.launchable?.takeIf { launchable -> launchable.isPlaceholder }?.name

private data class PlaceholderResolverCase(val settings: FloatingButtonSettings, val resolver: IFloatingButtonTargetResolver)
