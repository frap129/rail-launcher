package core.data.testing

import core.data.prefs.IPreferencesRepository
import core.data.profiles.IProfileSource
import core.data.room.dao.FavoriteDao
import core.data.room.dao.FloatingButtonSettingsDao
import core.data.room.dao.HeaderSettingsDao
import core.data.room.dao.ShortcutPlaceholderMarkDao
import core.data.room.dao.StandaloneShortcutDao
import core.data.shortcuts.IShortcutPinCoordinator
import core.data.shortcuts.IShortcutSource
import core.data.shortcuts.IStandaloneShortcutRepository
import core.data.shortcuts.IStandaloneShortcutRepositoryImpl
import core.data.shortcuts.IStandaloneShortcutSource
import core.data.shortcuts.IStandaloneShortcutSourceImpl
import kotlinx.coroutines.CoroutineScope

/** The production Standalone shortcut source over [standaloneShortcutDao] and [shortcutSource]. */
fun createStandaloneShortcutSource(
    standaloneShortcutDao: StandaloneShortcutDao,
    shortcutSource: IShortcutSource,
    profileSource: IProfileSource = createProfileSourceMock(),
    shortcutPlaceholderMarkDao: ShortcutPlaceholderMarkDao = createShortcutPlaceholderMarkDaoMock()
): IStandaloneShortcutSource = IStandaloneShortcutSourceImpl(
    standaloneShortcutDao = standaloneShortcutDao,
    shortcutPlaceholderMarkDao = shortcutPlaceholderMarkDao,
    shortcutSource = shortcutSource,
    profileSource = profileSource
)

/** The production Standalone shortcut repository over [standaloneShortcutDao], [favoriteDao] and [headerSettingsDao]. */
fun createStandaloneShortcutRepository(
    standaloneShortcutDao: StandaloneShortcutDao,
    favoriteDao: FavoriteDao,
    headerSettingsDao: HeaderSettingsDao,
    floatingButtonSettingsDao: FloatingButtonSettingsDao,
    preferencesRepository: IPreferencesRepository,
    shortcutSource: IShortcutSource,
    shortcutPinCoordinator: IShortcutPinCoordinator,
    scope: CoroutineScope,
    shortcutPlaceholderMarkDao: ShortcutPlaceholderMarkDao = createShortcutPlaceholderMarkDaoMock(),
    profileSource: IProfileSource = createProfileSourceMock()
): IStandaloneShortcutRepository = IStandaloneShortcutRepositoryImpl(
    source = createStandaloneShortcutSource(
        standaloneShortcutDao = standaloneShortcutDao,
        shortcutSource = shortcutSource,
        profileSource = profileSource,
        shortcutPlaceholderMarkDao = shortcutPlaceholderMarkDao
    ),
    standaloneShortcutDao = standaloneShortcutDao,
    shortcutPlaceholderMarkDao = shortcutPlaceholderMarkDao,
    favoriteDao = favoriteDao,
    headerSettingsDao = headerSettingsDao,
    floatingButtonSettingsDao = floatingButtonSettingsDao,
    preferencesRepository = preferencesRepository,
    shortcutSource = shortcutSource,
    profileSource = profileSource,
    shortcutPinCoordinator = shortcutPinCoordinator,
    scope = scope
)
