package core.data.testing

import core.data.apps.model.App
import core.data.icons.IIconRepository
import core.data.icons.model.CustomIcon
import core.data.icons.model.Icon
import core.data.icons.model.IconPack
import core.data.icons.model.IconPackCategory
import io.mockk.coEvery
import io.mockk.every
import io.mockk.mockk
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flowOf

/**
 * A MockK [IIconRepository] answering [inputIcon] for every icon request, finding available
 * only the requested Custom icons among [availableCustomIcons], and reporting [installedIconPacks]
 * for the installed Icon packs.
 */
fun createIconRepositoryMock(
    inputIcon: Icon,
    availableCustomIcons: Set<CustomIcon> = emptySet(),
    iconPacks: Flow<Set<IconPack>> = flowOf(setOf(IconPack.SystemIconPack)),
    packCategories: List<IconPackCategory> = emptyList(),
    suggestedIcons: Flow<List<Icon>> = flowOf(emptyList()),
    appIcons: Map<String, Icon>? = null,
    autoFilledIcons: Map<String, Icon> = emptyMap(),
    installedIconPacks: Set<IconPack> = setOf(IconPack.SystemIconPack)
): IIconRepository {
    val mockIconRepository: IIconRepository = mockk()
    every { mockIconRepository.iconPacks } returns iconPacks
    coEvery { mockIconRepository.getInstalledIconPacks() } returns installedIconPacks
    coEvery { mockIconRepository.getIcon(any(), any(), any()) } returns inputIcon
    coEvery { mockIconRepository.getAppIcons(any(), any()) } answers {
        val requestedApps: List<App> = secondArg()
        appIcons?.let { icons -> iconsForApps(apps = requestedApps, iconsByKey = icons) }
            ?: requestedApps.associate { app -> app.key to inputIcon }
    }
    coEvery { mockIconRepository.getAutoFilledAppIcons(any(), any()) } answers {
        iconsForApps(apps = secondArg(), iconsByKey = autoFilledIcons)
    }
    coEvery { mockIconRepository.getAvailableCustomIcons(any()) } answers { firstArg<Set<CustomIcon>>() intersect availableCustomIcons }
    coEvery { mockIconRepository.getPackCategories(any()) } returns packCategories
    every { mockIconRepository.getSuggestedIcons(any()) } returns suggestedIcons
    return mockIconRepository
}

/** The icons in [iconsByKey] for [apps], keyed by App key. */
private fun iconsForApps(apps: List<App>, iconsByKey: Map<String, Icon>): Map<String, Icon> =
    apps.mapNotNull { app -> iconsByKey[app.key]?.let { icon -> app.key to icon } }.toMap()
