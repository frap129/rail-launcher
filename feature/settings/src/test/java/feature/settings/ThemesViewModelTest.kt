package feature.settings

import android.net.Uri
import androidx.lifecycle.ViewModelStore
import app.cash.turbine.test
import core.data.appearance.ThemeMode
import core.data.files.FileShareRequest
import core.data.fonts.IImportedFontStore
import core.data.testing.MainDispatcherRule
import core.data.testing.TEST_OTHER_THEME_NAME
import core.data.testing.TEST_SDK
import core.data.testing.TEST_THEME_FILE_NAME
import core.data.testing.TEST_THEME_IMPORT_PREVIEW
import core.data.testing.TEST_THEME_NAME
import core.data.testing.TEST_THEME_URI
import core.data.testing.TEST_WALLPAPER_DRAFT_NAME
import core.data.testing.TEST_WALLPAPER_STORED_NAME
import core.data.testing.createImportedFontStoreMock
import core.data.testing.createTheme
import core.data.testing.createThemeExportRepositoryMock
import core.data.testing.createThemeImportRepositoryMock
import core.data.testing.createThemeWallpaperStoreMock
import core.data.testing.createWallpaperSourceMock
import core.data.testing.createWallpaperSourceRecording
import core.data.testing.formatDuplicateThemeName
import core.data.themes.IThemeExportRepository
import core.data.themes.IThemeImportRepository
import core.data.themes.IThemeRepository
import core.data.themes.ReadyMadeTheme
import core.data.themes.Theme
import core.data.themes.ThemeDuplicateNameFormatter
import core.data.themes.ThemeExportState
import core.data.themes.ThemeImportCommitResult
import core.data.themes.ThemeImportPreview
import core.data.themes.ThemeImportPreviewResult
import core.data.themes.ThemeImportRejection
import core.data.themes.ThemeSnapshot
import core.data.themes.ThemeWallpaper
import core.data.wallpapers.IThemeWallpaperStore
import core.data.wallpapers.IWallpaperSource
import core.data.wallpapers.WallpaperTarget
import io.mockk.Runs
import io.mockk.coEvery
import io.mockk.coVerify
import io.mockk.just
import io.mockk.mockk
import io.mockk.verify
import java.io.File
import java.io.IOException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.Job
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.collect
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestResult
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import kotlinx.coroutines.withContext
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

private val testDuplicateNameFormatter: ThemeDuplicateNameFormatter = ::formatDuplicateThemeName

private class ReadyMadeEditTestSetup(
    val readyMadeTheme: ReadyMadeTheme,
    val mockThemeRepository: IThemeRepository,
    val viewModel: ThemesViewModel
)

private class WallpaperGateTestSetup(
    val mockThemeRepository: IThemeRepository,
    val mockThemeImportRepository: IThemeImportRepository,
    val wallpaperGate: CompletableDeferred<Boolean>,
    val actualSetTargets: List<WallpaperTarget>,
    val viewModel: ThemesViewModel
)

@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
@Config(manifest = Config.NONE, sdk = [TEST_SDK])
class ThemesViewModelTest {
    @get:Rule
    val mainDispatcherRule: MainDispatcherRule = MainDispatcherRule()

    @Test
    fun `loads the saved themes`() = runTest {
        val inputTheme: Theme = createTheme()
        val mockThemeRepository: IThemeRepository = createThemeRepositoryMock(MutableStateFlow(listOf(inputTheme)))
        val viewModel: ThemesViewModel = createThemesViewModel(themeRepository = mockThemeRepository)

        assertNull(viewModel.themes.value)
        viewModel.themes.test {
            advanceUntilIdle()
            assertEquals(listOf(inputTheme), expectMostRecentItem())
        }
    }

    @Test
    fun `reads the stored Imported fonts when created`() = runTest {
        val mockImportedFontStore: IImportedFontStore = createImportedFontStoreMock()
        val mockThemeRepository: IThemeRepository = createThemeRepositoryMock()

        createThemesViewModel(themeRepository = mockThemeRepository, importedFontStore = mockImportedFontStore)
        advanceUntilIdle()

        coVerify(exactly = 1) { mockImportedFontStore.refresh() }
    }

    @Test
    fun `saves the current look under the theme name`() = runTest {
        val mockThemeRepository: IThemeRepository = createThemeRepositoryMock()
        coEvery { mockThemeRepository.saveTheme(name = TEST_THEME_NAME) } just Runs
        val viewModel: ThemesViewModel = createThemesViewModel(themeRepository = mockThemeRepository)

        viewModel.saveTheme(name = TEST_THEME_NAME)
        advanceUntilIdle()

        coVerify(exactly = 1) { mockThemeRepository.saveTheme(name = TEST_THEME_NAME) }
    }

    @Test
    fun `applies a theme and announces it with its name and the look before it for Undo`() = runTest {
        val inputName: String = TEST_READY_MADE_THEME_NAME
        val inputSnapshot: ThemeSnapshot = TEST_READY_MADE_SNAPSHOT
        val inputPreviousLook: ThemeSnapshot = ThemeSnapshot(themeMode = ThemeMode.LIGHT)
        val mockThemeRepository: IThemeRepository = createThemeRepositoryMock()
        coEvery { mockThemeRepository.applyTheme(snapshot = inputSnapshot) } returns inputPreviousLook
        val viewModel: ThemesViewModel = createThemesViewModel(themeRepository = mockThemeRepository)

        viewModel.applyTheme(name = inputName, snapshot = inputSnapshot, wallpaperApplication = ThemeWallpaperApplication.None)
        advanceUntilIdle()
        assertEquals(
            ThemeAppliedEvent(
                themeName = inputName,
                previousLook = inputPreviousLook,
                wallpaperOutcome = ThemeWallpaperOutcome.NONE,
                id = 1L
            ),
            viewModel.themeAppliedState.value
        )
        coVerify(exactly = 1) { mockThemeRepository.applyTheme(snapshot = inputSnapshot) }
    }

    @Test
    fun `applies a theme's wallpaper to Home only`() = runTest {
        val inputWallpaperFile: File = File("home-wallpaper.jpg")
        val inputTargets: MutableList<Pair<File, WallpaperTarget>> = mutableListOf()
        val inputTheme: Theme = createTheme(wallpaper = ThemeWallpaper.Stored(fileName = TEST_WALLPAPER_STORED_NAME))
        val inputPreviousLook: ThemeSnapshot = ThemeSnapshot(themeMode = ThemeMode.LIGHT)
        val mockThemeRepository: IThemeRepository = createThemeRepositoryMock()
        coEvery { mockThemeRepository.applyTheme(snapshot = inputTheme.snapshot) } returns inputPreviousLook
        val mockWallpaperStore: IThemeWallpaperStore = createThemeWallpaperStoreMock(file = { inputWallpaperFile })
        val mockWallpaperSource: IWallpaperSource = createWallpaperSourceRecording { file: File, target: WallpaperTarget ->
            inputTargets +=
                file to target
        }
        val viewModel: ThemesViewModel = createThemesViewModel(
            themeRepository = mockThemeRepository,
            wallpaperStore = mockWallpaperStore,
            wallpaperSource = mockWallpaperSource
        )

        viewModel.applyTheme(
            name = TEST_THEME_NAME,
            snapshot = inputTheme.snapshot,
            wallpaperApplication = ThemeWallpaperApplication.ToTarget(
                wallpaper = requireNotNull(inputTheme.wallpaper),
                target = WallpaperTarget.HOME
            )
        )
        advanceUntilIdle()

        assertEquals(
            ThemeAppliedEvent(
                themeName = TEST_THEME_NAME,
                previousLook = inputPreviousLook,
                wallpaperOutcome = ThemeWallpaperOutcome.APPLIED,
                id = 1L
            ),
            viewModel.themeAppliedState.value
        )
        assertEquals(listOf(inputWallpaperFile to WallpaperTarget.HOME), inputTargets)
    }

    @Test
    fun `applies a theme's wallpaper to both screens`() = runTest {
        val inputWallpaperFile: File = File("both-wallpaper.jpg")
        val inputTargets: MutableList<WallpaperTarget> = mutableListOf()
        val inputTheme: Theme = createTheme(wallpaper = ThemeWallpaper.Stored(fileName = TEST_WALLPAPER_STORED_NAME))
        val mockThemeRepository: IThemeRepository = createThemeRepositoryMock()
        coEvery { mockThemeRepository.applyTheme(snapshot = inputTheme.snapshot) } returns ThemeSnapshot()
        val viewModel: ThemesViewModel = createThemesViewModel(
            themeRepository = mockThemeRepository,
            wallpaperStore = createThemeWallpaperStoreMock(file = { inputWallpaperFile }),
            wallpaperSource = createWallpaperSourceRecording { _: File, target: WallpaperTarget -> inputTargets += target }
        )
        viewModel.applyTheme(
            name = TEST_THEME_NAME,
            snapshot = inputTheme.snapshot,
            wallpaperApplication = ThemeWallpaperApplication.ToTarget(
                wallpaper = requireNotNull(inputTheme.wallpaper),
                target = WallpaperTarget.BOTH
            )
        )
        advanceUntilIdle()
        assertEquals(listOf(WallpaperTarget.BOTH), inputTargets)
    }

    @Test
    fun `never changes the wallpaper for a theme without one`() = runTest {
        val inputPreviousLook: ThemeSnapshot = ThemeSnapshot(themeMode = ThemeMode.LIGHT)
        val mockThemeRepository: IThemeRepository = createThemeRepositoryMock()
        coEvery { mockThemeRepository.applyTheme(snapshot = any()) } returns inputPreviousLook
        val mockWallpaperSource: IWallpaperSource = mockk<IWallpaperSource>(relaxed = true)
        val viewModel: ThemesViewModel = createThemesViewModel(
            themeRepository = mockThemeRepository,
            wallpaperSource = mockWallpaperSource
        )
        viewModel.applyTheme(name = TEST_THEME_NAME, snapshot = ThemeSnapshot(), wallpaperApplication = ThemeWallpaperApplication.None)
        advanceUntilIdle()
        assertEquals(
            ThemeAppliedEvent(
                themeName = TEST_THEME_NAME,
                previousLook = inputPreviousLook,
                wallpaperOutcome = ThemeWallpaperOutcome.NONE,
                id = 1L
            ),
            viewModel.themeAppliedState.value
        )
        coVerify(exactly = 0) { mockWallpaperSource.setWallpaper(any(), any()) }
    }

    @Test
    fun `keeps Undo working when changing the wallpaper fails after the settings were applied`() = runTest {
        val inputWallpaperFile: File = File("failing-wallpaper.jpg")
        val inputTheme: Theme = createTheme(wallpaper = ThemeWallpaper.Stored(fileName = TEST_WALLPAPER_STORED_NAME))
        val inputPreviousLook: ThemeSnapshot = ThemeSnapshot(themeMode = ThemeMode.LIGHT)
        val mockThemeRepository: IThemeRepository = createThemeRepositoryMock()
        coEvery { mockThemeRepository.applyTheme(snapshot = inputTheme.snapshot) } returns inputPreviousLook
        coEvery { mockThemeRepository.undoApply(previousLook = inputPreviousLook) } just Runs
        val viewModel: ThemesViewModel = createThemesViewModel(
            themeRepository = mockThemeRepository,
            wallpaperStore = createThemeWallpaperStoreMock(file = { inputWallpaperFile }),
            wallpaperSource = createWallpaperSourceMock(result = false)
        )
        viewModel.applyTheme(
            name = TEST_THEME_NAME,
            snapshot = inputTheme.snapshot,
            wallpaperApplication = ThemeWallpaperApplication.ToTarget(
                wallpaper = requireNotNull(inputTheme.wallpaper),
                target = WallpaperTarget.HOME
            )
        )
        advanceUntilIdle()
        val actualState: ThemeAppliedEvent = requireNotNull(viewModel.themeAppliedState.value)
        assertEquals(
            ThemeAppliedEvent(
                themeName = TEST_THEME_NAME,
                previousLook = inputPreviousLook,
                wallpaperOutcome = ThemeWallpaperOutcome.FAILED,
                id = 1L
            ),
            actualState
        )
        viewModel.undoApply(previousLook = actualState.previousLook)
        advanceUntilIdle()
        coVerify(exactly = 1) { mockThemeRepository.undoApply(previousLook = inputPreviousLook) }
    }

    @Test
    fun `reports an unavailable wallpaper when the wallpaper file is missing`() {
        val mockWallpaperStore: IThemeWallpaperStore = createThemeWallpaperStoreMock(file = { null })

        assertUnavailableWallpaperApply(mockWallpaperStore = mockWallpaperStore)
    }

    @Test
    fun `reports an unavailable wallpaper when the wallpaper file is damaged`() {
        val inputWallpaperFile: File = File("damaged-wallpaper.jpg")
        val mockWallpaperStore: IThemeWallpaperStore = createThemeWallpaperStoreMock(
            file = { inputWallpaperFile },
            usableFile = { null }
        )

        assertUnavailableWallpaperApply(mockWallpaperStore = mockWallpaperStore)
    }

    @Test
    fun `a double tap applies a theme only once`() = runTest {
        val inputResult: CompletableDeferred<ThemeSnapshot> = CompletableDeferred()
        val mockThemeRepository: IThemeRepository = createThemeRepositoryMock()
        coEvery { mockThemeRepository.applyTheme(snapshot = any()) } coAnswers { inputResult.await() }
        val viewModel: ThemesViewModel = createThemesViewModel(themeRepository = mockThemeRepository)
        viewModel.applyTheme(name = TEST_THEME_NAME, snapshot = ThemeSnapshot(), wallpaperApplication = ThemeWallpaperApplication.None)
        viewModel.applyTheme(name = TEST_THEME_NAME, snapshot = ThemeSnapshot(), wallpaperApplication = ThemeWallpaperApplication.None)
        coVerify(exactly = 1) { mockThemeRepository.applyTheme(snapshot = any()) }
        inputResult.complete(ThemeSnapshot())
        advanceUntilIdle()
        assertEquals(TEST_THEME_NAME, viewModel.themeAppliedState.value?.themeName)
    }

    @Test
    fun `exposes when a Theme is applying until it finishes`() = runTest {
        val inputGate: CompletableDeferred<ThemeSnapshot> = CompletableDeferred()
        val mockThemeRepository: IThemeRepository = createThemeRepositoryMock()
        coEvery { mockThemeRepository.applyTheme(any()) } coAnswers { inputGate.await() }
        val viewModel: ThemesViewModel = createThemesViewModel(themeRepository = mockThemeRepository)

        assertFalse(viewModel.isApplyingTheme.value)
        viewModel.applyTheme(
            name = TEST_THEME_NAME,
            snapshot = ThemeSnapshot(),
            wallpaperApplication = ThemeWallpaperApplication.None
        )
        assertTrue(viewModel.isApplyingTheme.value)
        inputGate.complete(ThemeSnapshot())
        advanceUntilIdle()

        assertFalse(viewModel.isApplyingTheme.value)
    }

    @Test
    fun `an import that applies counts as applying until it finishes`() = runTest {
        val inputCommitGate: CompletableDeferred<ThemeImportCommitResult> = CompletableDeferred()
        val mockThemeImportRepository: IThemeImportRepository = createThemeImportRepositoryMock()
        coEvery { mockThemeImportRepository.importPreviewedTheme(any()) } coAnswers { inputCommitGate.await() }
        val mockThemeRepository: IThemeRepository = createThemeRepositoryMock()
        val viewModel: ThemesViewModel = createThemesViewModel(
            themeRepository = mockThemeRepository,
            themeImportRepository = mockThemeImportRepository
        )
        viewModel.previewThemeImport(uri = TEST_THEME_URI)

        viewModel.addThemeImport(apply = true, wallpaperTarget = null)
        viewModel.applyTheme(
            name = TEST_THEME_NAME,
            snapshot = ThemeSnapshot(),
            wallpaperApplication = ThemeWallpaperApplication.None
        )

        assertTrue(viewModel.isApplyingTheme.value)
        coVerify(exactly = 0) { mockThemeRepository.applyTheme(any()) }
        inputCommitGate.complete(
            ThemeImportCommitResult.Imported(themeName = TEST_THEME_NAME, previousLook = null, wallpaper = null)
        )
        advanceUntilIdle()
        assertFalse(viewModel.isApplyingTheme.value)
        coVerify(exactly = 1) { mockThemeImportRepository.importPreviewedTheme(apply = true) }
    }

    @Test
    fun `ignores Add and apply while another Theme is applying`() = runTest {
        val inputApplyGate: CompletableDeferred<ThemeSnapshot> = CompletableDeferred()
        val mockThemeRepository: IThemeRepository = createThemeRepositoryMock()
        coEvery { mockThemeRepository.applyTheme(any()) } coAnswers { inputApplyGate.await() }
        val mockThemeImportRepository: IThemeImportRepository = createThemeImportRepositoryMock()
        val viewModel: ThemesViewModel = createThemesViewModel(
            themeRepository = mockThemeRepository,
            themeImportRepository = mockThemeImportRepository
        )
        viewModel.previewThemeImport(uri = TEST_THEME_URI)
        viewModel.applyTheme(
            name = TEST_THEME_NAME,
            snapshot = ThemeSnapshot(),
            wallpaperApplication = ThemeWallpaperApplication.None
        )

        viewModel.addThemeImport(apply = true, wallpaperTarget = null)

        assertEquals(ThemeImportState.Previewing(preview = TEST_THEME_IMPORT_PREVIEW), viewModel.themeImportState.value)
        coVerify(exactly = 0) { mockThemeImportRepository.importPreviewedTheme(any()) }
        inputApplyGate.complete(ThemeSnapshot())
        advanceUntilIdle()
        assertFalse(viewModel.isApplyingTheme.value)
    }

    @Test
    fun `clearing an earlier applied theme does not clear a newer apply`() = runTest {
        val mockThemeRepository: IThemeRepository = createThemeRepositoryMock()
        coEvery { mockThemeRepository.applyTheme(any()) } returns ThemeSnapshot()
        val viewModel: ThemesViewModel = createThemesViewModel(themeRepository = mockThemeRepository)
        viewModel.applyTheme(name = TEST_THEME_NAME, snapshot = ThemeSnapshot(), wallpaperApplication = ThemeWallpaperApplication.None)
        advanceUntilIdle()
        val actualFirst: ThemeAppliedEvent = requireNotNull(viewModel.themeAppliedState.value)
        viewModel.applyTheme(name = TEST_THEME_NAME, snapshot = ThemeSnapshot(), wallpaperApplication = ThemeWallpaperApplication.None)
        advanceUntilIdle()
        val actualSecond: ThemeAppliedEvent = requireNotNull(viewModel.themeAppliedState.value)
        assertNotEquals(actualFirst, actualSecond)
        viewModel.clearThemeApplied(event = actualFirst)
        assertEquals(actualSecond, viewModel.themeAppliedState.value)
        viewModel.clearThemeApplied(event = actualSecond)
        assertNull(viewModel.themeAppliedState.value)
    }

    @Test
    fun `applying the same theme twice emits a new applied event`() = runTest {
        val mockThemeRepository: IThemeRepository = createThemeRepositoryMock()
        coEvery { mockThemeRepository.applyTheme(any()) } returns ThemeSnapshot()
        val viewModel: ThemesViewModel = createThemesViewModel(themeRepository = mockThemeRepository)
        val actualEvents: MutableList<ThemeAppliedEvent> = mutableListOf()
        val actualJob: Job = launch(start = CoroutineStart.UNDISPATCHED) {
            viewModel.themeAppliedState.filterNotNull().collect { event: ThemeAppliedEvent -> actualEvents += event }
        }
        viewModel.applyTheme(name = TEST_THEME_NAME, snapshot = ThemeSnapshot(), wallpaperApplication = ThemeWallpaperApplication.None)
        advanceUntilIdle()
        viewModel.applyTheme(name = TEST_THEME_NAME, snapshot = ThemeSnapshot(), wallpaperApplication = ThemeWallpaperApplication.None)
        advanceUntilIdle()
        actualJob.cancel()
        assertEquals(2, actualEvents.size)
    }

    @Test
    fun `keeps the applied theme until cleared so a recreated screen still offers Undo`() = runTest {
        val inputPreviousLook: ThemeSnapshot = ThemeSnapshot(themeMode = ThemeMode.LIGHT)
        val mockThemeRepository: IThemeRepository = createThemeRepositoryMock()
        coEvery { mockThemeRepository.applyTheme(snapshot = any()) } returns inputPreviousLook
        val viewModel: ThemesViewModel = createThemesViewModel(themeRepository = mockThemeRepository)
        viewModel.applyTheme(name = TEST_THEME_NAME, snapshot = ThemeSnapshot(), wallpaperApplication = ThemeWallpaperApplication.None)
        advanceUntilIdle()
        val actualEvent: ThemeAppliedEvent = ThemeAppliedEvent(
            themeName = TEST_THEME_NAME,
            previousLook = inputPreviousLook,
            wallpaperOutcome = ThemeWallpaperOutcome.NONE,
            id = 1L
        )
        assertEquals(actualEvent, viewModel.themeAppliedState.value)
        viewModel.clearThemeApplied(event = actualEvent)
        assertNull(viewModel.themeAppliedState.value)
    }

    @Test
    fun `applies an imported theme's wallpaper to the chosen target`() = runTest {
        val inputWallpaperFile: File = File("imported-wallpaper.jpg")
        val inputTargets: MutableList<WallpaperTarget> = mutableListOf()
        val inputPreviousLook: ThemeSnapshot = ThemeSnapshot(themeMode = ThemeMode.LIGHT)
        val inputPreview: ThemeImportPreview = TEST_THEME_IMPORT_PREVIEW.copy(previewWallpaperFile = inputWallpaperFile)
        val mockThemeImportRepository: IThemeImportRepository = createThemeImportRepositoryMock(
            previewResult = ThemeImportPreviewResult.Ready(preview = inputPreview),
            commitResult = ThemeImportCommitResult.Imported(
                themeName = TEST_THEME_NAME,
                previousLook = inputPreviousLook,
                wallpaper = ThemeWallpaper.Stored(fileName = TEST_WALLPAPER_STORED_NAME)
            )
        )
        val viewModel: ThemesViewModel = createThemesViewModel(
            themeRepository = createThemeRepositoryMock(),
            themeImportRepository = mockThemeImportRepository,
            wallpaperStore = createThemeWallpaperStoreMock(file = { inputWallpaperFile }),
            wallpaperSource = createWallpaperSourceRecording { _: File, target: WallpaperTarget -> inputTargets += target }
        )

        viewModel.previewThemeImport(uri = TEST_THEME_URI)
        advanceUntilIdle()
        viewModel.addThemeImport(apply = true, wallpaperTarget = WallpaperTarget.BOTH)
        advanceUntilIdle()

        assertEquals(listOf(WallpaperTarget.BOTH), inputTargets)
        assertEquals(
            ThemeAppliedEvent(
                themeName = TEST_THEME_NAME,
                previousLook = inputPreviousLook,
                wallpaperOutcome = ThemeWallpaperOutcome.APPLIED,
                id = 1L
            ),
            viewModel.themeAppliedState.value
        )
    }

    @Test
    fun `renames a theme`() = runTest {
        val inputTheme: Theme = createTheme()
        val mockThemeRepository: IThemeRepository = createThemeRepositoryMock()
        coEvery { mockThemeRepository.renameTheme(theme = inputTheme, name = TEST_OTHER_THEME_NAME) } just Runs
        val viewModel: ThemesViewModel = createThemesViewModel(themeRepository = mockThemeRepository)

        viewModel.renameTheme(theme = inputTheme, name = TEST_OTHER_THEME_NAME)
        advanceUntilIdle()

        coVerify(exactly = 1) { mockThemeRepository.renameTheme(theme = inputTheme, name = TEST_OTHER_THEME_NAME) }
    }

    @Test
    fun `duplicates a theme with the duplicate name formatter`() = runTest {
        val inputTheme: Theme = createTheme()
        val inputFormatDuplicateName: ThemeDuplicateNameFormatter = ::formatDuplicateThemeName
        val mockThemeRepository: IThemeRepository = createThemeRepositoryMock()
        coEvery {
            mockThemeRepository.duplicateTheme(theme = inputTheme, formatDuplicateName = inputFormatDuplicateName)
        } just Runs
        val viewModel: ThemesViewModel = createThemesViewModel(themeRepository = mockThemeRepository)

        viewModel.duplicateTheme(theme = inputTheme, formatDuplicateName = inputFormatDuplicateName)
        advanceUntilIdle()

        coVerify(exactly = 1) {
            mockThemeRepository.duplicateTheme(theme = inputTheme, formatDuplicateName = inputFormatDuplicateName)
        }
    }

    @Test
    fun `deletes a theme`() = runTest {
        val inputTheme: Theme = createTheme()
        val mockThemeRepository: IThemeRepository = createThemeRepositoryMock()
        coEvery { mockThemeRepository.deleteTheme(theme = inputTheme) } just Runs
        val viewModel: ThemesViewModel = createThemesViewModel(themeRepository = mockThemeRepository)

        viewModel.deleteTheme(theme = inputTheme)
        advanceUntilIdle()

        coVerify(exactly = 1) { mockThemeRepository.deleteTheme(theme = inputTheme) }
    }

    @Test
    fun `undoes applying a theme with the look before it`() = runTest {
        val inputPreviousLook: ThemeSnapshot = ThemeSnapshot(themeMode = ThemeMode.LIGHT)
        val mockThemeRepository: IThemeRepository = createThemeRepositoryMock()
        coEvery { mockThemeRepository.undoApply(previousLook = inputPreviousLook) } just Runs
        val viewModel: ThemesViewModel = createThemesViewModel(themeRepository = mockThemeRepository)

        viewModel.undoApply(previousLook = inputPreviousLook)
        advanceUntilIdle()

        coVerify(exactly = 1) { mockThemeRepository.undoApply(previousLook = inputPreviousLook) }
    }

    @Test
    fun `loads the ready-made themes`() = runTest {
        val inputReadyMadeTheme: ReadyMadeTheme = createReadyMadeTheme()
        val mockThemeRepository: IThemeRepository = createThemeRepositoryMock()
        val viewModel: ThemesViewModel = createThemesViewModel(
            themeRepository = mockThemeRepository,
            readyMadeThemeRepository = createReadyMadeThemeRepositoryMock(MutableStateFlow(listOf(inputReadyMadeTheme)))
        )

        assertNull(viewModel.readyMadeThemes.value)
        viewModel.readyMadeThemes.test {
            advanceUntilIdle()
            assertEquals(listOf(inputReadyMadeTheme), expectMostRecentItem())
        }
    }

    @Test
    fun `edits a ready-made theme by duplicating it once and opens the new saved theme`() = runTest {
        val inputSetup: ReadyMadeEditTestSetup = createReadyMadeEditTestSetup()
        val inputNewThemeId: Long = 42L
        inputSetup.mockThemeRepository.stubReadyMadeThemeDuplicate(inputSetup.readyMadeTheme) { inputNewThemeId }

        inputSetup.viewModel.openThemeEditorEvents.test {
            inputSetup.viewModel.requestReadyMadeThemeEdit(inputSetup.readyMadeTheme)
            inputSetup.viewModel.requestReadyMadeThemeEdit(inputSetup.readyMadeTheme)
            assertEquals(ThemeEditorRequestedEvent(themeId = inputNewThemeId), awaitItem())
            expectNoEvents()
        }
        inputSetup.mockThemeRepository.verifyReadyMadeThemeDuplicate(theme = inputSetup.readyMadeTheme, expectedCalls = 1)
    }

    @Test
    fun `edits a ready-made theme again once the screen has opened the new saved theme`() = runTest {
        val inputSetup: ReadyMadeEditTestSetup = createReadyMadeEditTestSetup()
        val inputFirstThemeId: Long = 42L
        val inputSecondThemeId: Long = 43L
        var duplicateCalls: Int = 0
        inputSetup.mockThemeRepository.stubReadyMadeThemeDuplicate(inputSetup.readyMadeTheme) {
            duplicateCalls++
            if (duplicateCalls == 1) inputFirstThemeId else inputSecondThemeId
        }

        inputSetup.viewModel.openThemeEditorEvents.test {
            inputSetup.viewModel.requestReadyMadeThemeEdit(inputSetup.readyMadeTheme)
            assertEquals(ThemeEditorRequestedEvent(themeId = inputFirstThemeId), awaitItem())
            inputSetup.viewModel.finishEditingReadyMadeTheme()
            inputSetup.viewModel.requestReadyMadeThemeEdit(inputSetup.readyMadeTheme)
            assertEquals(ThemeEditorRequestedEvent(themeId = inputSecondThemeId), awaitItem())
            expectNoEvents()
        }
        inputSetup.mockThemeRepository.verifyReadyMadeThemeDuplicate(theme = inputSetup.readyMadeTheme, expectedCalls = 2)
    }

    @Test
    fun `edits a ready-made theme again after duplicating it throws`() = runTest {
        val inputSetup: ReadyMadeEditTestSetup = createReadyMadeEditTestSetup()
        val inputNewThemeId: Long = 42L
        var duplicateAttempts: Int = 0
        inputSetup.mockThemeRepository.stubReadyMadeThemeDuplicate(inputSetup.readyMadeTheme) {
            duplicateAttempts++
            if (duplicateAttempts == 1) throw IllegalStateException("duplicate failed")
            inputNewThemeId
        }

        inputSetup.viewModel.openThemeEditorEvents.test {
            inputSetup.viewModel.requestReadyMadeThemeEdit(inputSetup.readyMadeTheme)
            advanceUntilIdle()
            inputSetup.viewModel.requestReadyMadeThemeEdit(inputSetup.readyMadeTheme)
            assertEquals(ThemeEditorRequestedEvent(themeId = inputNewThemeId), awaitItem())
            expectNoEvents()
        }
        inputSetup.mockThemeRepository.verifyReadyMadeThemeDuplicate(theme = inputSetup.readyMadeTheme, expectedCalls = 2)
    }

    @Test
    fun `edits a ready-made theme again after duplicating it returns no saved theme`() = runTest {
        val inputSetup: ReadyMadeEditTestSetup = createReadyMadeEditTestSetup()
        val inputNewThemeId: Long = 42L
        var duplicateAttempts: Int = 0
        inputSetup.mockThemeRepository.stubReadyMadeThemeDuplicate(inputSetup.readyMadeTheme) {
            duplicateAttempts++
            if (duplicateAttempts == 1) null else inputNewThemeId
        }

        inputSetup.viewModel.openThemeEditorEvents.test {
            inputSetup.viewModel.requestReadyMadeThemeEdit(inputSetup.readyMadeTheme)
            advanceUntilIdle()
            inputSetup.viewModel.requestReadyMadeThemeEdit(inputSetup.readyMadeTheme)
            assertEquals(ThemeEditorRequestedEvent(themeId = inputNewThemeId), awaitItem())
            expectNoEvents()
        }
        inputSetup.mockThemeRepository.verifyReadyMadeThemeDuplicate(theme = inputSetup.readyMadeTheme, expectedCalls = 2)
    }

    @Test
    fun `saves a theme's stored snapshot to a file`() {
        val inputTheme: Theme = createTheme(snapshot = ThemeSnapshot(themeMode = ThemeMode.LIGHT), isCurrent = false)
        val mockThemeExportRepository: IThemeExportRepository = createThemeExportRepositoryMock()
        val viewModel: ThemesViewModel = createThemesViewModel(
            themeRepository = createThemeRepositoryMock(),
            themeExportRepository = mockThemeExportRepository
        )

        viewModel.saveThemeToFile(theme = inputTheme)

        verify(exactly = 1) { mockThemeExportRepository.saveThemeToFile(theme = inputTheme) }
    }

    @Test
    fun `shares a theme's stored snapshot`() {
        val inputTheme: Theme = createTheme(snapshot = ThemeSnapshot(themeMode = ThemeMode.LIGHT), isCurrent = false)
        val mockThemeExportRepository: IThemeExportRepository = createThemeExportRepositoryMock()
        val viewModel: ThemesViewModel = createThemesViewModel(
            themeRepository = createThemeRepositoryMock(),
            themeExportRepository = mockThemeExportRepository
        )

        viewModel.shareTheme(theme = inputTheme)

        verify(exactly = 1) { mockThemeExportRepository.shareTheme(theme = inputTheme) }
    }

    @Test
    fun `reports a Theme file that could not be shared`() {
        val mockThemeExportRepository: IThemeExportRepository = createThemeExportRepositoryMock()
        val viewModel: ThemesViewModel = createThemesViewModel(
            themeRepository = createThemeRepositoryMock(),
            themeExportRepository = mockThemeExportRepository
        )

        viewModel.reportThemeShareFailure()

        verify(exactly = 1) { mockThemeExportRepository.reportShareFailure() }
    }

    @Test
    fun `exposes the repository's Theme export state`() = runTest {
        val actualState: MutableStateFlow<ThemeExportState> = MutableStateFlow(ThemeExportState.Idle)
        val viewModel: ThemesViewModel = createThemesViewModel(
            themeRepository = createThemeRepositoryMock(),
            themeExportRepository = createThemeExportRepositoryMock(state = actualState)
        )

        viewModel.themeExportState.test {
            assertEquals(ThemeExportState.Idle, awaitItem())
            actualState.value =
                ThemeExportState.Written(displayName = TEST_THEME_FILE_NAME, leftOutFontNames = emptyList(), isWallpaperLeftOut = false)
            assertEquals(
                ThemeExportState.Written(displayName = TEST_THEME_FILE_NAME, leftOutFontNames = emptyList(), isWallpaperLeftOut = false),
                awaitItem()
            )
        }
    }

    @Test
    fun `exposes the repository's Theme share requests`() = runTest {
        val actualRequests: MutableSharedFlow<FileShareRequest> = MutableSharedFlow()
        val viewModel: ThemesViewModel = createThemesViewModel(
            themeRepository = createThemeRepositoryMock(),
            themeExportRepository = createThemeExportRepositoryMock(shareRequests = actualRequests)
        )

        viewModel.themeShareRequests.test {
            actualRequests.emit(FileShareRequest(contentUri = TEST_THEME_URI))
            assertEquals(FileShareRequest(contentUri = TEST_THEME_URI), awaitItem())
        }
    }

    @Test
    fun `previews a picked Theme file and shows it while the read runs`() = runTest {
        val deferredResult: CompletableDeferred<ThemeImportPreviewResult> = CompletableDeferred()
        val mockThemeImportRepository: IThemeImportRepository = createThemeImportRepositoryMock()
        coEvery { mockThemeImportRepository.previewTheme(TEST_THEME_URI) } coAnswers { deferredResult.await() }
        val viewModel: ThemesViewModel = createThemesViewModel(
            themeRepository = createThemeRepositoryMock(),
            themeImportRepository = mockThemeImportRepository
        )

        viewModel.previewThemeImport(uri = TEST_THEME_URI)
        assertEquals(ThemeImportState.Reading, viewModel.themeImportState.value)
        deferredResult.complete(ThemeImportPreviewResult.Ready(preview = TEST_THEME_IMPORT_PREVIEW))
        advanceUntilIdle()

        assertEquals(ThemeImportState.Previewing(preview = TEST_THEME_IMPORT_PREVIEW), viewModel.themeImportState.value)
        coVerify(exactly = 1) { mockThemeImportRepository.previewTheme(TEST_THEME_URI) }
    }

    @Test
    fun `reports why a picked Theme file was rejected`() = runTest {
        val mockThemeImportRepository: IThemeImportRepository = createThemeImportRepositoryMock(
            previewResult = ThemeImportPreviewResult.Rejected(rejection = ThemeImportRejection.MADE_BY_NEWER_RAIL)
        )
        val viewModel: ThemesViewModel = createThemesViewModel(
            themeRepository = createThemeRepositoryMock(),
            themeImportRepository = mockThemeImportRepository
        )

        viewModel.previewThemeImport(uri = TEST_THEME_URI)

        assertEquals(ThemeImportState.Rejected(rejection = ThemeImportRejection.MADE_BY_NEWER_RAIL), viewModel.themeImportState.value)
    }

    @Test
    fun `reports an unreadable Theme file when reading throws`() = runTest {
        val mockThemeImportRepository: IThemeImportRepository = createThemeImportRepositoryMock()
        coEvery { mockThemeImportRepository.previewTheme(any()) } throws IOException("Could not read")
        val viewModel: ThemesViewModel = createThemesViewModel(
            themeRepository = createThemeRepositoryMock(),
            themeImportRepository = mockThemeImportRepository
        )

        viewModel.previewThemeImport(uri = TEST_THEME_URI)

        assertEquals(ThemeImportState.Rejected(rejection = ThemeImportRejection.READ_FAILED), viewModel.themeImportState.value)
    }

    @Test
    fun `adds the previewed Theme to My themes without applying it`() = runTest {
        val mockThemeImportRepository: IThemeImportRepository = createThemeImportRepositoryMock(
            commitResult = ThemeImportCommitResult.Imported(themeName = TEST_THEME_NAME, previousLook = null, wallpaper = null)
        )
        val viewModel: ThemesViewModel = createThemesViewModel(
            themeRepository = createThemeRepositoryMock(),
            themeImportRepository = mockThemeImportRepository
        )
        viewModel.previewThemeImport(uri = TEST_THEME_URI)

        viewModel.addThemeImport(apply = false, wallpaperTarget = null)

        assertEquals(ThemeImportState.Added(themeName = TEST_THEME_NAME), viewModel.themeImportState.value)
        coVerify(exactly = 1) { mockThemeImportRepository.importPreviewedTheme(apply = false) }
    }

    @Test
    fun `adds and applies the previewed Theme and announces Undo with the previous look`() = runTest {
        val inputPreviousLook: ThemeSnapshot = ThemeSnapshot(themeMode = ThemeMode.LIGHT)
        val mockThemeImportRepository: IThemeImportRepository = createThemeImportRepositoryMock(
            commitResult = ThemeImportCommitResult.Imported(themeName = TEST_THEME_NAME, previousLook = inputPreviousLook, wallpaper = null)
        )
        val viewModel: ThemesViewModel = createThemesViewModel(
            themeRepository = createThemeRepositoryMock(),
            themeImportRepository = mockThemeImportRepository
        )
        viewModel.previewThemeImport(uri = TEST_THEME_URI)
        viewModel.addThemeImport(apply = true, wallpaperTarget = null)
        advanceUntilIdle()
        assertEquals(
            ThemeAppliedEvent(
                themeName = TEST_THEME_NAME,
                previousLook = inputPreviousLook,
                wallpaperOutcome = ThemeWallpaperOutcome.NONE,
                id = 1L
            ),
            viewModel.themeAppliedState.value
        )
        assertEquals(ThemeImportState.Added(themeName = TEST_THEME_NAME), viewModel.themeImportState.value)
        coVerify(exactly = 1) { mockThemeImportRepository.importPreviewedTheme(apply = true) }
    }

    @Test
    fun `reports a Theme import that failed`() = runTest {
        val mockThemeImportRepository: IThemeImportRepository = createThemeImportRepositoryMock(
            commitResult = ThemeImportCommitResult.Failed
        )
        val viewModel: ThemesViewModel = createThemesViewModel(
            themeRepository = createThemeRepositoryMock(),
            themeImportRepository = mockThemeImportRepository
        )
        viewModel.previewThemeImport(uri = TEST_THEME_URI)

        viewModel.addThemeImport(apply = false, wallpaperTarget = null)

        assertEquals(ThemeImportState.Failed, viewModel.themeImportState.value)
    }

    @Test
    fun `ignores a second quick Add tap while the Theme is still importing`() = runTest {
        val deferredCommit: CompletableDeferred<ThemeImportCommitResult> = CompletableDeferred()
        val mockThemeImportRepository: IThemeImportRepository = createThemeImportRepositoryMock()
        coEvery { mockThemeImportRepository.importPreviewedTheme(apply = false) } coAnswers { deferredCommit.await() }
        val viewModel: ThemesViewModel = createThemesViewModel(
            themeRepository = createThemeRepositoryMock(),
            themeImportRepository = mockThemeImportRepository
        )
        viewModel.previewThemeImport(uri = TEST_THEME_URI)

        viewModel.addThemeImport(apply = false, wallpaperTarget = null)
        viewModel.addThemeImport(apply = false, wallpaperTarget = null)

        assertEquals(ThemeImportState.Importing(preview = TEST_THEME_IMPORT_PREVIEW), viewModel.themeImportState.value)
        coVerify(exactly = 1) { mockThemeImportRepository.importPreviewedTheme(apply = false) }
        deferredCommit.complete(ThemeImportCommitResult.Imported(themeName = TEST_THEME_NAME, previousLook = null, wallpaper = null))
        advanceUntilIdle()
        assertEquals(ThemeImportState.Added(themeName = TEST_THEME_NAME), viewModel.themeImportState.value)
    }

    @Test
    fun `dismissing the import preview discards its staged files`() = runTest {
        val mockThemeImportRepository: IThemeImportRepository = createThemeImportRepositoryMock()
        val viewModel: ThemesViewModel = createThemesViewModel(
            themeRepository = createThemeRepositoryMock(),
            themeImportRepository = mockThemeImportRepository
        )
        viewModel.previewThemeImport(uri = TEST_THEME_URI)

        viewModel.dismissThemeImportPreview()

        assertEquals(ThemeImportState.Idle, viewModel.themeImportState.value)
        verify(exactly = 1) { mockThemeImportRepository.discardPreviewedTheme() }
    }

    @Test
    fun `previews a Theme file that arrives while an import runs once the import finishes`() = runTest {
        val deferredCommit: CompletableDeferred<ThemeImportCommitResult> = CompletableDeferred()
        val inputPendingUri: Uri = Uri.parse("content://rail.test/second.rlt")
        val mockThemeImportRepository: IThemeImportRepository = createThemeImportRepositoryMock()
        coEvery { mockThemeImportRepository.importPreviewedTheme(apply = false) } coAnswers { deferredCommit.await() }
        val viewModel: ThemesViewModel = createThemesViewModel(
            themeRepository = createThemeRepositoryMock(),
            themeImportRepository = mockThemeImportRepository
        )
        viewModel.previewThemeImport(uri = TEST_THEME_URI)
        viewModel.addThemeImport(apply = false, wallpaperTarget = null)

        viewModel.previewThemeImport(uri = inputPendingUri)

        assertEquals(ThemeImportState.Importing(preview = TEST_THEME_IMPORT_PREVIEW), viewModel.themeImportState.value)
        coVerify(exactly = 1) { mockThemeImportRepository.previewTheme(TEST_THEME_URI) }
        coVerify(exactly = 0) { mockThemeImportRepository.previewTheme(inputPendingUri) }
        deferredCommit.complete(ThemeImportCommitResult.Imported(themeName = TEST_THEME_NAME, previousLook = null, wallpaper = null))
        advanceUntilIdle()
        assertEquals(ThemeImportState.Previewing(preview = TEST_THEME_IMPORT_PREVIEW), viewModel.themeImportState.value)
        coVerify(exactly = 1) { mockThemeImportRepository.previewTheme(inputPendingUri) }
    }

    @Test
    fun `replaces an open Theme import preview when another file arrives`() = runTest {
        val inputOtherUri: Uri = Uri.parse("content://rail.test/other.rlt")
        val mockThemeImportRepository: IThemeImportRepository = createThemeImportRepositoryMock()
        val viewModel: ThemesViewModel = createThemesViewModel(
            themeRepository = createThemeRepositoryMock(),
            themeImportRepository = mockThemeImportRepository
        )
        viewModel.previewThemeImport(uri = TEST_THEME_URI)

        viewModel.previewThemeImport(uri = inputOtherUri)

        assertEquals(ThemeImportState.Previewing(preview = TEST_THEME_IMPORT_PREVIEW), viewModel.themeImportState.value)
        coVerify(exactly = 1) { mockThemeImportRepository.previewTheme(TEST_THEME_URI) }
        coVerify(exactly = 1) { mockThemeImportRepository.previewTheme(inputOtherUri) }
    }

    @Test
    fun `leaving the Themes screen discards the import preview`() = runTest {
        val mockThemeImportRepository: IThemeImportRepository = createThemeImportRepositoryMock()
        val viewModel: ThemesViewModel = createThemesViewModel(
            themeRepository = createThemeRepositoryMock(),
            themeImportRepository = mockThemeImportRepository
        )
        val store: ViewModelStore = createViewModelStoreOf(viewModel)

        store.clear()

        verify(exactly = 1) { mockThemeImportRepository.discardPreviewedTheme() }
    }

    @Test
    fun `previews a Theme file that arrives while an imported theme's wallpaper is being set after Undo is offered`() = runTest {
        val inputPendingUri: Uri = Uri.parse("content://rail.test/second.rlt")
        val inputSetup: WallpaperGateTestSetup = createWallpaperGateTestSetup()
        inputSetup.viewModel.previewThemeImport(uri = TEST_THEME_URI)
        inputSetup.viewModel.addThemeImport(apply = true, wallpaperTarget = WallpaperTarget.BOTH)

        inputSetup.viewModel.previewThemeImport(uri = inputPendingUri)

        assertTrue(inputSetup.viewModel.themeImportState.value is ThemeImportState.Importing)
        coVerify(exactly = 0) { inputSetup.mockThemeImportRepository.previewTheme(inputPendingUri) }
        inputSetup.wallpaperGate.complete(true)
        advanceUntilIdle()
        assertEquals(ThemeWallpaperOutcome.APPLIED, inputSetup.viewModel.themeAppliedState.value?.wallpaperOutcome)
        coVerify(exactly = 1) { inputSetup.mockThemeImportRepository.previewTheme(inputPendingUri) }
        assertTrue(inputSetup.viewModel.themeImportState.value is ThemeImportState.Previewing)
    }

    @Test
    fun `finishes setting the wallpaper when Themes is left right after Apply`() = runTest {
        val inputApplyGate: CompletableDeferred<Unit> = CompletableDeferred()
        val inputSetup: WallpaperGateTestSetup = createWallpaperGateTestSetup()
        coEvery { inputSetup.mockThemeRepository.applyTheme(any()) } coAnswers {
            withContext(NonCancellable) { inputApplyGate.await() }
            ThemeSnapshot()
        }
        val inputStore: ViewModelStore = createViewModelStoreOf(inputSetup.viewModel)
        inputSetup.viewModel.applyTheme(
            name = TEST_THEME_NAME,
            snapshot = ThemeSnapshot(),
            wallpaperApplication = ThemeWallpaperApplication.ToTarget(
                wallpaper = ThemeWallpaper.Stored(fileName = TEST_WALLPAPER_STORED_NAME),
                target = WallpaperTarget.HOME
            )
        )

        inputStore.clear()
        inputApplyGate.complete(Unit)
        inputSetup.wallpaperGate.complete(true)
        advanceUntilIdle()

        assertEquals(listOf(WallpaperTarget.HOME), inputSetup.actualSetTargets)
    }

    @Test
    fun `finishes setting the wallpaper when Themes is left right after Add and apply`() = runTest {
        val inputCommitGate: CompletableDeferred<Unit> = CompletableDeferred()
        val inputSetup: WallpaperGateTestSetup = createWallpaperGateTestSetup(
            onImport = { withContext(NonCancellable) { inputCommitGate.await() } }
        )
        val inputStore: ViewModelStore = createViewModelStoreOf(inputSetup.viewModel)
        inputSetup.viewModel.previewThemeImport(uri = TEST_THEME_URI)
        inputSetup.viewModel.addThemeImport(apply = true, wallpaperTarget = WallpaperTarget.BOTH)

        inputStore.clear()
        inputCommitGate.complete(Unit)
        inputSetup.wallpaperGate.complete(true)
        advanceUntilIdle()

        assertEquals(listOf(WallpaperTarget.BOTH), inputSetup.actualSetTargets)
    }

    @Test
    fun `reports each failed theme action until the next action starts`() = runTest {
        val inputTheme: Theme = createTheme()
        val inputFailure: IOException = IOException("No space")
        val mockThemeRepository: IThemeRepository = createThemeRepositoryMock()
        coEvery { mockThemeRepository.saveTheme(any()) } throws inputFailure
        coEvery { mockThemeRepository.applyTheme(any()) } throws inputFailure
        coEvery { mockThemeRepository.undoApply(any()) } throws inputFailure
        coEvery { mockThemeRepository.renameTheme(any(), any()) } throws inputFailure
        coEvery { mockThemeRepository.duplicateTheme(any<Theme>(), any()) } throws inputFailure
        coEvery { mockThemeRepository.deleteTheme(any()) } throws inputFailure
        coEvery { mockThemeRepository.duplicateTheme(any<ReadyMadeTheme>(), any(), any()) } returns null
        val viewModel: ThemesViewModel = createThemesViewModel(themeRepository = mockThemeRepository)
        val inputActions: Map<String, () -> Unit> = mapOf(
            "save" to { viewModel.saveTheme(name = TEST_THEME_NAME) },
            "apply" to { viewModel.applyTheme(TEST_THEME_NAME, ThemeSnapshot(), ThemeWallpaperApplication.None) },
            "undo" to { viewModel.undoApply(previousLook = ThemeSnapshot()) },
            "rename" to { viewModel.renameTheme(theme = inputTheme, name = TEST_OTHER_THEME_NAME) },
            "duplicate" to { viewModel.duplicateTheme(theme = inputTheme, formatDuplicateName = testDuplicateNameFormatter) },
            "delete" to { viewModel.deleteTheme(theme = inputTheme) },
            "edit ready-made" to { viewModel.requestReadyMadeThemeEdit(createReadyMadeTheme()) }
        )

        inputActions.forEach { (name: String, action: () -> Unit) ->
            action()
            advanceUntilIdle()
            assertTrue(name, viewModel.hasThemeActionFailed.value)
            viewModel.saveThemeToFile(theme = inputTheme)
            assertFalse(name, viewModel.hasThemeActionFailed.value)
        }
    }

    @Test
    fun `does not report a cancelled theme action as failed`() = runTest {
        val mockThemeRepository: IThemeRepository = createThemeRepositoryMock()
        coEvery { mockThemeRepository.saveTheme(any()) } throws CancellationException("Left Themes")
        val viewModel: ThemesViewModel = createThemesViewModel(themeRepository = mockThemeRepository)

        viewModel.saveTheme(name = TEST_THEME_NAME)
        advanceUntilIdle()

        assertFalse(viewModel.hasThemeActionFailed.value)
    }

    @Test
    fun `deleting the edited theme drops its kept draft and its unsaved wallpaper`() = runTest {
        val inputTheme: Theme = createEditedTheme()
        val inputDraft: ThemeEditorDraft = createThemeEditorDraft(
            mode = ThemeEditorMode.Edit(themeId = inputTheme.id, name = inputTheme.name),
            wallpaper = ThemeWallpaper.Draft(fileName = TEST_WALLPAPER_DRAFT_NAME)
        )
        val mockThemeRepository: IThemeRepository = createThemeRepositoryMock()
        coEvery { mockThemeRepository.deleteTheme(any()) } just Runs
        val mockWallpaperStore: IThemeWallpaperStore = createThemeWallpaperStoreMock()
        val keptDraftStore: IKeptThemeDraftStore = createKeptThemeDraftStore(wallpaperStore = mockWallpaperStore)
        val viewModel: ThemesViewModel = createThemesViewModel(themeRepository = mockThemeRepository, keptDraftStore = keptDraftStore)
        keptDraftStore.keepDraft(draft = inputDraft)

        viewModel.deleteTheme(theme = createTheme(id = inputTheme.id + 1))
        advanceUntilIdle()
        assertEquals(inputDraft, viewModel.keptDraft.value)
        viewModel.deleteTheme(theme = inputTheme)
        advanceUntilIdle()

        assertNull(viewModel.keptDraft.value)
        verify(exactly = 1) { mockWallpaperStore.deleteDraft(fileName = TEST_WALLPAPER_DRAFT_NAME) }
    }

    @Test
    fun `clearing an editor on a deleted theme keeps no draft and leaves another kept draft alone`() = runTest {
        val inputTheme: Theme = createEditedTheme()
        val mockThemeRepository: IThemeRepository = createThemeEditorRepositoryMock(themes = listOf(inputTheme))
        val inputDeleteGate: CompletableDeferred<Unit> = CompletableDeferred()
        coEvery { mockThemeRepository.deleteTheme(any()) } coAnswers { withContext(NonCancellable) { inputDeleteGate.await() } }
        val mockWallpaperStore: IThemeWallpaperStore = createThemeWallpaperStoreMock()
        val keptDraftStore: IKeptThemeDraftStore = createKeptThemeDraftStore(wallpaperStore = mockWallpaperStore)
        val editorViewModel: ThemeEditorViewModel = createThemeEditorViewModel(
            mockThemeRepository = mockThemeRepository,
            mockWallpaperStore = mockWallpaperStore,
            keptDraftStore = keptDraftStore,
            savedStateHandle = createThemeEditorSavedStateHandle()
        )
        editorViewModel.importWallpaper(uri = TEST_WALLPAPER_URI)
        val inputOtherDraft: ThemeEditorDraft = createThemeEditorDraft()
        keptDraftStore.keepDraft(draft = inputOtherDraft)
        val themesViewModel: ThemesViewModel =
            createThemesViewModel(themeRepository = mockThemeRepository, keptDraftStore = keptDraftStore)
        themesViewModel.deleteTheme(theme = inputTheme)
        createViewModelStoreOf(themesViewModel).clear()
        inputDeleteGate.complete(Unit)
        advanceUntilIdle()

        createViewModelStoreOf(editorViewModel).clear()

        assertEquals(inputOtherDraft, keptDraftStore.keptDraft.value)
        verify(exactly = 1) { mockWallpaperStore.deleteDraft(fileName = TEST_WALLPAPER_DRAFT_NAME) }
    }

    @Test
    fun `dismissing a preview requested as an import finishes still cancels its read`() = runTest {
        // A queued Main dispatcher lets the unconfined collector request the preview before the import job ends.
        Dispatchers.setMain(StandardTestDispatcher(testScheduler))
        val inputNextUri: Uri = Uri.parse("content://rail.test/next.rlt")
        var isActualReadCancelled: Boolean = false
        val mockThemeImportRepository: IThemeImportRepository = createThemeImportRepositoryMock()
        coEvery { mockThemeImportRepository.previewTheme(inputNextUri) } coAnswers {
            try {
                awaitCancellation()
            } finally {
                isActualReadCancelled = true
            }
        }
        val viewModel: ThemesViewModel = createThemesViewModel(
            themeRepository = createThemeRepositoryMock(),
            themeImportRepository = mockThemeImportRepository
        )
        backgroundScope.launch(Dispatchers.Unconfined) {
            viewModel.themeImportState.first { state: ThemeImportState -> state is ThemeImportState.Added }
            viewModel.previewThemeImport(uri = inputNextUri)
        }
        viewModel.previewThemeImport(uri = TEST_THEME_URI)
        advanceUntilIdle()
        viewModel.addThemeImport(apply = false, wallpaperTarget = null)
        advanceUntilIdle()
        assertEquals(ThemeImportState.Reading, viewModel.themeImportState.value)

        viewModel.dismissThemeImportPreview()
        advanceUntilIdle()

        assertTrue(isActualReadCancelled)
    }

    private fun createWallpaperGateTestSetup(onImport: suspend () -> Unit = {}): WallpaperGateTestSetup {
        val inputWallpaperFile: File = File("gated-wallpaper.jpg")
        val inputWallpaperGate: CompletableDeferred<Boolean> = CompletableDeferred()
        val actualSetTargets: MutableList<WallpaperTarget> = mutableListOf()
        val mockThemeRepository: IThemeRepository = createThemeRepositoryMock()
        val mockThemeImportRepository: IThemeImportRepository = createThemeImportRepositoryMock(
            previewResult = ThemeImportPreviewResult.Ready(
                preview = TEST_THEME_IMPORT_PREVIEW.copy(previewWallpaperFile = inputWallpaperFile)
            )
        )
        coEvery { mockThemeImportRepository.importPreviewedTheme(apply = true) } coAnswers {
            onImport()
            ThemeImportCommitResult.Imported(
                themeName = TEST_THEME_NAME,
                previousLook = ThemeSnapshot(),
                wallpaper = ThemeWallpaper.Stored(fileName = TEST_WALLPAPER_STORED_NAME)
            )
        }
        val mockWallpaperSource: IWallpaperSource = mockk()
        coEvery { mockWallpaperSource.setWallpaper(any(), any()) } coAnswers {
            inputWallpaperGate.await().also { actualSetTargets += secondArg<WallpaperTarget>() }
        }
        return WallpaperGateTestSetup(
            mockThemeRepository = mockThemeRepository,
            mockThemeImportRepository = mockThemeImportRepository,
            wallpaperGate = inputWallpaperGate,
            actualSetTargets = actualSetTargets,
            viewModel = createThemesViewModel(
                themeRepository = mockThemeRepository,
                themeImportRepository = mockThemeImportRepository,
                wallpaperStore = createThemeWallpaperStoreMock(file = { inputWallpaperFile }),
                wallpaperSource = mockWallpaperSource
            )
        )
    }

    private fun createReadyMadeEditTestSetup(): ReadyMadeEditTestSetup {
        val inputReadyMadeTheme: ReadyMadeTheme = createReadyMadeTheme()
        val mockThemeRepository: IThemeRepository = createThemeRepositoryMock()
        return ReadyMadeEditTestSetup(
            readyMadeTheme = inputReadyMadeTheme,
            mockThemeRepository = mockThemeRepository,
            viewModel = createThemesViewModel(themeRepository = mockThemeRepository)
        )
    }

    private fun ThemesViewModel.requestReadyMadeThemeEdit(theme: ReadyMadeTheme) {
        editReadyMadeTheme(theme = theme, name = TEST_READY_MADE_THEME_NAME, formatDuplicateName = testDuplicateNameFormatter)
    }

    private fun IThemeRepository.stubReadyMadeThemeDuplicate(theme: ReadyMadeTheme, answers: suspend () -> Long?) {
        coEvery {
            duplicateTheme(
                theme = theme,
                sourceName = TEST_READY_MADE_THEME_NAME,
                formatDuplicateName = testDuplicateNameFormatter
            )
        } coAnswers {
            answers()
        }
    }

    private fun IThemeRepository.verifyReadyMadeThemeDuplicate(theme: ReadyMadeTheme, expectedCalls: Int) {
        coVerify(exactly = expectedCalls) {
            duplicateTheme(
                theme = theme,
                sourceName = TEST_READY_MADE_THEME_NAME,
                formatDuplicateName = testDuplicateNameFormatter
            )
        }
    }

    private fun assertUnavailableWallpaperApply(mockWallpaperStore: IThemeWallpaperStore): TestResult = runTest {
        val inputTheme: Theme = createTheme(wallpaper = ThemeWallpaper.Stored(fileName = TEST_WALLPAPER_STORED_NAME))
        val mockThemeRepository: IThemeRepository = createThemeRepositoryMock()
        coEvery { mockThemeRepository.applyTheme(snapshot = inputTheme.snapshot) } returns ThemeSnapshot()
        val mockWallpaperSource: IWallpaperSource = mockk<IWallpaperSource>(relaxed = true)
        val viewModel: ThemesViewModel = createThemesViewModel(
            themeRepository = mockThemeRepository,
            wallpaperStore = mockWallpaperStore,
            wallpaperSource = mockWallpaperSource
        )

        viewModel.applyTheme(
            name = TEST_THEME_NAME,
            snapshot = inputTheme.snapshot,
            wallpaperApplication = ThemeWallpaperApplication.ToTarget(
                wallpaper = requireNotNull(inputTheme.wallpaper),
                target = WallpaperTarget.BOTH
            )
        )
        advanceUntilIdle()

        assertEquals(ThemeWallpaperOutcome.UNAVAILABLE, viewModel.themeAppliedState.value?.wallpaperOutcome)
        coVerify(exactly = 0) { mockWallpaperSource.setWallpaper(any(), any()) }
    }
}
