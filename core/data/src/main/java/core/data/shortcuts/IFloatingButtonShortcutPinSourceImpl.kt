package core.data.shortcuts

import core.data.apps.model.AppProfile
import core.data.prefs.shortcutKey
import core.data.room.dao.FloatingButtonSettingsDao

/** Reads the Floating button's stored Tap action through [floatingButtonSettingsDao]. */
class IFloatingButtonShortcutPinSourceImpl(private val floatingButtonSettingsDao: FloatingButtonSettingsDao) :
    IFloatingButtonShortcutPinSource {
    override suspend fun pinSets(): Map<AppProfile, Set<String>> =
        listOfNotNull(floatingButtonSettingsDao.getRow()?.tapAction?.shortcutKey?.format()).toShortcutPinSets()
}
