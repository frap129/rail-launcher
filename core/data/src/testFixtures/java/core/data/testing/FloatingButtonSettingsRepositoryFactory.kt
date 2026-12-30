package core.data.testing

import core.data.launchables.ILaunchableRepository
import core.data.prefs.IFloatingButtonSettingsRepository
import core.data.prefs.IFloatingButtonSettingsRepositoryImpl
import core.data.room.dao.FloatingButtonSettingsDao
import core.data.room.dao.ShortcutPlaceholderMarkDao
import core.data.shortcuts.IFloatingButtonShortcutPinSourceImpl
import core.data.shortcuts.IShortcutPinCoordinator
import core.data.shortcuts.IShortcutPinSource
import core.data.shortcuts.IShortcutSource
import kotlinx.coroutines.CoroutineScope

/**
 * The production Floating button settings repository over [floatingButtonSettingsDao], with its
 * Shortcut pin coordinator over the Floating button pin source plus [extraPinSources].
 */
fun createFloatingButtonSettingsRepository(
    floatingButtonSettingsDao: FloatingButtonSettingsDao,
    shortcutPlaceholderMarkDao: ShortcutPlaceholderMarkDao,
    launchableRepository: ILaunchableRepository,
    shortcutSource: IShortcutSource,
    scope: CoroutineScope,
    extraPinSources: List<IShortcutPinSource> = emptyList()
): IFloatingButtonSettingsRepository {
    val pinSources: List<IShortcutPinSource> =
        listOf(IFloatingButtonShortcutPinSourceImpl(floatingButtonSettingsDao = floatingButtonSettingsDao)) + extraPinSources
    val shortcutPinCoordinator: IShortcutPinCoordinator = createShortcutPinCoordinator(
        launchableRepository = launchableRepository,
        privateSpaceStatus = createPrivateSpaceStatusMock(),
        scope = scope,
        shortcutSource = shortcutSource,
        pinSources = pinSources
    )
    return IFloatingButtonSettingsRepositoryImpl(
        floatingButtonSettingsDao = floatingButtonSettingsDao,
        shortcutPinCoordinator = shortcutPinCoordinator,
        shortcutPlaceholderMarkDao = shortcutPlaceholderMarkDao
    )
}
