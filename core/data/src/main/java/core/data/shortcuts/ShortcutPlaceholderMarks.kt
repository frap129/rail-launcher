package core.data.shortcuts

import core.data.prefs.storedShortcutKeys
import core.data.room.dao.FloatingButtonSettingsDao
import core.data.room.dao.PopupDao
import core.data.room.dao.ShortcutPlaceholderMarkDao
import core.data.room.dao.StandaloneShortcutDao

/** Marks every stored Shortcut key, whether a Standalone shortcut, a Shortcut item or a Floating button action. */
suspend fun ShortcutPlaceholderMarkDao.markAllStoredShortcuts(
    standaloneShortcutDao: StandaloneShortcutDao,
    popupDao: PopupDao,
    floatingButtonSettingsDao: FloatingButtonSettingsDao
) {
    val standaloneKeys: List<String> = standaloneShortcutDao.getAll().map { record -> record.key }
    val popupShortcutKeys: List<String> = popupDao.getAllItems()
        .map { record -> record.itemKey }
        .filter(ShortcutKey::hasPrefix)
    val floatingButtonShortcutKeys: List<String> = floatingButtonSettingsDao.getRow()?.storedShortcutKeys().orEmpty().toList()
    insertAll((standaloneKeys + popupShortcutKeys + floatingButtonShortcutKeys).distinct().map(::ShortcutPlaceholderMark))
}
