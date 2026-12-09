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
 * A MockK [IIconRepository] answering [inputIcon] for every icon request, and finding available
 * only the requested Custom icons among [availableCustomIcons].
 */
fun createIconRepositoryMock(
    inputIcon: Icon,
    availableCustomIcons: Set<CustomIcon> = emptySet(),
    iconPacks: Flow<Set<IconPack>> = flowOf(setOf(IconPack.SystemIconPack)),
    packCategories: List<IconPackCategory> = emptyList(),
    suggestedIcons: Flow<List<Icon>> = flowOf(emptyList())
): IIconRepository {
    val mockIconRepository: IIconRepository = mockk()
    every { mockIconRepository.iconPacks } returns iconPacks
    coEvery { mockIconRepository.getIcon(any(), any(), any()) } returns inputIcon
    coEvery { mockIconRepository.getAppIcons(any(), any()) } answers {
        secondArg<List<App>>().associate { app -> app.key to inputIcon }
    }
    coEvery { mockIconRepository.getAvailableCustomIcons(any()) } answers { firstArg<Set<CustomIcon>>() intersect availableCustomIcons }
    coEvery { mockIconRepository.getPackCategories(any()) } returns packCategories
    every { mockIconRepository.getSuggestedIcons(any()) } returns suggestedIcons
    return mockIconRepository
}
