package core.data.prefs

import core.data.apps.model.AppProfile
import core.data.room.dao.FloatingButtonSettingsDao
import core.data.room.dao.ShortcutPlaceholderMarkDao
import core.data.shortcuts.IShortcutPinCoordinator
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.withContext

class IFloatingButtonSettingsRepositoryImpl(
    private val floatingButtonSettingsDao: FloatingButtonSettingsDao,
    private val shortcutPinCoordinator: IShortcutPinCoordinator,
    private val shortcutPlaceholderMarkDao: ShortcutPlaceholderMarkDao
) : IFloatingButtonSettingsRepository {
    override val settings: Flow<FloatingButtonSettings> = floatingButtonSettingsDao.observe().distinctUntilChanged()

    override suspend fun setEnabled(enabled: Boolean) {
        floatingButtonSettingsDao.updateIfChanged { settings -> settings.copy(enabled = enabled) }
    }

    override suspend fun setTapAction(action: TapAction) {
        updateTapAction { settings -> settings.copy(tapAction = action) }
    }

    override suspend fun clearTapTargets(keys: Set<String>) {
        updateTapAction { settings -> settings.withoutTapTargets(keys = keys) }
    }

    /**
     * Reads the stored action, applies [transform], writes the result and clears the replaced
     * Shortcut's Restore placeholder mark in one transaction, then reapplies pins for the
     * Profiles of the old and new actions. Runs uncancellable, so a committed change always
     * reapplies its pins.
     */
    private suspend fun updateTapAction(transform: (FloatingButtonSettings) -> FloatingButtonSettings) {
        withContext(NonCancellable) {
            val affectedProfiles: Set<AppProfile> = floatingButtonSettingsDao.inTransaction {
                val currentSettings: FloatingButtonSettings = floatingButtonSettingsDao.getRow() ?: FloatingButtonSettings()
                val updatedSettings: FloatingButtonSettings = transform(currentSettings)
                if (updatedSettings == currentSettings) {
                    return@inTransaction emptySet()
                }
                floatingButtonSettingsDao.upsert(row = updatedSettings)
                val removedShortcutKey: String? = currentSettings.tapAction.shortcutKey?.format()?.takeIf { key ->
                    key != updatedSettings.tapAction.shortcutKey?.format()
                }
                if (removedShortcutKey != null) {
                    shortcutPlaceholderMarkDao.clearMarksWithoutStoredShortcuts(keys = listOf(removedShortcutKey))
                }
                findShortcutProfiles(currentSettings.tapAction) + findShortcutProfiles(updatedSettings.tapAction)
            }
            shortcutPinCoordinator.reapplyPins(affectedProfiles = affectedProfiles)
        }
    }

    private fun findShortcutProfiles(action: TapAction?): Set<AppProfile> = action.shortcutKey?.let { key ->
        setOf(key.toAppProfile())
    }.orEmpty()
}
