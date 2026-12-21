package feature.settings

import app.cash.turbine.test
import core.data.appearance.TextSize
import core.data.appearance.ThemeMode
import core.data.files.FileShareRequest
import core.data.fonts.IImportedFontStore
import core.data.testing.MainDispatcherRule
import core.data.testing.TEST_OTHER_THEME_NAME
import core.data.testing.TEST_SDK
import core.data.testing.TEST_THEME_FILE_NAME
import core.data.testing.TEST_THEME_NAME
import core.data.testing.TEST_THEME_URI
import core.data.testing.createImportedFontStoreMock
import core.data.testing.createTheme
import core.data.testing.createThemeExportRepositoryMock
import core.data.testing.formatDuplicateThemeName
import core.data.themes.IThemeExportRepository
import core.data.themes.IThemeRepository
import core.data.themes.ReadyMadeTheme
import core.data.themes.Theme
import core.data.themes.ThemeDuplicateNameFormatter
import core.data.themes.ThemeExportState
import core.data.themes.ThemeSnapshot
import io.mockk.Runs
import io.mockk.coEvery
import io.mockk.coVerify
import io.mockk.just
import io.mockk.verify
import java.io.IOException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.withContext
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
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

        viewModel.themeAppliedEvents.test {
            viewModel.applyTheme(name = inputName, snapshot = inputSnapshot)
            assertEquals(
                ThemeAppliedEvent(themeName = inputName, previousLook = inputPreviousLook),
                awaitItem()
            )
        }
        coVerify(exactly = 1) { mockThemeRepository.applyTheme(snapshot = inputSnapshot) }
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
                ThemeExportState.Written(displayName = TEST_THEME_FILE_NAME, leftOutFontNames = emptyList())
            assertEquals(
                ThemeExportState.Written(displayName = TEST_THEME_FILE_NAME, leftOutFontNames = emptyList()),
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
            "apply" to { viewModel.applyTheme(TEST_THEME_NAME, ThemeSnapshot()) },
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
    fun `deleting the edited theme drops its kept draft`() = runTest {
        val inputTheme: Theme = createEditedTheme()
        val inputDraft: ThemeEditorDraft = createThemeEditorDraft(
            mode = ThemeEditorMode.Edit(themeId = inputTheme.id, name = inputTheme.name)
        )
        val mockThemeRepository: IThemeRepository = createThemeRepositoryMock()
        coEvery { mockThemeRepository.deleteTheme(any()) } just Runs
        val keptDraftStore: IKeptThemeDraftStore = IKeptThemeDraftStoreImpl()
        val viewModel: ThemesViewModel = createThemesViewModel(themeRepository = mockThemeRepository, keptDraftStore = keptDraftStore)
        keptDraftStore.keepDraft(draft = inputDraft)

        viewModel.deleteTheme(theme = createTheme(id = inputTheme.id + 1))
        advanceUntilIdle()
        assertEquals(inputDraft, viewModel.keptDraft.value)
        viewModel.deleteTheme(theme = inputTheme)
        advanceUntilIdle()

        assertNull(viewModel.keptDraft.value)
    }

    @Test
    fun `clearing an editor on a deleted theme keeps no draft and leaves another kept draft alone`() = runTest {
        val inputTheme: Theme = createEditedTheme()
        val mockThemeRepository: IThemeRepository = createThemeEditorRepositoryMock(themes = listOf(inputTheme))
        val inputDeleteGate: CompletableDeferred<Unit> = CompletableDeferred()
        coEvery { mockThemeRepository.deleteTheme(any()) } coAnswers { withContext(NonCancellable) { inputDeleteGate.await() } }
        val keptDraftStore: IKeptThemeDraftStore = IKeptThemeDraftStoreImpl()
        val editorViewModel: ThemeEditorViewModel = createThemeEditorViewModel(
            mockThemeRepository = mockThemeRepository,
            keptDraftStore = keptDraftStore,
            savedStateHandle = createThemeEditorSavedStateHandle()
        )
        editorViewModel.setTextSize(TextSize(120))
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
}
