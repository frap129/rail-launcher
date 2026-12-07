package core.data.shortcuts

import core.data.room.dao.PopupDao
import core.data.room.dao.ShortcutPlaceholderMarkDao
import core.data.room.dao.StandaloneShortcutDao

/** Marks every stored Shortcut key, whether a Standalone shortcut or a Shortcut item. */
suspend fun ShortcutPlaceholderMarkDao.markAllStoredShortcuts(standaloneShortcutDao: StandaloneShortcutDao, popupDao: PopupDao) {
    val standaloneKeys: List<String> = standaloneShortcutDao.getAll().map { record -> record.key }
    val popupShortcutKeys: List<String> = popupDao.getAllItems()
        .map { record -> record.itemKey }
        .filter(ShortcutKey::hasPrefix)
    insertAll((standaloneKeys + popupShortcutKeys).distinct().map(::ShortcutPlaceholderMark))
}
