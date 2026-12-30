package core.data.shortcuts

import core.data.apps.model.AppProfile
import core.data.prefs.FloatingButtonSettings
import core.data.prefs.storedShortcutKeys
import core.data.room.dao.FloatingButtonSettingsDao

/** Reads the Floating button's stored actions through [floatingButtonSettingsDao]. */
class IFloatingButtonShortcutPinSourceImpl(private val floatingButtonSettingsDao: FloatingButtonSettingsDao) :
    IFloatingButtonShortcutPinSource {
    override suspend fun pinSets(): Map<AppProfile, Set<String>> {
        val row: FloatingButtonSettings? = floatingButtonSettingsDao.getRow()
        return row?.storedShortcutKeys().orEmpty().toShortcutPinSets()
    }
}
