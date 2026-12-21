package core.lifecycle

import androidx.lifecycle.SavedStateHandle
import core.data.accessibility.ILockScreenSource
import core.data.cleanup.IStaleKeyCleanup
import core.data.cleanup.IStoredKeyClassifier
import core.data.files.IDownloadsFileWriter
import core.data.files.IOpenedFileKindResolver
import core.data.fonts.IImportedFontImporter
import core.data.fonts.IImportedFontStore
import core.data.icons.IIconImageImporter
import core.data.icons.IIconImageStore
import core.data.icons.IIconPackSource
import core.data.launchables.ILaunchableRepository
import core.data.popups.IPopupRepository
import core.data.prefs.IPreferencesRepository
import core.data.profiles.IPrivateSpaceStatus
import core.data.search.IShortcutSearchSource
import core.data.shortcuts.IPopupShortcutPinSource
import core.data.shortcuts.IShortcutListener
import core.data.shortcuts.IShortcutPickerSource
import core.data.shortcuts.IShortcutPinCoordinator
import core.data.shortcuts.IStandaloneShortcutPinSource
import core.data.shortcuts.IStandaloneShortcutRepository
import core.data.shortcuts.IStandaloneShortcutSource
import core.data.themes.IReadyMadeThemeRepository
import core.data.themes.IThemeExportRepository
import core.data.themes.IThemeFileWriter
import core.data.themes.IThemeImportRepository
import core.data.themes.IThemePreviewSource
import core.data.themes.IThemeRepository
import core.data.wallpapers.IThemeWallpaperStore
import core.data.wallpapers.IWallpaperSource
import core.ui.IHomeIconsDrawn
import core.util.IAnnouncementDelay
import core.util.IRailProcess
import feature.settings.IKeptThemeDraftStore
import feature.settings.ThemeEditorViewModel
import feature.settings.ThemesViewModel
import io.mockk.every
import io.mockk.mockk
import io.mockk.verify
import org.junit.After
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertSame
import org.junit.Test
import org.junit.runner.RunWith
import org.koin.core.context.GlobalContext
import org.koin.core.context.loadKoinModules
import org.koin.core.context.stopKoin
import org.koin.core.parameter.parametersOf
import org.koin.dsl.module
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(application = MainApplication::class, sdk = [35])
class MainApplicationModulesTest {
    private val mockRailProcess: IRailProcess = mockk(relaxed = true)
    private val mockHomeIconsDrawn: IHomeIconsDrawn = mockk(relaxed = true)
    private val mockRestoreRestarter: IRestoreRestarter = mockk(relaxed = true)

    @After
    fun stopKoinAfterTest() {
        stopKoin()
    }

    @Test
    fun `resolves the repository singletons without a dependency cycle`() {
        val koin = GlobalContext.get()
        assertNotNull(koin.get<IPreferencesRepository>())
        assertNotNull(koin.get<ILockScreenSource>())
        assertNotNull(koin.get<IIconPackSource>())
        assertNotNull(koin.get<IIconImageStore>())
        assertNotNull(koin.get<IIconImageImporter>())
        assertNotNull(koin.get<IImportedFontStore>())
        assertNotNull(koin.get<IImportedFontImporter>())
        assertNotNull(koin.get<IPrivateSpaceStatus>())
        assertNotNull(koin.get<ILaunchableRepository>())
        assertNotNull(koin.get<IShortcutListener>())
        assertNotNull(koin.get<IShortcutPickerSource>())
        assertNotNull(koin.get<IShortcutSearchSource>())
        assertNotNull(koin.get<IPopupShortcutPinSource>())
        assertNotNull(koin.get<IStandaloneShortcutSource>())
        assertNotNull(koin.get<IStandaloneShortcutPinSource>())
        assertNotNull(koin.get<IShortcutPinCoordinator>())
        assertNotNull(koin.get<IStandaloneShortcutRepository>())
        assertNotNull(koin.get<IThemeRepository>())
        assertNotNull(koin.get<IReadyMadeThemeRepository>())
        assertNotNull(koin.get<IThemePreviewSource>())
        assertNotNull(koin.get<IThemeFileWriter>())
        assertNotNull(koin.get<IThemeExportRepository>())
        assertNotNull(koin.get<IThemeImportRepository>())
        assertNotNull(koin.get<IOpenedFileKindResolver>())
        assertNotNull(koin.get<IDownloadsFileWriter>())
        assertNotNull(koin.get<IPopupRepository>())
        assertNotNull(koin.get<IStoredKeyClassifier>())
        assertNotNull(koin.get<IStaleKeyCleanup>())
        assertNotNull(koin.get<IHomeIconsDrawn>())
        assertNotNull(koin.get<IRailProcess>())
        assertNotNull(koin.get<IAnnouncementDelay>())
        assertNotNull(koin.get<IRestoreRestarter>())
    }

    @Test
    fun `resolves the Themes ViewModels and the stores they share`() {
        val koin = GlobalContext.get()
        assertNotNull(koin.get<IThemeWallpaperStore>())
        assertNotNull(koin.get<IWallpaperSource>())
        assertSame(koin.get<IKeptThemeDraftStore>(), koin.get<IKeptThemeDraftStore>())
        assertNotNull(koin.get<ThemesViewModel>())
        assertNotNull(koin.get<ThemeEditorViewModel> { parametersOf(SavedStateHandle()) })
    }

    @Test
    fun `starts application-scoped work in the main process`() {
        val inputApplication: MainApplication = mockApplicationProcess(isRestartHelperProcess = false)
        inputApplication.onCreate()
        verify(exactly = 1) { mockRailProcess.isRestartHelperProcess() }
        verify(exactly = 1) { mockHomeIconsDrawn.start() }
        verify(exactly = 1) { mockRestoreRestarter.start() }
    }

    @Test
    fun `skips application-scoped work in the phoenix process`() {
        val inputApplication: MainApplication = mockApplicationProcess(isRestartHelperProcess = true)
        inputApplication.onCreate()
        verify(exactly = 1) { mockRailProcess.isRestartHelperProcess() }
        verify(exactly = 0) { mockHomeIconsDrawn.start() }
        verify(exactly = 0) { mockRestoreRestarter.start() }
    }

    private fun mockApplicationProcess(isRestartHelperProcess: Boolean): MainApplication {
        every { mockRailProcess.isRestartHelperProcess() } returns isRestartHelperProcess
        loadKoinModules(
            module {
                single<IRailProcess> { mockRailProcess }
                single<IHomeIconsDrawn> { mockHomeIconsDrawn }
                single<IRestoreRestarter> { mockRestoreRestarter }
            }
        )
        return RuntimeEnvironment.getApplication() as MainApplication
    }
}
