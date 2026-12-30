package core.data.shortcuts

import core.data.prefs.shortcutKey
import core.data.room.dao.FloatingButtonSettingsDao
import core.data.room.dao.PopupDao
import core.data.room.dao.ShortcutPlaceholderMarkDao
import core.data.room.dao.StandaloneShortcutDao

/** Marks every stored Shortcut key, whether a Standalone shortcut, a Shortcut item or a Floating button Tap action. */
suspend fun ShortcutPlaceholderMarkDao.markAllStoredShortcuts(
    standaloneShortcutDao: StandaloneShortcutDao,
    popupDao: PopupDao,
    floatingButtonSettingsDao: FloatingButtonSettingsDao
) {
    val standaloneKeys: List<String> = standaloneShortcutDao.getAll().map { record -> record.key }
    val popupShortcutKeys: List<String> = popupDao.getAllItems()
        .map { record -> record.itemKey }
        .filter(ShortcutKey::hasPrefix)
    val floatingButtonShortcutKey: String? = floatingButtonSettingsDao.getRow()?.tapAction?.shortcutKey?.format()
    insertAll((standaloneKeys + popupShortcutKeys + listOfNotNull(floatingButtonShortcutKey)).distinct().map(::ShortcutPlaceholderMark))
}
