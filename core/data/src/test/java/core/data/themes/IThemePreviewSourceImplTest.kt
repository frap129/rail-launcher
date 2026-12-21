package core.data.themes

import app.cash.turbine.test
import core.data.R
import core.data.appearance.FontId
import core.data.appearance.TextColor
import core.data.appearance.ThemeMode
import core.data.apps.model.App
import core.data.fonts.IImportedFontStore
import core.data.fonts.ImportedFont
import core.data.icons.IIconRepository
import core.data.icons.model.DotColor
import core.data.icons.model.Icon
import core.data.icons.model.IconPack
import core.data.icons.model.IconShape
import core.data.icons.model.IconStyle
import core.data.launchables.model.Launchable
import core.data.prefs.ClockStyle
import core.data.prefs.HeaderAlignment
import core.data.prefs.HeaderSize
import core.data.profiles.ProfileKind
import core.data.testing.MISSING_ICON_PACK_PACKAGE
import core.data.testing.TEST_ACCENT_COLOR
import core.data.testing.TEST_ICON_PACK_PACKAGE
import core.data.testing.TEST_IMPORTED_FONT
import core.data.testing.TEST_IMPORTED_FONT_ID
import core.data.testing.TEST_SDK
import core.data.testing.WORK_USER_ID
import core.data.testing.createApp
import core.data.testing.createAppRepositoryMock
import core.data.testing.createCustomIconPack
import core.data.testing.createIconRepositoryMock
import core.data.testing.createImportedFontStoreMock
import core.data.testing.createProfileInfo
import core.data.testing.createTestFontFile
import io.mockk.coEvery
import io.mockk.coVerify
import java.io.File
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

private const val SAMPLE_PACKAGE_PREFIX: String = "com.example.sample"
private const val PACK_ICON_RES_ID: Int = 42
private const val SAMPLE_ICON_RES_ID: Int = 1
private val SAMPLE_APP_NAMES: List<String> = listOf("Delta", "Alpha", "Charlie", "Bravo", "Echo")

@RunWith(RobolectricTestRunner::class)
@Config(manifest = Config.NONE, sdk = [TEST_SDK])
class IThemePreviewSourceImplTest {
    @Test
    fun `resolves an Icon pack that is not installed to the System pack`() = runTest {
        val inputSnapshot: ThemeSnapshot = ThemeSnapshot(iconPack = MISSING_ICON_PACK_PACKAGE)
        val mockIconRepository: IIconRepository = createIconRepositoryMock(
            inputIcon = Icon.RailIcon(resId = SAMPLE_ICON_RES_ID),
            installedIconPacks = setOf(IconPack.SystemIconPack, createCustomIconPack(packageName = TEST_ICON_PACK_PACKAGE))
        )
        val source: IThemePreviewSource = createSource(iconRepository = mockIconRepository)

        val actualSnapshot: ThemeSnapshot = source.previewContent(snapshot = inputSnapshot).snapshot

        assertNull(actualSnapshot.iconPack)
        coVerify(exactly = 0) { mockIconRepository.getAppIcons(any(), any()) }
    }

    @Test
    fun `keeps an installed Icon pack even before the cached pack flow lists it`() = runTest {
        val inputSnapshot: ThemeSnapshot = ThemeSnapshot(iconPack = TEST_ICON_PACK_PACKAGE)
        val mockIconRepository: IIconRepository = createIconRepositoryMock(
            inputIcon = Icon.RailIcon(resId = SAMPLE_ICON_RES_ID),
            iconPacks = MutableStateFlow(setOf(IconPack.SystemIconPack)),
            installedIconPacks = setOf(IconPack.SystemIconPack, createCustomIconPack(packageName = TEST_ICON_PACK_PACKAGE))
        )
        val source: IThemePreviewSource = createSource(iconRepository = mockIconRepository)

        val actualSnapshot: ThemeSnapshot = source.previewContent(snapshot = inputSnapshot).snapshot

        assertEquals(TEST_ICON_PACK_PACKAGE, actualSnapshot.iconPack)
    }

    @Test
    fun `resolves an unavailable Imported font to the system font and keeps the available one`() = runTest {
        val inputSnapshot: ThemeSnapshot = ThemeSnapshot(
            fontId = FontId("missing-font.ttf"),
            twoFontMode = true,
            decorativeFontId = TEST_IMPORTED_FONT_ID
        )
        val inputFontFile: File = createTestFontFile(directory = RuntimeEnvironment.getApplication().cacheDir)
        val mockImportedFontStore: IImportedFontStore = createImportedFontStoreMock()
        coEvery { mockImportedFontStore.fontFile(TEST_IMPORTED_FONT_ID) } returns inputFontFile
        val source: IThemePreviewSource = createSource(importedFontStore = mockImportedFontStore)

        val actualSnapshot: ThemeSnapshot = source.previewContent(snapshot = inputSnapshot).snapshot

        assertEquals(FontId.SYSTEM, actualSnapshot.fontId)
        assertEquals(TEST_IMPORTED_FONT_ID, actualSnapshot.decorativeFontId)
    }

    @Test
    fun `keeps a preview font available while its file is not stored`() = runTest {
        val inputSnapshot: ThemeSnapshot = ThemeSnapshot(fontId = TEST_IMPORTED_FONT_ID)
        val inputPreviewFontFile: File = createTestFontFile(directory = RuntimeEnvironment.getApplication().cacheDir)
        val source: IThemePreviewSource = createSource()

        val actualSnapshot: ThemeSnapshot = source.previewContent(
            snapshot = inputSnapshot,
            previewFontFiles = mapOf(TEST_IMPORTED_FONT_ID to inputPreviewFontFile)
        ).snapshot

        assertEquals(TEST_IMPORTED_FONT_ID, actualSnapshot.fontId)
    }

    @Test
    fun `shows up to four personal Apps as sample Launchables by name`() = runTest {
        val inputApps: List<App> = SAMPLE_APP_NAMES.mapIndexed { index, name ->
            createApp(name = name, packageName = "$SAMPLE_PACKAGE_PREFIX.$index")
        } + listOf(
            createApp(
                name = "Work App",
                packageName = "$SAMPLE_PACKAGE_PREFIX.work",
                profileInfo = createProfileInfo(userId = WORK_USER_ID, kind = ProfileKind.Work)
            ),
            createApp(name = "Suspended", packageName = "$SAMPLE_PACKAGE_PREFIX.suspended", isSuspended = true)
        )
        val source: IThemePreviewSource = createSource(apps = inputApps)

        val actualLaunchables = source.previewContent(snapshot = ThemeSnapshot()).launchables

        assertEquals(listOf("Alpha", "Bravo", "Charlie", "Delta"), actualLaunchables.map { launchable -> launchable.name })
    }

    @Test
    fun `shows built-in sample Launchables when Apps have loaded but none are eligible`() = runTest {
        val inputSnapshot: ThemeSnapshot = ThemeSnapshot(
            iconShape = IconShape.CIRCLE,
            reshapeOldIcons = false,
            iconStyle = IconStyle.ICONS
        )
        val inputIneligibleApps: List<App> = listOf(
            createApp(
                name = "Work App",
                packageName = "$SAMPLE_PACKAGE_PREFIX.work",
                profileInfo = createProfileInfo(userId = WORK_USER_ID, kind = ProfileKind.Work)
            ),
            createApp(name = "Suspended", packageName = "$SAMPLE_PACKAGE_PREFIX.suspended", isSuspended = true)
        )
        val expectedNames: List<String> = listOf("Rail Settings", "Folder", "Folder", "Folder")
        val expectedIcons: List<Icon> = listOf(
            Icon.RailIcon(resId = R.drawable.settings_icon),
            Icon.ShapedIcon(icon = Icon.FolderIcon(shade = 0), shape = IconShape.CIRCLE),
            Icon.ShapedIcon(icon = Icon.FolderIcon(shade = 1), shape = IconShape.CIRCLE),
            Icon.ShapedIcon(icon = Icon.FolderIcon(shade = 2), shape = IconShape.CIRCLE)
        )

        listOf(emptyList(), inputIneligibleApps).forEach { apps: List<App> ->
            val actualLaunchables: List<Launchable> = createSource(apps = apps).previewContent(snapshot = inputSnapshot).launchables

            assertEquals(expectedNames, actualLaunchables.map { launchable -> launchable.name })
            assertEquals(expectedIcons, actualLaunchables.map { launchable -> launchable.icon })
        }
    }

    @Test
    fun `draws built-in sample Launchables in the snapshot Dots`() = runTest {
        val inputSnapshot: ThemeSnapshot = ThemeSnapshot(
            iconStyle = IconStyle.DOTS,
            dotColor = DotColor.ACCENT
        )

        val actualLaunchables: List<Launchable> = createSource(apps = emptyList()).previewContent(
            snapshot = inputSnapshot,
            accentColorArgb = TEST_ACCENT_COLOR.argb
        ).launchables

        assertEquals(
            Icon.DotIcon.AccentDotIcon(
                icon = Icon.RailIcon(resId = R.drawable.settings_icon),
                accentColorArgb = TEST_ACCENT_COLOR.argb
            ),
            actualLaunchables[0].icon
        )
        assertEquals(
            Icon.DotIcon.AccentDotIcon(
                icon = Icon.FolderIcon(shade = 0),
                accentColorArgb = TEST_ACCENT_COLOR.argb
            ),
            actualLaunchables[1].icon
        )
    }

    @Test
    fun `shapes and reshapes sample icons from the snapshot instead of the live settings`() = runTest {
        val inputApp: App = createApp(name = "Alpha", packageName = "$SAMPLE_PACKAGE_PREFIX.alpha")
        val inputSnapshot: ThemeSnapshot = ThemeSnapshot(
            iconShape = IconShape.SQUIRCLE,
            reshapeOldIcons = true,
            iconStyle = IconStyle.ICONS
        )
        val source: IThemePreviewSource = createSource(apps = listOf(inputApp))

        val actualLaunchable = source.previewContent(snapshot = inputSnapshot).launchables.single()

        assertEquals(Icon.ReshapedIcon(icon = inputApp.defaultIcon, shape = IconShape.SQUIRCLE), actualLaunchable.icon)
    }

    @Test
    fun `clips a sample icon to the snapshot shape while Reshape old icons is off`() = runTest {
        val inputApp: App = createApp(name = "Alpha", packageName = "$SAMPLE_PACKAGE_PREFIX.alpha")
        val inputSnapshot: ThemeSnapshot = ThemeSnapshot(
            iconShape = IconShape.CIRCLE,
            reshapeOldIcons = false,
            iconStyle = IconStyle.ICONS
        )
        val source: IThemePreviewSource = createSource(apps = listOf(inputApp))

        val actualLaunchable = source.previewContent(snapshot = inputSnapshot).launchables.single()

        assertEquals(Icon.ShapedIcon(icon = inputApp.defaultIcon, shape = IconShape.CIRCLE), actualLaunchable.icon)
    }

    @Test
    fun `draws sample icons as Accent dots in the resolved Accent colour`() = runTest {
        val inputApp: App = createApp(name = "Alpha", packageName = "$SAMPLE_PACKAGE_PREFIX.alpha")
        val inputSnapshot: ThemeSnapshot = ThemeSnapshot(
            iconStyle = IconStyle.DOTS,
            dotColor = DotColor.ACCENT,
            iconShape = IconShape.CIRCLE,
            reshapeOldIcons = true
        )
        val source: IThemePreviewSource = createSource(apps = listOf(inputApp))

        val actualLaunchable = source.previewContent(
            snapshot = inputSnapshot,
            accentColorArgb = TEST_ACCENT_COLOR.argb
        ).launchables.single()

        assertEquals(
            Icon.DotIcon.AccentDotIcon(icon = inputApp.defaultIcon, accentColorArgb = TEST_ACCENT_COLOR.argb),
            actualLaunchable.icon
        )
    }

    @Test
    fun `draws sample icons as Dominant dots when Dot colour is Dominant`() = runTest {
        val inputApp: App = createApp(name = "Alpha", packageName = "$SAMPLE_PACKAGE_PREFIX.alpha")
        val inputSnapshot: ThemeSnapshot = ThemeSnapshot(iconStyle = IconStyle.DOTS, dotColor = DotColor.DOMINANT)
        val source: IThemePreviewSource = createSource(apps = listOf(inputApp))

        val actualLaunchable = source.previewContent(
            snapshot = inputSnapshot,
            accentColorArgb = TEST_ACCENT_COLOR.argb
        ).launchables.single()

        assertEquals(Icon.DotIcon.DominantDotIcon(icon = inputApp.defaultIcon), actualLaunchable.icon)
    }

    @Test
    fun `uses the snapshot Icon pack for the sample Launchables`() = runTest {
        val inputApp: App = createApp(name = "Alpha", packageName = "$SAMPLE_PACKAGE_PREFIX.alpha")
        val inputPackIcon: Icon = Icon.PackIcon(
            componentName = inputApp.componentName,
            packPackageName = TEST_ICON_PACK_PACKAGE,
            resId = PACK_ICON_RES_ID
        )
        val inputSnapshot: ThemeSnapshot = ThemeSnapshot(
            iconPack = TEST_ICON_PACK_PACKAGE,
            iconShape = IconShape.ROUNDED_SQUARE,
            reshapeOldIcons = false,
            iconStyle = IconStyle.ICONS,
            autoFill = false
        )
        val mockIconRepository: IIconRepository = createIconRepositoryMock(
            inputIcon = Icon.RailIcon(resId = SAMPLE_ICON_RES_ID),
            appIcons = mapOf(inputApp.key to inputPackIcon),
            installedIconPacks = setOf(IconPack.SystemIconPack, createCustomIconPack(packageName = TEST_ICON_PACK_PACKAGE))
        )
        val source: IThemePreviewSource = createSource(apps = listOf(inputApp), iconRepository = mockIconRepository)

        val actualLaunchable = source.previewContent(snapshot = inputSnapshot).launchables.single()

        assertEquals(Icon.ShapedIcon(icon = inputPackIcon, shape = IconShape.ROUNDED_SQUARE), actualLaunchable.icon)
        coVerify(exactly = 1) { mockIconRepository.getAppIcons(packPackageName = TEST_ICON_PACK_PACKAGE, apps = listOf(inputApp)) }
        coVerify(exactly = 0) { mockIconRepository.getAutoFilledAppIcons(any(), any()) }
    }

    @Test
    fun `auto-fills a sample App the Icon pack leaves out while Auto-fill is on`() = runTest {
        val inputCoveredApp: App = createApp(name = "Alpha", packageName = "$SAMPLE_PACKAGE_PREFIX.alpha")
        val inputUncoveredApp: App = createApp(name = "Bravo", packageName = "$SAMPLE_PACKAGE_PREFIX.bravo")
        val inputPackIcon: Icon = Icon.PackIcon(
            componentName = inputCoveredApp.componentName,
            packPackageName = TEST_ICON_PACK_PACKAGE,
            resId = PACK_ICON_RES_ID
        )
        val inputAutoFillIcon: Icon = Icon.PackDrawableIcon(
            packPackageName = TEST_ICON_PACK_PACKAGE,
            drawableName = "bravo"
        )
        val inputSnapshot: ThemeSnapshot = ThemeSnapshot(
            iconPack = TEST_ICON_PACK_PACKAGE,
            reshapeOldIcons = false,
            iconStyle = IconStyle.ICONS,
            autoFill = true
        )
        val mockIconRepository: IIconRepository = createIconRepositoryMock(
            inputIcon = Icon.RailIcon(resId = SAMPLE_ICON_RES_ID),
            appIcons = mapOf(inputCoveredApp.key to inputPackIcon),
            autoFilledIcons = mapOf(inputUncoveredApp.key to inputAutoFillIcon),
            installedIconPacks = setOf(IconPack.SystemIconPack, createCustomIconPack(packageName = TEST_ICON_PACK_PACKAGE))
        )
        val source: IThemePreviewSource =
            createSource(apps = listOf(inputCoveredApp, inputUncoveredApp), iconRepository = mockIconRepository)

        val actualLaunchables = source.previewContent(snapshot = inputSnapshot).launchables

        assertEquals(inputPackIcon, actualLaunchables[0].icon)
        assertEquals(inputAutoFillIcon, actualLaunchables[1].icon)
        coVerify(exactly = 1) {
            mockIconRepository.getAutoFilledAppIcons(
                currentPackPackageName = TEST_ICON_PACK_PACKAGE,
                apps = listOf(inputUncoveredApp)
            )
        }
    }

    @Test
    fun `does not auto-fill sample Apps while the Icon style is Dots`() = runTest {
        val inputApp: App = createApp(name = "Alpha", packageName = "$SAMPLE_PACKAGE_PREFIX.alpha")
        val inputPackIcon: Icon = Icon.PackIcon(inputApp.componentName, TEST_ICON_PACK_PACKAGE, PACK_ICON_RES_ID)
        val inputSnapshot: ThemeSnapshot = ThemeSnapshot(
            iconPack = TEST_ICON_PACK_PACKAGE,
            iconStyle = IconStyle.DOTS,
            autoFill = true
        )
        val mockIconRepository: IIconRepository = createIconRepositoryMock(
            inputIcon = Icon.RailIcon(resId = SAMPLE_ICON_RES_ID),
            appIcons = mapOf(inputApp.key to inputPackIcon),
            installedIconPacks = setOf(IconPack.SystemIconPack, createCustomIconPack(packageName = TEST_ICON_PACK_PACKAGE))
        )
        val source: IThemePreviewSource = createSource(apps = listOf(inputApp), iconRepository = mockIconRepository)

        val actualLaunchable = source.previewContent(snapshot = inputSnapshot).launchables.single()

        assertEquals(Icon.DotIcon.DominantDotIcon(icon = inputPackIcon), actualLaunchable.icon)
        coVerify(exactly = 0) { mockIconRepository.getAutoFilledAppIcons(any(), any()) }
    }

    @Test
    fun `does not auto-fill sample Apps while Auto-fill is off`() = runTest {
        val inputCoveredApp: App = createApp(name = "Alpha", packageName = "$SAMPLE_PACKAGE_PREFIX.alpha")
        val inputUncoveredApp: App = createApp(name = "Bravo", packageName = "$SAMPLE_PACKAGE_PREFIX.bravo")
        val inputSnapshot: ThemeSnapshot = ThemeSnapshot(
            iconPack = TEST_ICON_PACK_PACKAGE,
            iconStyle = IconStyle.ICONS,
            autoFill = false
        )
        val mockIconRepository: IIconRepository = createIconRepositoryMock(
            inputIcon = Icon.RailIcon(resId = SAMPLE_ICON_RES_ID),
            appIcons = mapOf(inputCoveredApp.key to Icon.PackIcon(inputCoveredApp.componentName, TEST_ICON_PACK_PACKAGE, PACK_ICON_RES_ID)),
            installedIconPacks = setOf(IconPack.SystemIconPack, createCustomIconPack(packageName = TEST_ICON_PACK_PACKAGE))
        )
        val source: IThemePreviewSource =
            createSource(apps = listOf(inputCoveredApp, inputUncoveredApp), iconRepository = mockIconRepository)

        val actualLaunchables = source.previewContent(snapshot = inputSnapshot).launchables

        assertEquals(
            Icon.ReshapedIcon(icon = inputUncoveredApp.defaultIcon, shape = IconShape.SYSTEM_DEFAULT),
            actualLaunchables[1].icon
        )
        coVerify(exactly = 0) { mockIconRepository.getAutoFilledAppIcons(any(), any()) }
    }

    @Test
    fun `resolves the snapshot Header layout and Appearance settings`() = runTest {
        val inputSnapshot: ThemeSnapshot = ThemeSnapshot(
            themeMode = ThemeMode.LIGHT,
            textColor = TextColor.BLACK,
            clockStyle = ClockStyle.WEEKDAY,
            alignment = HeaderAlignment.END,
            headerSize = HeaderSize.LARGE,
            clockVisible = false,
            dateVisible = true
        )
        val source: IThemePreviewSource = createSource()

        val actualSnapshot: ThemeSnapshot = source.previewContent(snapshot = inputSnapshot).snapshot

        val actualHeader = actualSnapshot.toHeaderSettings()

        assertEquals(ThemeMode.LIGHT, actualSnapshot.themeMode)
        assertEquals(TextColor.BLACK, actualSnapshot.textColor)
        assertEquals(ClockStyle.WEEKDAY, actualHeader.clockStyle)
        assertEquals(HeaderAlignment.END, actualHeader.alignment)
        assertEquals(HeaderSize.LARGE, actualHeader.size)
        assertEquals(false, actualHeader.clockVisible)
        assertEquals(true, actualHeader.dateVisible)
    }

    @Test
    fun `waits for the Apps to load before showing a preview`() = runTest {
        val inputAppState: MutableStateFlow<List<App>?> = MutableStateFlow(null)
        val inputApp: App = createApp(name = "Alpha", packageName = "$SAMPLE_PACKAGE_PREFIX.alpha")
        val source: IThemePreviewSource = IThemePreviewSourceImpl(
            appRepository = createAppRepositoryMock(inputAppState = inputAppState),
            iconRepository = createIconRepositoryMock(inputIcon = Icon.RailIcon(resId = SAMPLE_ICON_RES_ID)),
            importedFontStore = createImportedFontStoreMock()
        )

        source.preview(snapshot = ThemeSnapshot(), accentColorArgb = 0).test {
            expectNoEvents()
            inputAppState.value = listOf(inputApp)
            assertEquals(listOf("Alpha"), awaitItem().launchables.map { launchable -> launchable.name })
            cancelAndIgnoreRemainingEvents()
        }
    }

    @Test
    fun `updates the preview when installed Icon packs, Imported fonts or Apps change`() = runTest {
        val inputApp: App = createApp(name = "Alpha", packageName = "$SAMPLE_PACKAGE_PREFIX.alpha")
        val inputOtherApp: App = createApp(name = "Bravo", packageName = "$SAMPLE_PACKAGE_PREFIX.bravo")
        val inputAppState: MutableStateFlow<List<App>?> = MutableStateFlow(listOf(inputApp))
        val inputInstalledPacks: MutableStateFlow<Set<IconPack>> = MutableStateFlow(setOf(IconPack.SystemIconPack))
        val inputImportedFonts: MutableStateFlow<List<ImportedFont>?> = MutableStateFlow(emptyList())
        var inputInstalledIconPacks: Set<IconPack> = setOf(IconPack.SystemIconPack)
        var inputFontFile: File? = null
        val mockIconRepository: IIconRepository = createIconRepositoryMock(
            inputIcon = Icon.RailIcon(resId = SAMPLE_ICON_RES_ID),
            iconPacks = inputInstalledPacks
        )
        coEvery { mockIconRepository.getInstalledIconPacks() } answers { inputInstalledIconPacks }
        val mockImportedFontStore: IImportedFontStore = createImportedFontStoreMock(storedFonts = inputImportedFonts)
        coEvery { mockImportedFontStore.fontFile(any()) } answers { inputFontFile }
        val source: IThemePreviewSource = IThemePreviewSourceImpl(
            appRepository = createAppRepositoryMock(inputAppState = inputAppState),
            iconRepository = mockIconRepository,
            importedFontStore = mockImportedFontStore
        )
        val inputSnapshot: ThemeSnapshot = ThemeSnapshot(
            iconPack = TEST_ICON_PACK_PACKAGE,
            fontId = TEST_IMPORTED_FONT_ID
        )

        source.preview(snapshot = inputSnapshot, accentColorArgb = 0).test {
            val initialPreview: ThemePreviewContent = awaitItem()
            assertNull(initialPreview.snapshot.iconPack)
            assertEquals(FontId.SYSTEM, initialPreview.snapshot.fontId)
            assertEquals(listOf("Alpha"), initialPreview.launchables.map { launchable -> launchable.name })

            inputInstalledIconPacks = setOf(IconPack.SystemIconPack, createCustomIconPack(packageName = TEST_ICON_PACK_PACKAGE))
            inputInstalledPacks.value = inputInstalledIconPacks
            val packPreview: ThemePreviewContent = awaitItem()
            assertEquals(TEST_ICON_PACK_PACKAGE, packPreview.snapshot.iconPack)

            inputFontFile = createTestFontFile(
                directory = RuntimeEnvironment.getApplication().cacheDir,
                fileName = TEST_IMPORTED_FONT_ID.value
            )
            inputImportedFonts.value = listOf(TEST_IMPORTED_FONT)
            val fontPreview: ThemePreviewContent = awaitItem()
            assertEquals(TEST_IMPORTED_FONT_ID, fontPreview.snapshot.fontId)

            inputAppState.value = listOf(inputOtherApp)
            val appsPreview: ThemePreviewContent = awaitItem()
            assertEquals(listOf("Bravo"), appsPreview.launchables.map { launchable -> launchable.name })
            cancelAndIgnoreRemainingEvents()
        }
    }

    private suspend fun IThemePreviewSource.previewContent(
        snapshot: ThemeSnapshot,
        accentColorArgb: Int = 0,
        previewFontFiles: Map<FontId, File> = emptyMap()
    ): ThemePreviewContent {
        var content: ThemePreviewContent? = null
        preview(snapshot = snapshot, accentColorArgb = accentColorArgb, previewFontFiles = previewFontFiles).test {
            content = awaitItem()
            cancelAndIgnoreRemainingEvents()
        }
        return requireNotNull(content)
    }

    private fun createSource(
        apps: List<App> = emptyList(),
        iconRepository: IIconRepository = createIconRepositoryMock(inputIcon = Icon.RailIcon(resId = SAMPLE_ICON_RES_ID)),
        importedFontStore: IImportedFontStore = createImportedFontStoreMock()
    ): IThemePreviewSource = IThemePreviewSourceImpl(
        appRepository = createAppRepositoryMock(inputApps = apps),
        iconRepository = iconRepository,
        importedFontStore = importedFontStore
    )
}
