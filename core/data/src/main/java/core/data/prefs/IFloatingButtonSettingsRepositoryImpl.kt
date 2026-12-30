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

    override suspend fun setAction(slot: FloatingButtonActionSlot, action: TapAction) {
        updateSettings { settings -> settings.withAction(slot = slot, action = action) }
    }

    override suspend fun clearActionTargets(keys: Set<String>) {
        updateSettings { settings -> settings.withoutActionTargets(keys = keys) }
    }

    override suspend fun setCorner(corner: FloatingButtonCorner) {
        floatingButtonSettingsDao.updateIfChanged { settings -> settings.copy(corner = corner) }
    }

    override suspend fun setVerticalOffset(offsetDp: Int) {
        floatingButtonSettingsDao.updateIfChanged { settings -> settings.copy(verticalOffsetDp = offsetDp) }
    }

    /**
     * Reads the stored actions, applies [transform], writes the result and clears the replaced
     * Shortcuts' Restore placeholder marks in one transaction, then reapplies pins for the
     * Profiles of the old and new actions. Runs uncancellable, so a committed change always
     * reapplies its pins.
     */
    private suspend fun updateSettings(transform: (FloatingButtonSettings) -> FloatingButtonSettings) {
        withContext(NonCancellable) {
            val affectedProfiles: Set<AppProfile> = floatingButtonSettingsDao.inTransaction {
                val currentSettings: FloatingButtonSettings = floatingButtonSettingsDao.getRow() ?: FloatingButtonSettings()
                val updatedSettings: FloatingButtonSettings = transform(currentSettings)
                if (updatedSettings == currentSettings) {
                    return@inTransaction emptySet()
                }
                floatingButtonSettingsDao.upsert(row = updatedSettings)
                val removedShortcutKeys: Set<String> = currentSettings.storedShortcutKeys() - updatedSettings.storedShortcutKeys()
                if (removedShortcutKeys.isNotEmpty()) {
                    shortcutPlaceholderMarkDao.clearMarksWithoutStoredShortcuts(keys = removedShortcutKeys.toList())
                }
                currentSettings.shortcutProfiles() + updatedSettings.shortcutProfiles()
            }
            shortcutPinCoordinator.reapplyPins(affectedProfiles = affectedProfiles)
        }
    }

    private fun FloatingButtonSettings.shortcutProfiles(): Set<AppProfile> = storedActions().mapNotNullTo(mutableSetOf()) { action ->
        action.shortcutKey?.toAppProfile()
    }
}
