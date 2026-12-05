package core.data.testing

import core.data.prefs.IPreferencesRepository
import core.data.profiles.IProfileSource
import core.data.room.dao.FavoriteDao
import core.data.room.dao.HeaderSettingsDao
import core.data.room.dao.RestoredShortcutDao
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
    restoredShortcutDao: RestoredShortcutDao = createRestoredShortcutDaoMock()
): IStandaloneShortcutSource = IStandaloneShortcutSourceImpl(
    standaloneShortcutDao = standaloneShortcutDao,
    restoredShortcutDao = restoredShortcutDao,
    shortcutSource = shortcutSource,
    profileSource = profileSource
)

/** The production Standalone shortcut repository over [standaloneShortcutDao], [favoriteDao] and [headerSettingsDao]. */
fun createStandaloneShortcutRepository(
    standaloneShortcutDao: StandaloneShortcutDao,
    favoriteDao: FavoriteDao,
    headerSettingsDao: HeaderSettingsDao,
    preferencesRepository: IPreferencesRepository,
    shortcutSource: IShortcutSource,
    shortcutPinCoordinator: IShortcutPinCoordinator,
    scope: CoroutineScope,
    restoredShortcutDao: RestoredShortcutDao = createRestoredShortcutDaoMock(),
    profileSource: IProfileSource = createProfileSourceMock()
): IStandaloneShortcutRepository = IStandaloneShortcutRepositoryImpl(
    source = createStandaloneShortcutSource(
        standaloneShortcutDao = standaloneShortcutDao,
        shortcutSource = shortcutSource,
        profileSource = profileSource,
        restoredShortcutDao = restoredShortcutDao
    ),
    standaloneShortcutDao = standaloneShortcutDao,
    restoredShortcutDao = restoredShortcutDao,
    favoriteDao = favoriteDao,
    headerSettingsDao = headerSettingsDao,
    preferencesRepository = preferencesRepository,
    shortcutSource = shortcutSource,
    profileSource = profileSource,
    shortcutPinCoordinator = shortcutPinCoordinator,
    scope = scope
)
