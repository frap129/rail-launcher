package feature.settings

import android.content.Context
import android.net.Uri
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModelStore
import app.cash.turbine.test
import core.data.appearance.AccentColor
import core.data.appearance.DimLevel
import core.data.appearance.FontId
import core.data.appearance.IconSize
import core.data.appearance.TextColor
import core.data.appearance.TextSize
import core.data.appearance.ThemeMode
import core.data.fonts.FontImportResult
import core.data.fonts.IImportedFontImporter
import core.data.icons.IIconRepository
import core.data.icons.model.DotColor
import core.data.icons.model.IconPack
import core.data.icons.model.IconShape
import core.data.icons.model.IconStyle
import core.data.prefs.BatteryVisibility
import core.data.prefs.ClockStyle
import core.data.prefs.DateFormatPreset
import core.data.prefs.HeaderAlignment
import core.data.prefs.HeaderSize
import core.data.prefs.TimeFormat
import core.data.testing.MainDispatcherRule
import core.data.testing.TEST_ICON_PACK_PACKAGE
import core.data.testing.TEST_OTHER_THEME_NAME
import core.data.testing.TEST_SDK
import core.data.testing.TEST_THEME_NAME
import core.data.testing.TEST_WALLPAPER_DRAFT_NAME
import core.data.testing.TEST_WALLPAPER_STORED_NAME
import core.data.testing.createCustomIconPack
import core.data.testing.createImportedFontImporterMock
import core.data.testing.createThemeWallpaperStore
import core.data.testing.createThemeWallpaperStoreMock
import core.data.testing.createWallpaperImageFile
import core.data.themes.IThemeRepository
import core.data.themes.Theme
import core.data.themes.ThemeSnapshot
import core.data.themes.ThemeWallpaper
import core.data.themes.ThemeWallpaperChange
import core.data.wallpapers.IThemeWallpaperStore
import core.data.wallpapers.WallpaperImportFailure
import core.data.wallpapers.WallpaperImportResult
import core.ui.settings.FontImportFailure
import io.mockk.Runs
import io.mockk.coEvery
import io.mockk.coVerify
import io.mockk.every
import io.mockk.just
import io.mockk.mockk
import io.mockk.verify
import java.io.File
import java.io.IOException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
@Config(manifest = Config.NONE, sdk = [TEST_SDK])
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class ThemeEditorViewModelTest {
    @get:Rule
    val mainDispatcherRule: MainDispatcherRule = MainDispatcherRule()

    @Test
    fun `create starts the draft from the current look`() = runTest {
        val mockThemeRepository: IThemeRepository = createThemeEditorRepositoryMock(currentLook = TEST_EDITOR_CURRENT_LOOK)
        val viewModel: ThemeEditorViewModel = createThemeEditorViewModel(mockThemeRepository = mockThemeRepository)

        viewModel.uiState.test {
            val actualState: ThemeEditorUiState = requireNotNull(expectMostRecentItem())
            assertEquals(ThemeEditorMode.Create, actualState.mode)
            assertEquals(TEST_EDITOR_CURRENT_LOOK, actualState.draft)
            assertEquals(TEST_EDITOR_CURRENT_LOOK, actualState.baseline)
            assertFalse(actualState.isDirty)
        }
    }

    @Test
    fun `edit starts the draft from the saved theme`() = runTest {
        val inputTheme: Theme = createEditedTheme()
        val mockThemeRepository: IThemeRepository = createThemeEditorRepositoryMock(themes = listOf(inputTheme))
        val viewModel: ThemeEditorViewModel = createThemeEditorViewModel(
            mockThemeRepository = mockThemeRepository,
            savedStateHandle = createThemeEditorSavedStateHandle()
        )

        viewModel.uiState.test {
            val actualState: ThemeEditorUiState = requireNotNull(expectMostRecentItem())
            assertEquals(ThemeEditorMode.Edit(themeId = TEST_EDITOR_THEME_ID, name = TEST_THEME_NAME), actualState.mode)
            assertEquals(TEST_EDITOR_SAVED_SNAPSHOT, actualState.draft)
            assertEquals(TEST_EDITOR_SAVED_SNAPSHOT, actualState.baseline)
            assertFalse(actualState.isDirty)
        }
    }

    @Test
    fun `updates every setting of the draft snapshot`() = runTest {
        val mockThemeRepository: IThemeRepository = createThemeEditorRepositoryMock(currentLook = ThemeSnapshot())
        val viewModel: ThemeEditorViewModel = createThemeEditorViewModel(mockThemeRepository = mockThemeRepository)

        viewModel.uiState.test {
            expectMostRecentItem()
            viewModel.setThemeMode(ThemeMode.LIGHT)
            viewModel.setAccentColor(AccentColor.Custom(argb = 0xFFE91E63.toInt()))
            viewModel.setTextColor(TextColor.BLACK)
            viewModel.setTextSize(TextSize(120))
            viewModel.setFont(FontId.FRAUNCES)
            viewModel.setTwoFontMode(true)
            viewModel.setDecorativeFont(FontId.SPACE_GROTESK)
            viewModel.setIconSize(IconSize.EXTRA_LARGE)
            viewModel.setHideStatusBar(true)
            viewModel.setDimLevel(DimLevel(45))
            viewModel.setIconPack(createCustomIconPack())
            viewModel.setIconShape(IconShape.ROUNDED_SQUARE)
            viewModel.setReshapeOldIcons(false)
            viewModel.setIconStyle(IconStyle.DOTS)
            viewModel.setDotColor(DotColor.ACCENT)
            viewModel.setAutoFill(true)
            viewModel.setClockStyle(ClockStyle.STACKED)
            viewModel.setTimeFormat(TimeFormat.H24)
            viewModel.setShowAmPm(true)
            viewModel.setDateFormat(DateFormatPreset.DAY_AND_MONTH)
            viewModel.setAlignment(HeaderAlignment.CENTER)
            viewModel.setHeaderSize(HeaderSize.LARGE)
            viewModel.setBatteryVisibility(BatteryVisibility.ALWAYS)
            viewModel.setClockVisible(false)
            viewModel.setDateVisible(false)

            val actualState: ThemeEditorUiState = requireNotNull(expectMostRecentItem())
            assertEquals(
                ThemeSnapshot(
                    themeMode = ThemeMode.LIGHT,
                    accentColor = AccentColor.Custom(argb = 0xFFE91E63.toInt()),
                    textColor = TextColor.BLACK,
                    textSize = TextSize(120),
                    fontId = FontId.FRAUNCES,
                    twoFontMode = true,
                    decorativeFontId = FontId.SPACE_GROTESK,
                    iconSize = IconSize.EXTRA_LARGE,
                    hideStatusBar = true,
                    dimLevel = DimLevel(45),
                    iconPack = TEST_ICON_PACK_PACKAGE,
                    iconShape = IconShape.ROUNDED_SQUARE,
                    reshapeOldIcons = false,
                    iconStyle = IconStyle.DOTS,
                    dotColor = DotColor.ACCENT,
                    autoFill = true,
                    clockVisible = false,
                    dateVisible = false,
                    clockStyle = ClockStyle.STACKED,
                    timeFormat = TimeFormat.H24,
                    showAmPm = true,
                    dateFormat = DateFormatPreset.DAY_AND_MONTH,
                    alignment = HeaderAlignment.CENTER,
                    headerSize = HeaderSize.LARGE,
                    batteryVisibility = BatteryVisibility.ALWAYS
                ),
                actualState.draft
            )
            assertTrue(actualState.isDirty)
        }
    }

    @Test
    fun `refuses hiding the clock when it is the last visible Header part`() = runTest {
        val inputSnapshot: ThemeSnapshot = ThemeSnapshot(
            clockVisible = true,
            dateVisible = false,
            batteryVisibility = BatteryVisibility.CHARGING_OR_LOW,
            clockStyle = ClockStyle.CLASSIC
        )
        val viewModel: ThemeEditorViewModel = createThemeEditorViewModel(
            mockThemeRepository = createThemeEditorRepositoryMock(currentLook = inputSnapshot)
        )

        viewModel.uiState.test {
            expectMostRecentItem()
            viewModel.setClockVisible(false)

            val actualState: ThemeEditorUiState = requireNotNull(viewModel.uiState.value)
            assertEquals(inputSnapshot, actualState.draft)
            assertFalse(actualState.isDirty)
        }
    }

    @Test
    fun `refuses hiding the battery when it is the last visible Header part`() = runTest {
        val inputSnapshot: ThemeSnapshot = ThemeSnapshot(
            clockVisible = false,
            dateVisible = false,
            batteryVisibility = BatteryVisibility.ALWAYS,
            clockStyle = ClockStyle.CLASSIC
        )
        val viewModel: ThemeEditorViewModel = createThemeEditorViewModel(
            mockThemeRepository = createThemeEditorRepositoryMock(currentLook = inputSnapshot)
        )

        viewModel.uiState.test {
            expectMostRecentItem()
            viewModel.setBatteryVisibility(BatteryVisibility.NEVER)

            val actualState: ThemeEditorUiState = requireNotNull(viewModel.uiState.value)
            assertEquals(inputSnapshot, actualState.draft)
            assertFalse(actualState.isDirty)
        }
    }

    @Test
    fun `shows the date when leaving the Weekday style would hide every Header part`() = runTest {
        val inputSnapshot: ThemeSnapshot = ThemeSnapshot(
            clockVisible = false,
            dateVisible = false,
            clockStyle = ClockStyle.WEEKDAY
        )
        val viewModel: ThemeEditorViewModel = createThemeEditorViewModel(
            mockThemeRepository = createThemeEditorRepositoryMock(currentLook = inputSnapshot)
        )

        viewModel.uiState.test {
            expectMostRecentItem()
            viewModel.setClockStyle(ClockStyle.STACKED)

            val actualState: ThemeEditorUiState = requireNotNull(expectMostRecentItem())
            assertEquals(inputSnapshot.copy(clockStyle = ClockStyle.STACKED, dateVisible = true), actualState.draft)
            assertFalse(actualState.canHideDate)
        }
    }

    @Test
    fun `changed back draft counts as unchanged`() = runTest {
        val mockThemeRepository: IThemeRepository = createThemeEditorRepositoryMock(currentLook = TEST_EDITOR_CURRENT_LOOK)
        val viewModel: ThemeEditorViewModel = createThemeEditorViewModel(mockThemeRepository = mockThemeRepository)

        viewModel.uiState.test {
            expectMostRecentItem()
            viewModel.setThemeMode(ThemeMode.LIGHT)
            assertTrue(requireNotNull(expectMostRecentItem()).isDirty)
            viewModel.setThemeMode(ThemeMode.DARK)

            val actualState: ThemeEditorUiState = requireNotNull(expectMostRecentItem())
            assertEquals(TEST_EDITOR_CURRENT_LOOK, actualState.draft)
            assertFalse(actualState.isDirty)
        }
    }

    @Test
    fun `imports a font and exposes its import failure`() = runTest {
        val mockImportedFontImporter: IImportedFontImporter = createImportedFontImporterMock(importFont = {
            FontImportResult.NotAFont
        })
        val viewModel: ThemeEditorViewModel = createThemeEditorViewModel(
            mockThemeRepository = createThemeEditorRepositoryMock(),
            mockImportedFontImporter = mockImportedFontImporter
        )

        viewModel.uiState.test {
            expectMostRecentItem()
            viewModel.importFont(uri = TEST_FONT_URI)
            advanceUntilIdle()

            assertEquals(FontImportFailure.NOT_A_FONT, requireNotNull(expectMostRecentItem()).fontImportFailure)
        }
    }

    @Test
    fun `saves a new theme with the draft snapshot and announces the save`() = runTest {
        val inputExpectedSnapshot: ThemeSnapshot = ThemeSnapshot(
            themeMode = ThemeMode.LIGHT,
            textSize = TextSize(120),
            iconShape = IconShape.SQUARE,
            clockStyle = ClockStyle.COMPACT
        )
        val mockThemeRepository: IThemeRepository = createThemeEditorRepositoryMock(currentLook = ThemeSnapshot())
        val viewModel: ThemeEditorViewModel = createThemeEditorViewModel(mockThemeRepository = mockThemeRepository)

        viewModel.uiState.test {
            expectMostRecentItem()
            viewModel.setThemeMode(ThemeMode.LIGHT)
            viewModel.setTextSize(TextSize(120))
            viewModel.setIconShape(IconShape.SQUARE)
            viewModel.setClockStyle(ClockStyle.COMPACT)
            expectMostRecentItem()

            viewModel.events.test {
                viewModel.saveNewTheme(name = TEST_NEW_THEME_NAME)
                assertEquals(ThemeEditorEvent.Saved, awaitItem())
            }
            expectMostRecentItem()
        }
        coVerify(exactly = 1) {
            mockThemeRepository.saveTheme(name = TEST_NEW_THEME_NAME, snapshot = inputExpectedSnapshot, wallpaperSource = null)
        }
    }

    @Test
    fun `saves an edited theme with its id and draft snapshot and announces the save`() = runTest {
        val inputTheme: Theme = createEditedTheme()
        val inputExpectedSnapshot: ThemeSnapshot = TEST_EDITOR_SAVED_SNAPSHOT.copy(textSize = TextSize(120))
        val mockThemeRepository: IThemeRepository = createThemeEditorRepositoryMock(themes = listOf(inputTheme))
        val viewModel: ThemeEditorViewModel = createThemeEditorViewModel(
            mockThemeRepository = mockThemeRepository,
            savedStateHandle = createThemeEditorSavedStateHandle()
        )

        viewModel.uiState.test {
            expectMostRecentItem()
            viewModel.setTextSize(TextSize(120))
            expectMostRecentItem()

            viewModel.events.test {
                viewModel.saveEditedTheme()
                assertEquals(ThemeEditorEvent.Saved, awaitItem())
            }
            expectMostRecentItem()
        }
        coVerify(exactly = 1) {
            mockThemeRepository.updateTheme(
                themeId = TEST_EDITOR_THEME_ID,
                snapshot = inputExpectedSnapshot,
                wallpaper = ThemeWallpaperChange.Keep
            )
        }
    }

    @Test
    fun `saves a new theme once on a double save`() = runTest {
        val inputSaveGate: CompletableDeferred<Unit> = CompletableDeferred()
        val mockThemeRepository: IThemeRepository = createThemeEditorRepositoryMock()
        coEvery {
            mockThemeRepository.saveTheme(name = TEST_NEW_THEME_NAME, snapshot = TEST_EDITOR_CURRENT_LOOK, wallpaperSource = null)
        } coAnswers {
            inputSaveGate.await()
        }
        val viewModel: ThemeEditorViewModel = createThemeEditorViewModel(mockThemeRepository = mockThemeRepository)

        viewModel.saveNewTheme(name = TEST_NEW_THEME_NAME)
        viewModel.saveNewTheme(name = TEST_NEW_THEME_NAME)
        inputSaveGate.complete(Unit)
        advanceUntilIdle()

        viewModel.events.test {
            assertEquals(ThemeEditorEvent.Saved, awaitItem())
            expectNoEvents()
        }
        coVerify(exactly = 1) {
            mockThemeRepository.saveTheme(name = TEST_NEW_THEME_NAME, snapshot = TEST_EDITOR_CURRENT_LOOK, wallpaperSource = null)
        }
    }

    @Test
    fun `saves an edited theme once on a double save`() = runTest {
        val inputUpdateGate: CompletableDeferred<Unit> = CompletableDeferred()
        val inputTheme: Theme = createEditedTheme()
        val mockThemeRepository: IThemeRepository = createThemeEditorRepositoryMock(themes = listOf(inputTheme))
        coEvery {
            mockThemeRepository.updateTheme(
                themeId = TEST_EDITOR_THEME_ID,
                snapshot = TEST_EDITOR_SAVED_SNAPSHOT,
                wallpaper = ThemeWallpaperChange.Keep
            )
        } coAnswers {
            inputUpdateGate.await()
            true
        }
        val viewModel: ThemeEditorViewModel = createThemeEditorViewModel(
            mockThemeRepository = mockThemeRepository,
            savedStateHandle = createThemeEditorSavedStateHandle()
        )

        viewModel.saveEditedTheme()
        viewModel.saveEditedTheme()
        inputUpdateGate.complete(Unit)
        advanceUntilIdle()

        viewModel.events.test {
            assertEquals(ThemeEditorEvent.Saved, awaitItem())
            expectNoEvents()
        }
        coVerify(exactly = 1) {
            mockThemeRepository.updateTheme(
                themeId = TEST_EDITOR_THEME_ID,
                snapshot = TEST_EDITOR_SAVED_SNAPSHOT,
                wallpaper = ThemeWallpaperChange.Keep
            )
        }
    }

    @Test
    fun `retries saving after a failed save`() = runTest {
        val inputTheme: Theme = createEditedTheme()
        val mockThemeRepository: IThemeRepository = createThemeEditorRepositoryMock(themes = listOf(inputTheme))
        var saveAttempts: Int = 0
        coEvery { mockThemeRepository.updateTheme(any(), any(), any()) } answers {
            saveAttempts++
            if (saveAttempts == 1) throw IllegalStateException("save failed")
            true
        }
        val viewModel: ThemeEditorViewModel = createThemeEditorViewModel(
            mockThemeRepository = mockThemeRepository,
            savedStateHandle = createThemeEditorSavedStateHandle()
        )

        viewModel.saveEditedTheme()
        advanceUntilIdle()
        coVerify(exactly = 1) {
            mockThemeRepository.updateTheme(
                themeId = TEST_EDITOR_THEME_ID,
                snapshot = TEST_EDITOR_SAVED_SNAPSHOT,
                wallpaper = ThemeWallpaperChange.Keep
            )
        }
        viewModel.saveEditedTheme()
        advanceUntilIdle()

        viewModel.events.test {
            assertEquals(ThemeEditorEvent.Saved, awaitItem())
            expectNoEvents()
        }
        coVerify(exactly = 2) {
            mockThemeRepository.updateTheme(
                themeId = TEST_EDITOR_THEME_ID,
                snapshot = TEST_EDITOR_SAVED_SNAPSHOT,
                wallpaper = ThemeWallpaperChange.Keep
            )
        }
    }

    @Test
    fun `does not report an unavailable Icon pack before installed packs load`() = runTest {
        val inputInstalledPacks: CompletableDeferred<Set<IconPack>> = CompletableDeferred()
        val mockIconRepository: IIconRepository = mockk()
        every { mockIconRepository.iconPacks } returns MutableStateFlow(setOf(IconPack.SystemIconPack))
        coEvery { mockIconRepository.getInstalledIconPacks() } coAnswers { inputInstalledPacks.await() }
        val inputTheme: Theme = createEditedTheme()
        val viewModel: ThemeEditorViewModel = createThemeEditorViewModel(
            mockThemeRepository = createThemeEditorRepositoryMock(themes = listOf(inputTheme)),
            mockIconRepository = mockIconRepository,
            savedStateHandle = createThemeEditorSavedStateHandle()
        )

        viewModel.uiState.filterNotNull().test {
            assertNull(expectMostRecentItem().isIconPackUnavailable)
            inputInstalledPacks.complete(setOf(IconPack.SystemIconPack))
            assertTrue(expectMostRecentItem().isIconPackUnavailable == true)
        }
    }

    @Test
    fun `keeps an uninstalled Icon pack in the saved snapshot while saving another change`() = runTest {
        val inputTheme: Theme = createEditedTheme()
        val mockThemeRepository: IThemeRepository = createThemeEditorRepositoryMock(themes = listOf(inputTheme))
        val mockIconRepository: IIconRepository = createThemeEditorIconRepositoryMock(
            iconPacks = MutableStateFlow(setOf(IconPack.SystemIconPack)),
            installedIconPacks = setOf(IconPack.SystemIconPack)
        )
        val viewModel: ThemeEditorViewModel = createThemeEditorViewModel(
            mockThemeRepository = mockThemeRepository,
            mockIconRepository = mockIconRepository,
            savedStateHandle = createThemeEditorSavedStateHandle()
        )

        viewModel.uiState.test {
            val actualState: ThemeEditorUiState = requireNotNull(expectMostRecentItem())
            assertTrue(actualState.isIconPackUnavailable == true)
            assertEquals(TEST_ICON_PACK_PACKAGE, actualState.draft.iconPack)
            viewModel.setTextSize(TextSize(120))
            expectMostRecentItem()
            viewModel.events.test {
                viewModel.saveEditedTheme()
                assertEquals(ThemeEditorEvent.Saved, awaitItem())
            }
            expectMostRecentItem()
        }
        coVerify(exactly = 1) {
            mockThemeRepository.updateTheme(
                themeId = TEST_EDITOR_THEME_ID,
                snapshot = TEST_EDITOR_SAVED_SNAPSHOT.copy(textSize = TextSize(120)),
                wallpaper = ThemeWallpaperChange.Keep
            )
        }
    }

    @Test
    fun `hides an unavailable Icon pack report when the pack is installed while editing`() = runTest {
        val inputIconPacks: MutableStateFlow<Set<IconPack>> = MutableStateFlow(setOf(IconPack.SystemIconPack))
        val mockIconRepository: IIconRepository = mockk()
        every { mockIconRepository.iconPacks } returns inputIconPacks
        coEvery { mockIconRepository.getInstalledIconPacks() } coAnswers { inputIconPacks.value }
        val viewModel: ThemeEditorViewModel = createThemeEditorViewModel(
            mockThemeRepository = createThemeEditorRepositoryMock(themes = listOf(createEditedTheme())),
            mockIconRepository = mockIconRepository,
            savedStateHandle = createThemeEditorSavedStateHandle()
        )

        viewModel.uiState.filterNotNull().test {
            assertTrue(expectMostRecentItem().isIconPackUnavailable == true)
            inputIconPacks.value = setOf(IconPack.SystemIconPack, createCustomIconPack())
            assertEquals(false, expectMostRecentItem().isIconPackUnavailable)
        }
    }

    @Test
    fun `does not report an unavailable Icon pack when the installed packs read fails`() = runTest {
        val mockIconRepository: IIconRepository = mockk()
        every { mockIconRepository.iconPacks } returns MutableStateFlow(setOf(IconPack.SystemIconPack))
        coEvery { mockIconRepository.getInstalledIconPacks() } throws IOException("pack read failed")
        val viewModel: ThemeEditorViewModel = createThemeEditorViewModel(
            mockThemeRepository = createThemeEditorRepositoryMock(themes = listOf(createEditedTheme())),
            mockIconRepository = mockIconRepository,
            savedStateHandle = createThemeEditorSavedStateHandle()
        )

        viewModel.uiState.filterNotNull().test {
            assertNull(expectMostRecentItem().isIconPackUnavailable)
        }
        advanceUntilIdle()
        coVerify(exactly = 1) { mockIconRepository.getInstalledIconPacks() }
    }

    @Test
    fun `restores the draft after recreation with the same SavedStateHandle`() = runTest {
        val mockThemeRepository: IThemeRepository = createThemeEditorRepositoryMock(currentLook = TEST_EDITOR_CURRENT_LOOK)
        val inputSavedStateHandle: SavedStateHandle = SavedStateHandle()
        val firstViewModel: ThemeEditorViewModel = createThemeEditorViewModel(
            mockThemeRepository = mockThemeRepository,
            savedStateHandle = inputSavedStateHandle
        )
        firstViewModel.uiState.test {
            expectMostRecentItem()
            firstViewModel.setThemeMode(ThemeMode.LIGHT)
            firstViewModel.setTextSize(TextSize(120))
            expectMostRecentItem()
        }
        val recreatedViewModel: ThemeEditorViewModel = createThemeEditorViewModel(
            mockThemeRepository = mockThemeRepository,
            savedStateHandle = inputSavedStateHandle
        )

        recreatedViewModel.uiState.test {
            val actualState: ThemeEditorUiState = requireNotNull(expectMostRecentItem())
            assertEquals(TEST_EDITOR_CURRENT_LOOK, actualState.baseline)
            assertEquals(TEST_EDITOR_CURRENT_LOOK.copy(themeMode = ThemeMode.LIGHT, textSize = TextSize(120)), actualState.draft)
            assertTrue(actualState.isDirty)
        }
        coVerify(exactly = 1) { mockThemeRepository.currentLook() }
    }

    @Test
    fun `announces ThemeNotFound when the edited Theme is gone`() = runTest {
        val viewModel: ThemeEditorViewModel = createThemeEditorViewModel(
            mockThemeRepository = createThemeEditorRepositoryMock(themes = emptyList()),
            savedStateHandle = createThemeEditorSavedStateHandle()
        )

        viewModel.events.test {
            assertEquals(ThemeEditorEvent.ThemeNotFound, awaitItem())
        }
    }

    @Test
    fun `adds a picked wallpaper to the draft and marks it dirty`() = runTest {
        val inputDraftFile: File = File("draft.jpg")
        val mockWallpaperStore: IThemeWallpaperStore = createThemeWallpaperStoreMock(file = { inputDraftFile })
        val viewModel: ThemeEditorViewModel = createThemeEditorViewModel(mockWallpaperStore = mockWallpaperStore)
        viewModel.uiState.test {
            requireNotNull(expectMostRecentItem())
            viewModel.importWallpaper(uri = TEST_WALLPAPER_URI)
            val actualState: ThemeEditorUiState = requireNotNull(expectMostRecentItem())
            assertEquals(ThemeWallpaper.Draft(fileName = TEST_WALLPAPER_DRAFT_NAME), actualState.wallpaper)
            assertTrue(actualState.isDirty)
        }
        coVerify(exactly = 1) { mockWallpaperStore.importPickedImage(uri = TEST_WALLPAPER_URI) }
    }

    @Test
    fun `replaces a draft wallpaper and deletes the replaced draft file`() = runTest {
        val inputFirstDraft: String = TEST_WALLPAPER_DRAFT_NAME
        val inputSecondDraft: String = "44444444-4444-4444-8444-444444444444.jpg"
        val inputDraftFile: File = File("draft.jpg")
        val mockWallpaperStore: IThemeWallpaperStore = createThemeWallpaperStoreMock(file = { inputDraftFile })
        coEvery { mockWallpaperStore.importPickedImage(any()) } returns
            WallpaperImportResult.Imported(fileName = inputFirstDraft)
        val viewModel: ThemeEditorViewModel = createThemeEditorViewModel(mockWallpaperStore = mockWallpaperStore)
        viewModel.uiState.test {
            requireNotNull(expectMostRecentItem())
            viewModel.importWallpaper(uri = TEST_WALLPAPER_URI)
            requireNotNull(expectMostRecentItem())
            coEvery { mockWallpaperStore.importPickedImage(any()) } returns
                WallpaperImportResult.Imported(fileName = inputSecondDraft)
            viewModel.importWallpaper(uri = TEST_WALLPAPER_URI)
            val actualState: ThemeEditorUiState = requireNotNull(expectMostRecentItem())
            assertEquals(ThemeWallpaper.Draft(fileName = inputSecondDraft), actualState.wallpaper)
        }
        coVerify(exactly = 2) { mockWallpaperStore.importPickedImage(uri = TEST_WALLPAPER_URI) }
        verify(exactly = 1) { mockWallpaperStore.deleteDraft(fileName = inputFirstDraft) }
    }

    @Test
    fun `removes a draft wallpaper and deletes its draft file`() = runTest {
        val mockWallpaperStore: IThemeWallpaperStore = createThemeWallpaperStoreMock(file = { File("draft.jpg") })
        val viewModel: ThemeEditorViewModel = createThemeEditorViewModel(mockWallpaperStore = mockWallpaperStore)
        viewModel.uiState.test {
            requireNotNull(expectMostRecentItem())
            viewModel.importWallpaper(uri = TEST_WALLPAPER_URI)
            requireNotNull(expectMostRecentItem())
            viewModel.removeWallpaper()
            val actualState: ThemeEditorUiState = requireNotNull(expectMostRecentItem())
            assertNull(actualState.wallpaper)
            assertFalse(actualState.isDirty)
        }
        verify(exactly = 1) { mockWallpaperStore.deleteDraft(fileName = TEST_WALLPAPER_DRAFT_NAME) }
    }

    @Test
    fun `shows a clear failure when a picked wallpaper is refused and clears it on a later success`() = runTest {
        val mockWallpaperStore: IThemeWallpaperStore = createThemeWallpaperStoreMock(
            importResult = WallpaperImportResult.Rejected(failure = WallpaperImportFailure.TOO_LARGE)
        )
        val viewModel: ThemeEditorViewModel = createThemeEditorViewModel(mockWallpaperStore = mockWallpaperStore)
        viewModel.uiState.test {
            requireNotNull(expectMostRecentItem())
            viewModel.importWallpaper(uri = TEST_WALLPAPER_URI)
            assertEquals(WallpaperImportFailure.TOO_LARGE, requireNotNull(expectMostRecentItem()).wallpaperImportFailure)
            coEvery { mockWallpaperStore.importPickedImage(any()) } returns
                WallpaperImportResult.Imported(fileName = TEST_WALLPAPER_DRAFT_NAME)
            viewModel.importWallpaper(uri = TEST_WALLPAPER_URI)
            val actualState: ThemeEditorUiState = requireNotNull(expectMostRecentItem())
            assertEquals(ThemeWallpaper.Draft(fileName = TEST_WALLPAPER_DRAFT_NAME), actualState.wallpaper)
            assertNull(actualState.wallpaperImportFailure)
        }
    }

    @Test
    fun `restores the draft wallpaper after process death and keeps its draft file`() = runTest {
        val inputDraftFile: File = File("draft.jpg")
        val mockWallpaperStore: IThemeWallpaperStore = createThemeWallpaperStoreMock(file = { inputDraftFile })
        val inputSavedStateHandle: SavedStateHandle = SavedStateHandle()
        val firstViewModel: ThemeEditorViewModel = createThemeEditorViewModel(
            mockWallpaperStore = mockWallpaperStore,
            savedStateHandle = inputSavedStateHandle
        )
        firstViewModel.uiState.test { requireNotNull(expectMostRecentItem()) }
        firstViewModel.importWallpaper(uri = TEST_WALLPAPER_URI)
        val recreatedViewModel: ThemeEditorViewModel = createThemeEditorViewModel(
            mockWallpaperStore = mockWallpaperStore,
            savedStateHandle = inputSavedStateHandle
        )
        recreatedViewModel.uiState.test {
            val actualState: ThemeEditorUiState = requireNotNull(expectMostRecentItem())
            assertEquals(ThemeWallpaper.Draft(fileName = TEST_WALLPAPER_DRAFT_NAME), actualState.wallpaper)
            assertTrue(actualState.isDirty)
        }
        verify(exactly = 0) { mockWallpaperStore.deleteDraft(any()) }
    }

    @Test
    fun `the newest overlapping pick wins`() = runTest {
        val inputFirstDraft: String = TEST_WALLPAPER_DRAFT_NAME
        val inputSecondDraft: String = "44444444-4444-4444-8444-444444444444.jpg"
        val inputFirstPick: CompletableDeferred<WallpaperImportResult> = CompletableDeferred()
        val inputSecondPick: CompletableDeferred<WallpaperImportResult> = CompletableDeferred()
        var pickCalls: Int = 0
        var actualFirstPickCancelled: Boolean = false
        val mockWallpaperStore: IThemeWallpaperStore = createThemeWallpaperStoreMock(file = { File("draft.jpg") })
        coEvery { mockWallpaperStore.importPickedImage(any()) } coAnswers {
            pickCalls++
            if (pickCalls == 1) {
                try {
                    inputFirstPick.await()
                } finally {
                    actualFirstPickCancelled = true
                }
            } else {
                inputSecondPick.await()
            }
        }
        val viewModel: ThemeEditorViewModel = createThemeEditorViewModel(mockWallpaperStore = mockWallpaperStore)

        viewModel.uiState.test {
            requireNotNull(expectMostRecentItem())
            viewModel.importWallpaper(uri = TEST_WALLPAPER_URI)
            viewModel.importWallpaper(uri = TEST_WALLPAPER_URI)
            inputSecondPick.complete(WallpaperImportResult.Imported(fileName = inputSecondDraft))
            advanceUntilIdle()
            val actualSecondState: ThemeEditorUiState = requireNotNull(expectMostRecentItem())
            inputFirstPick.complete(WallpaperImportResult.Imported(fileName = inputFirstDraft))
            advanceUntilIdle()

            assertEquals(ThemeWallpaper.Draft(fileName = inputSecondDraft), actualSecondState.wallpaper)
            assertEquals(ThemeWallpaper.Draft(fileName = inputSecondDraft), viewModel.uiState.value?.wallpaper)
        }
        assertTrue(actualFirstPickCancelled)
        coVerify(exactly = 2) { mockWallpaperStore.importPickedImage(uri = TEST_WALLPAPER_URI) }
        verify(exactly = 0) { mockWallpaperStore.deleteDraft(any()) }
    }

    @Test
    fun `removing the wallpaper cancels an in-flight pick`() = assertInFlightPickCancelled { viewModel: ThemeEditorViewModel ->
        viewModel.removeWallpaper()
    }

    @Test
    fun `discarding the draft cancels an in-flight pick`() = assertInFlightPickCancelled { viewModel: ThemeEditorViewModel ->
        viewModel.discardDraft()
    }

    @Test
    fun `keeps the draft during a save and ignores a pick, remove or discard until the save succeeds`() = runTest {
        val inputDraftFile: File = File("draft.jpg")
        val inputSaveStarted: CompletableDeferred<Unit> = CompletableDeferred()
        val inputSaveGate: CompletableDeferred<Unit> = CompletableDeferred()
        val mockThemeRepository: IThemeRepository = createThemeEditorRepositoryMock()
        coEvery { mockThemeRepository.saveTheme(any(), any(), any()) } coAnswers {
            inputSaveStarted.complete(Unit)
            inputSaveGate.await()
        }
        val mockWallpaperStore: IThemeWallpaperStore = createThemeWallpaperStoreMock(file = { inputDraftFile })
        val viewModel: ThemeEditorViewModel = createThemeEditorViewModel(
            mockThemeRepository = mockThemeRepository,
            mockWallpaperStore = mockWallpaperStore
        )

        viewModel.uiState.test {
            requireNotNull(expectMostRecentItem())
            viewModel.importWallpaper(uri = TEST_WALLPAPER_URI)
            assertEquals(
                ThemeWallpaper.Draft(fileName = TEST_WALLPAPER_DRAFT_NAME),
                requireNotNull(expectMostRecentItem()).wallpaper
            )
            viewModel.saveNewTheme(name = TEST_THEME_NAME)
            assertTrue(inputSaveStarted.isCompleted)
            viewModel.importWallpaper(uri = TEST_WALLPAPER_URI)
            viewModel.removeWallpaper()
            viewModel.discardDraft()

            assertEquals(true, viewModel.uiState.value?.isSaving)
            assertEquals(
                ThemeWallpaper.Draft(fileName = TEST_WALLPAPER_DRAFT_NAME),
                viewModel.uiState.value?.wallpaper
            )
            verify(exactly = 0) { mockWallpaperStore.deleteDraft(any()) }
            coVerify(exactly = 1) { mockWallpaperStore.importPickedImage(uri = TEST_WALLPAPER_URI) }
            inputSaveGate.complete(Unit)
            advanceUntilIdle()
            val actualFinishedState: ThemeEditorUiState = requireNotNull(expectMostRecentItem())
            assertFalse(actualFinishedState.isSaving)
            assertEquals(ThemeWallpaper.Draft(fileName = TEST_WALLPAPER_DRAFT_NAME), actualFinishedState.wallpaper)
        }
        verify(exactly = 1) { mockWallpaperStore.deleteDraft(fileName = TEST_WALLPAPER_DRAFT_NAME) }
        coVerify(exactly = 1) { mockWallpaperStore.importPickedImage(uri = TEST_WALLPAPER_URI) }
    }

    @Test
    fun `deletes a picked draft wallpaper when the draft is discarded and clears its reference`() = runTest {
        val mockWallpaperStore: IThemeWallpaperStore = createThemeWallpaperStoreMock(file = { File("draft.jpg") })
        val inputSavedStateHandle: SavedStateHandle = SavedStateHandle()
        val viewModel: ThemeEditorViewModel = createThemeEditorViewModel(
            mockWallpaperStore = mockWallpaperStore,
            savedStateHandle = inputSavedStateHandle
        )
        viewModel.uiState.test {
            requireNotNull(expectMostRecentItem())
            viewModel.importWallpaper(uri = TEST_WALLPAPER_URI)
            assertEquals(
                ThemeWallpaper.Draft(fileName = TEST_WALLPAPER_DRAFT_NAME),
                requireNotNull(expectMostRecentItem()).wallpaper
            )
            viewModel.discardDraft()
            assertNull(requireNotNull(expectMostRecentItem()).wallpaper)
        }
        verify(exactly = 1) { mockWallpaperStore.deleteDraft(fileName = TEST_WALLPAPER_DRAFT_NAME) }
        assertNull(inputSavedStateHandle.get<String>("theme_editor_draft_wallpaper"))
    }

    @Test
    fun `keeps the picked draft wallpaper after the editor ViewModel is cleared and restores it`() = runTest {
        val inputContext: Context = RuntimeEnvironment.getApplication()
        val wallpaperStore: IThemeWallpaperStore = createThemeWallpaperStore(
            context = inputContext,
            dispatcher = UnconfinedTestDispatcher()
        )
        val inputImage: File = createWallpaperImageFile(directory = inputContext.cacheDir, width = 32, height = 32)
        val inputSavedStateHandle: SavedStateHandle = SavedStateHandle()
        val mockThemeRepository: IThemeRepository = createThemeEditorRepositoryMock()
        coEvery { mockThemeRepository.saveTheme(any(), any(), any()) } just Runs
        val firstViewModel: ThemeEditorViewModel = createThemeEditorViewModel(
            mockThemeRepository = mockThemeRepository,
            mockWallpaperStore = wallpaperStore,
            savedStateHandle = inputSavedStateHandle
        )
        val viewModelStore: ViewModelStore = createViewModelStoreOf(firstViewModel)
        var actualDraftName: String = ""
        firstViewModel.uiState.test {
            requireNotNull(expectMostRecentItem())
            firstViewModel.importWallpaper(uri = Uri.fromFile(inputImage))
            val actualState: ThemeEditorUiState = requireNotNull(expectMostRecentItem())
            actualDraftName = (actualState.wallpaper as ThemeWallpaper.Draft).fileName
        }
        viewModelStore.clear()
        val restoredViewModel: ThemeEditorViewModel = createThemeEditorViewModel(
            mockThemeRepository = mockThemeRepository,
            mockWallpaperStore = wallpaperStore,
            savedStateHandle = inputSavedStateHandle
        )
        restoredViewModel.uiState.test {
            val actualState: ThemeEditorUiState = requireNotNull(expectMostRecentItem())
            assertEquals(ThemeWallpaper.Draft(fileName = actualDraftName), actualState.wallpaper)
            val actualDraftFile: File? = wallpaperStore.file(wallpaper = ThemeWallpaper.Draft(fileName = actualDraftName))
            assertTrue(actualDraftFile?.isFile == true)
            restoredViewModel.saveNewTheme(name = TEST_THEME_NAME)
            advanceUntilIdle()
            expectMostRecentItem()
            coVerify(exactly = 1) {
                mockThemeRepository.saveTheme(TEST_THEME_NAME, TEST_EDITOR_CURRENT_LOOK, requireNotNull(actualDraftFile))
            }
        }
    }

    @Test
    fun `saves a new theme with its draft wallpaper and deletes the draft after saving`() = runTest {
        val inputDraftFile: File = File("draft.jpg")
        val mockThemeRepository: IThemeRepository = createThemeEditorRepositoryMock()
        coEvery { mockThemeRepository.saveTheme(any(), any(), any()) } just Runs
        val mockWallpaperStore: IThemeWallpaperStore = createThemeWallpaperStoreMock(file = { inputDraftFile })
        val viewModel: ThemeEditorViewModel = createThemeEditorViewModel(
            mockThemeRepository = mockThemeRepository,
            mockWallpaperStore = mockWallpaperStore
        )
        viewModel.uiState.test { requireNotNull(expectMostRecentItem()) }
        viewModel.importWallpaper(uri = TEST_WALLPAPER_URI)
        viewModel.saveNewTheme(name = TEST_THEME_NAME)
        advanceUntilIdle()
        coVerify(exactly = 1) {
            mockThemeRepository.saveTheme(TEST_THEME_NAME, TEST_EDITOR_CURRENT_LOOK, inputDraftFile)
        }
        verify(exactly = 1) { mockWallpaperStore.deleteDraft(fileName = TEST_WALLPAPER_DRAFT_NAME) }
    }

    @Test
    fun `keeps the draft wallpaper file when saving the theme fails`() = runTest {
        val inputDraftFile: File = File("draft.jpg")
        val mockThemeRepository: IThemeRepository = createThemeEditorRepositoryMock()
        coEvery { mockThemeRepository.saveTheme(any(), any(), any()) } throws IOException("No space")
        val mockWallpaperStore: IThemeWallpaperStore = createThemeWallpaperStoreMock(file = { inputDraftFile })
        val viewModel: ThemeEditorViewModel = createThemeEditorViewModel(
            mockThemeRepository = mockThemeRepository,
            mockWallpaperStore = mockWallpaperStore
        )
        viewModel.uiState.test { requireNotNull(expectMostRecentItem()) }
        viewModel.importWallpaper(uri = TEST_WALLPAPER_URI)
        viewModel.saveNewTheme(name = TEST_THEME_NAME)
        advanceUntilIdle()
        verify(exactly = 0) { mockWallpaperStore.deleteDraft(any()) }
        assertEquals(ThemeWallpaper.Draft(fileName = TEST_WALLPAPER_DRAFT_NAME), viewModel.uiState.value?.wallpaper)
        viewModel.events.test { expectNoEvents() }
    }

    @Test
    fun `saves an edited theme replacing and removing its stored wallpaper`() = runTest {
        val inputTheme: Theme = createEditedTheme().copy(wallpaper = ThemeWallpaper.Stored(fileName = TEST_WALLPAPER_STORED_NAME))
        val inputDraftFile: File = File("draft.jpg")
        val mockThemeRepository: IThemeRepository = createThemeEditorRepositoryMock(themes = listOf(inputTheme))
        coEvery { mockThemeRepository.updateTheme(any(), any(), any()) } returns true
        val mockWallpaperStore: IThemeWallpaperStore = createThemeWallpaperStoreMock(file = { inputDraftFile })
        val viewModel: ThemeEditorViewModel = createThemeEditorViewModel(
            mockThemeRepository = mockThemeRepository,
            mockWallpaperStore = mockWallpaperStore,
            savedStateHandle = createThemeEditorSavedStateHandle()
        )
        viewModel.uiState.test {
            val actualState: ThemeEditorUiState = requireNotNull(expectMostRecentItem())
            assertEquals(ThemeWallpaper.Stored(fileName = TEST_WALLPAPER_STORED_NAME), actualState.wallpaper)
            assertEquals(actualState.wallpaper, actualState.baselineWallpaper)
        }
        viewModel.importWallpaper(uri = TEST_WALLPAPER_URI)
        viewModel.saveEditedTheme()
        advanceUntilIdle()
        coVerify(exactly = 1) {
            mockThemeRepository.updateTheme(
                themeId = TEST_EDITOR_THEME_ID,
                snapshot = TEST_EDITOR_SAVED_SNAPSHOT,
                wallpaper = ThemeWallpaperChange.New(inputDraftFile)
            )
        }
        verify(exactly = 1) { mockWallpaperStore.deleteDraft(fileName = TEST_WALLPAPER_DRAFT_NAME) }
    }

    @Test
    fun `removes the stored wallpaper of an edited theme on save`() = runTest {
        val inputTheme: Theme = createEditedTheme().copy(wallpaper = ThemeWallpaper.Stored(fileName = TEST_WALLPAPER_STORED_NAME))
        val mockThemeRepository: IThemeRepository = createThemeEditorRepositoryMock(themes = listOf(inputTheme))
        coEvery { mockThemeRepository.updateTheme(any(), any(), any()) } returns true
        val viewModel: ThemeEditorViewModel = createThemeEditorViewModel(
            mockThemeRepository = mockThemeRepository,
            savedStateHandle = createThemeEditorSavedStateHandle()
        )
        viewModel.uiState.test { requireNotNull(expectMostRecentItem()) }
        viewModel.removeWallpaper()
        assertTrue(viewModel.uiState.value?.isDirty == true)
        viewModel.saveEditedTheme()
        advanceUntilIdle()
        coVerify(exactly = 1) {
            mockThemeRepository.updateTheme(
                themeId = TEST_EDITOR_THEME_ID,
                snapshot = TEST_EDITOR_SAVED_SNAPSHOT,
                wallpaper = ThemeWallpaperChange.Remove
            )
        }
    }

    @Test
    fun `keeps an unsaved draft and its wallpaper when the editor is cleared and resumes it still dirty`() = runTest {
        val inputTheme: Theme = createEditedTheme()
        val mockWallpaperStore: IThemeWallpaperStore = createThemeWallpaperStoreMock(file = { File("draft.jpg") })
        val keptDraftStore: IKeptThemeDraftStore = createKeptThemeDraftStore(wallpaperStore = mockWallpaperStore)
        val firstViewModel: ThemeEditorViewModel = createThemeEditorViewModel(
            mockThemeRepository = createThemeEditorRepositoryMock(themes = listOf(inputTheme)),
            mockWallpaperStore = mockWallpaperStore,
            keptDraftStore = keptDraftStore,
            savedStateHandle = createThemeEditorSavedStateHandle()
        )
        firstViewModel.setTextSize(TextSize(120))
        firstViewModel.importWallpaper(uri = TEST_WALLPAPER_URI)
        createViewModelStoreOf(firstViewModel).clear()
        val inputRenamedTheme: Theme = inputTheme.copy(name = TEST_OTHER_THEME_NAME)

        val resumedViewModel: ThemeEditorViewModel = createThemeEditorViewModel(
            mockThemeRepository = createThemeEditorRepositoryMock(themes = listOf(inputRenamedTheme)),
            mockWallpaperStore = mockWallpaperStore,
            keptDraftStore = keptDraftStore,
            savedStateHandle = createThemeEditorSavedStateHandle()
        )

        resumedViewModel.uiState.test {
            val actualState: ThemeEditorUiState = requireNotNull(expectMostRecentItem())
            assertEquals(ThemeEditorMode.Edit(themeId = TEST_EDITOR_THEME_ID, name = TEST_OTHER_THEME_NAME), actualState.mode)
            assertEquals(TEST_EDITOR_SAVED_SNAPSHOT.copy(textSize = TextSize(120)), actualState.draft)
            assertEquals(TEST_EDITOR_SAVED_SNAPSHOT, actualState.baseline)
            assertEquals(ThemeWallpaper.Draft(fileName = TEST_WALLPAPER_DRAFT_NAME), actualState.wallpaper)
            assertTrue(actualState.isDirty)
        }
        assertNull(keptDraftStore.keptDraft.value)
        verify(exactly = 0) { mockWallpaperStore.deleteDraft(any()) }
    }

    @Test
    fun `resumes a kept new theme draft only when creating a theme`() = runTest {
        val inputDraft: ThemeEditorDraft = createThemeEditorDraft()
        val keptDraftStore: IKeptThemeDraftStore = createKeptThemeDraftStore()
        keptDraftStore.keepDraft(draft = inputDraft)

        createThemeEditorViewModel(
            mockThemeRepository = createThemeEditorRepositoryMock(themes = listOf(createEditedTheme())),
            keptDraftStore = keptDraftStore,
            savedStateHandle = createThemeEditorSavedStateHandle()
        )
        assertEquals(inputDraft, keptDraftStore.keptDraft.value)
        val viewModel: ThemeEditorViewModel = createThemeEditorViewModel(keptDraftStore = keptDraftStore)

        viewModel.uiState.test { assertEquals(inputDraft.draft, requireNotNull(expectMostRecentItem()).draft) }
        assertNull(keptDraftStore.keptDraft.value)
    }

    @Test
    fun `does not keep an unchanged draft`() = assertDraftNotKept {}

    @Test
    fun `does not keep a discarded draft`() = assertDraftNotKept { viewModel: ThemeEditorViewModel ->
        viewModel.setTextSize(TextSize(120))
        viewModel.discardDraft()
    }

    @Test
    fun `does not keep a saved draft`() = assertDraftNotKept { viewModel: ThemeEditorViewModel ->
        viewModel.setTextSize(TextSize(120))
        viewModel.saveNewTheme(name = TEST_NEW_THEME_NAME)
    }

    @Test
    fun `finishes a running save when the editor is cleared and does not keep its draft`() =
        assertSaveFinishedAfterClear(inputFailure = null, expectedKept = false)

    @Test
    fun `keeps the draft when a save that was running as the editor was cleared fails`() =
        assertSaveFinishedAfterClear(inputFailure = IOException("No space"), expectedKept = true)

    @Test
    fun `the restored SavedStateHandle draft wins over a kept draft and releases its own copy`() = runTest {
        val inputSavedStateHandle: SavedStateHandle = SavedStateHandle()
        val mockWallpaperStore: IThemeWallpaperStore = createThemeWallpaperStoreMock(file = { File("draft.jpg") })
        val keptDraftStore: IKeptThemeDraftStore = createKeptThemeDraftStore(wallpaperStore = mockWallpaperStore)
        val firstViewModel: ThemeEditorViewModel = createThemeEditorViewModel(
            mockWallpaperStore = mockWallpaperStore,
            keptDraftStore = keptDraftStore,
            savedStateHandle = inputSavedStateHandle
        )
        firstViewModel.importWallpaper(uri = TEST_WALLPAPER_URI)
        createViewModelStoreOf(firstViewModel).clear()
        assertTrue(keptDraftStore.keptDraft.value?.isDirty == true)

        createThemeEditorViewModel(
            mockWallpaperStore = mockWallpaperStore,
            keptDraftStore = keptDraftStore,
            savedStateHandle = inputSavedStateHandle
        )
        assertNull(keptDraftStore.keptDraft.value)
        verify(exactly = 0) { mockWallpaperStore.deleteDraft(any()) }
        val inputOtherDraft: ThemeEditorDraft = createThemeEditorDraft()
        keptDraftStore.keepDraft(draft = inputOtherDraft)
        val restoredViewModel: ThemeEditorViewModel = createThemeEditorViewModel(
            mockWallpaperStore = mockWallpaperStore,
            keptDraftStore = keptDraftStore,
            savedStateHandle = inputSavedStateHandle
        )

        restoredViewModel.uiState.test {
            assertEquals(TEST_EDITOR_CURRENT_LOOK, requireNotNull(expectMostRecentItem()).draft)
        }
        assertEquals(inputOtherDraft, keptDraftStore.keptDraft.value)
    }

    @Test
    fun `protects a restored draft wallpaper from age cleanup`() = runTest {
        val inputSavedStateHandle: SavedStateHandle = SavedStateHandle()
        createThemeEditorViewModel(savedStateHandle = inputSavedStateHandle).importWallpaper(uri = TEST_WALLPAPER_URI)
        val mockWallpaperStore: IThemeWallpaperStore = createThemeWallpaperStoreMock()

        createThemeEditorViewModel(mockWallpaperStore = mockWallpaperStore, savedStateHandle = inputSavedStateHandle)

        verify(exactly = 1) { mockWallpaperStore.retainDraft(fileName = TEST_WALLPAPER_DRAFT_NAME) }
    }

    @Test
    fun `ignores a wallpaper picked after the draft was discarded or saved`() = runTest {
        val inputEndings: List<(ThemeEditorViewModel) -> Unit> = listOf(
            { viewModel -> viewModel.discardDraft() },
            { viewModel -> viewModel.saveNewTheme(name = TEST_NEW_THEME_NAME) }
        )
        inputEndings.forEach { endDraft: (ThemeEditorViewModel) -> Unit ->
            val mockWallpaperStore: IThemeWallpaperStore = createThemeWallpaperStoreMock()
            val viewModel: ThemeEditorViewModel = createThemeEditorViewModel(mockWallpaperStore = mockWallpaperStore)
            endDraft(viewModel)
            advanceUntilIdle()

            viewModel.importWallpaper(uri = TEST_WALLPAPER_URI)

            coVerify(exactly = 0) { mockWallpaperStore.importPickedImage(any()) }
        }
    }

    @Test
    fun `discards the kept draft of a theme that is gone`() = runTest {
        val keptDraftStore: IKeptThemeDraftStore = createKeptThemeDraftStore()
        keptDraftStore.keepDraft(
            draft = createThemeEditorDraft(mode = ThemeEditorMode.Edit(themeId = TEST_EDITOR_THEME_ID, name = TEST_THEME_NAME))
        )

        val viewModel: ThemeEditorViewModel = createThemeEditorViewModel(
            keptDraftStore = keptDraftStore,
            savedStateHandle = createThemeEditorSavedStateHandle()
        )

        viewModel.events.test { assertEquals(ThemeEditorEvent.ThemeNotFound, awaitItem()) }
        assertNull(keptDraftStore.keptDraft.value)
    }

    private fun assertDraftNotKept(editDraft: (ThemeEditorViewModel) -> Unit) = runTest {
        val keptDraftStore: IKeptThemeDraftStore = createKeptThemeDraftStore()
        val viewModel: ThemeEditorViewModel = createThemeEditorViewModel(keptDraftStore = keptDraftStore)
        editDraft(viewModel)
        advanceUntilIdle()

        createViewModelStoreOf(viewModel).clear()

        assertNull(keptDraftStore.keptDraft.value)
    }

    private fun assertSaveFinishedAfterClear(inputFailure: IOException?, expectedKept: Boolean) = runTest {
        val inputSaveGate: CompletableDeferred<Unit> = CompletableDeferred()
        var actualSaveFinished: Boolean = false
        val mockThemeRepository: IThemeRepository = createThemeEditorRepositoryMock()
        coEvery { mockThemeRepository.saveTheme(any(), any(), any()) } coAnswers {
            inputSaveGate.await()
            actualSaveFinished = true
            inputFailure?.let { failure: IOException -> throw failure }
        }
        val keptDraftStore: IKeptThemeDraftStore = createKeptThemeDraftStore()
        val viewModel: ThemeEditorViewModel = createThemeEditorViewModel(
            mockThemeRepository = mockThemeRepository,
            keptDraftStore = keptDraftStore
        )
        viewModel.setTextSize(TextSize(120))
        viewModel.saveNewTheme(name = TEST_NEW_THEME_NAME)

        createViewModelStoreOf(viewModel).clear()
        assertNull(keptDraftStore.keptDraft.value)
        inputSaveGate.complete(Unit)
        advanceUntilIdle()

        assertTrue(actualSaveFinished)
        assertEquals(expectedKept, keptDraftStore.keptDraft.value != null)
    }

    private fun assertInFlightPickCancelled(cancelPick: (ThemeEditorViewModel) -> Unit) = runTest {
        val inputPick: CompletableDeferred<WallpaperImportResult> = CompletableDeferred()
        var actualPickCancelled: Boolean = false
        val mockWallpaperStore: IThemeWallpaperStore = createThemeWallpaperStoreMock(file = { File("draft.jpg") })
        coEvery { mockWallpaperStore.importPickedImage(any()) } coAnswers {
            try {
                inputPick.await()
            } finally {
                actualPickCancelled = true
            }
        }
        val viewModel: ThemeEditorViewModel = createThemeEditorViewModel(mockWallpaperStore = mockWallpaperStore)

        viewModel.uiState.test {
            requireNotNull(expectMostRecentItem())
            viewModel.importWallpaper(uri = TEST_WALLPAPER_URI)
            cancelPick(viewModel)
            inputPick.complete(WallpaperImportResult.Imported(fileName = TEST_WALLPAPER_DRAFT_NAME))
            advanceUntilIdle()

            assertNull(viewModel.uiState.value?.wallpaper)
        }
        assertTrue(actualPickCancelled)
        verify(exactly = 0) { mockWallpaperStore.deleteDraft(any()) }
    }
}
