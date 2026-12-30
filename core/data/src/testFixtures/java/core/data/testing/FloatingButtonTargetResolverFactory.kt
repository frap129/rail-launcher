package core.data.testing

import core.data.launchables.ILaunchableRepository
import core.data.prefs.IFloatingButtonTargetResolver
import core.data.prefs.IFloatingButtonTargetResolverImpl
import core.data.prefs.IPreferencesRepository
import core.data.room.dao.ShortcutPlaceholderMarkDao
import core.data.shortcuts.IShortcutSource

/** The production Floating button target resolver over [launchableRepository] and [shortcutSource]. */
fun createFloatingButtonTargetResolver(
    launchableRepository: ILaunchableRepository,
    shortcutSource: IShortcutSource = createShortcutSourceMock(),
    shortcutPlaceholderMarkDao: ShortcutPlaceholderMarkDao = createShortcutPlaceholderMarkDaoMock(),
    preferencesRepository: IPreferencesRepository = createPlainIconAppearancePreferencesRepositoryMock()
): IFloatingButtonTargetResolver = IFloatingButtonTargetResolverImpl(
    launchableRepository = launchableRepository,
    storedKeyClassifier = createStoredKeyClassifier(
        launchableRepository = launchableRepository,
        shortcutSource = shortcutSource,
        shortcutPlaceholderMarkDao = shortcutPlaceholderMarkDao,
        preferencesRepository = preferencesRepository
    )
)
