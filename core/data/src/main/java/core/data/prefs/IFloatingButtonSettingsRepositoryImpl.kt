package core.data.prefs

import core.data.room.dao.FloatingButtonSettingsDao
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.distinctUntilChanged

class IFloatingButtonSettingsRepositoryImpl(private val floatingButtonSettingsDao: FloatingButtonSettingsDao) :
    IFloatingButtonSettingsRepository {
    override val settings: Flow<FloatingButtonSettings> = floatingButtonSettingsDao.observe().distinctUntilChanged()

    override suspend fun setEnabled(enabled: Boolean) {
        floatingButtonSettingsDao.updateIfChanged { settings -> settings.copy(enabled = enabled) }
    }

    override suspend fun setTapAction(action: TapAction) {
        floatingButtonSettingsDao.updateIfChanged { settings -> settings.copy(tapAction = action) }
    }
}
