package core.data.themes

import core.data.appearance.FontId
import core.data.apps.HomeApps
import core.data.apps.IAppRepository
import core.data.apps.model.App
import core.data.folders.Folder
import core.data.fonts.IImportedFontStore
import core.data.icons.IIconRepository
import core.data.icons.model.IconAppearance
import core.data.icons.model.shapedFor
import core.data.launchables.AppPackIcons
import core.data.launchables.launchableNameOrder
import core.data.launchables.model.Launchable
import core.data.launchables.model.LaunchableAppearance
import core.data.launchables.railSettingsLaunchable
import core.data.launchables.readAppPackIcons
import core.data.launchables.resolveAppIcon
import java.io.File
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.mapLatest

/** The sample Apps a Theme preview shows in place of live Favorites. */
internal const val THEME_PREVIEW_SAMPLE_APP_COUNT: Int = 4

/** Builds Theme previews from the installed Apps, Icon packs and Imported fonts, never live Favorites or settings. */
@OptIn(ExperimentalCoroutinesApi::class)
class IThemePreviewSourceImpl(
    private val appRepository: IAppRepository,
    private val iconRepository: IIconRepository,
    private val importedFontStore: IImportedFontStore
) : IThemePreviewSource {
    override fun preview(snapshot: ThemeSnapshot, accentColorArgb: Int, previewFontFiles: Map<FontId, File>): Flow<ThemePreviewContent> =
        combine(
            appRepository.homeApps.filterNotNull().map { homeApps: HomeApps -> homeApps.apps },
            themeLookChanges()
        ) { apps: List<App>, _: Unit -> apps }
            .mapLatest { apps: List<App> ->
                val resolvedSnapshot: ThemeSnapshot = resolveThemeSnapshot(
                    snapshot = snapshot,
                    iconRepository = iconRepository,
                    importedFontStore = importedFontStore,
                    additionalImportedFontIds = previewFontFiles.keys
                )
                ThemePreviewContent(
                    snapshot = resolvedSnapshot,
                    launchables = iconRepository.themePreviewLaunchables(
                        apps = apps,
                        snapshot = resolvedSnapshot,
                        accentColorArgb = accentColorArgb
                    )
                )
            }

    /** Emits once both look sources have a value and on every Icon pack or Imported font change. */
    private fun themeLookChanges(): Flow<Unit> = combine(
        iconRepository.iconPacks,
        importedFontStore.importedFonts
    ) { _, _ -> }
}

/**
 * The sample Launchables a Theme preview shows: up to [THEME_PREVIEW_SAMPLE_APP_COUNT] installed
 * personal Apps by name, or built-in sample Launchables when none are eligible, resolved in
 * [snapshot]'s icon settings with [accentColorArgb] the resolved Accent colour.
 */
internal suspend fun IIconRepository.themePreviewLaunchables(
    apps: List<App>,
    snapshot: ThemeSnapshot,
    accentColorArgb: Int
): List<Launchable> {
    val sampleApps: List<App> = apps
        .filter { app -> app.kind.isPersonal && app.isPackageRepresentative && !app.isSuspended }
        .sortedWith(launchableNameOrder)
        .take(THEME_PREVIEW_SAMPLE_APP_COUNT)
    val iconAppearance: IconAppearance = snapshot.iconAppearance(accentColorArgb = accentColorArgb)
    if (sampleApps.isEmpty()) {
        return themePreviewFallbackLaunchables(iconAppearance = iconAppearance)
    }
    val appPackIcons: AppPackIcons = readAppPackIcons(
        apps = sampleApps,
        iconPack = snapshot.iconPack,
        autoFill = snapshot.autoFill,
        iconStyle = snapshot.iconStyle
    )
    return sampleApps.map { app ->
        app.copy(
            name = app.defaultName,
            icon = app.resolveAppIcon(
                customIcon = null,
                packIcons = appPackIcons.packIcons,
                autoFilledIcons = appPackIcons.autoFilledIcons,
                iconAppearance = iconAppearance
            )
        )
    }
}

private fun themePreviewFallbackLaunchables(iconAppearance: IconAppearance): List<Launchable> =
    themePreviewFallbackSamples().map { launchable: Launchable ->
        launchable.withCustomization(
            LaunchableAppearance(
                name = launchable.name,
                icon = launchable.defaultIcon.shapedFor(iconAppearance = iconAppearance)
            )
        )
    }

private fun themePreviewFallbackSamples(): List<Launchable> = buildList {
    add(railSettingsLaunchable())
    for (index in 0 until THEME_PREVIEW_SAMPLE_APP_COUNT - 1) {
        add(Folder(folderId = index.toLong()))
    }
}
