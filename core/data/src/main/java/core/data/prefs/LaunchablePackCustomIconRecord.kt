package core.data.prefs

import androidx.room.ColumnInfo
import androidx.room.Entity
import core.data.icons.model.CustomIcon

/**
 * A Launchable's Custom icon chosen from an Icon pack under the Icon pack [iconPack] that was
 * active when it was chosen, or under the System pack when the System pack was active. A Launchable
 * keeps one such row per Icon pack, so switching packs away and back restores each pack's choice;
 * a gallery Custom icon is not a pack choice and stays on its Launchable customization instead.
 */
@Entity(
    tableName = LaunchablePackCustomIconRecord.TABLE_NAME,
    primaryKeys = [LaunchablePackCustomIconRecord.COLUMN_KEY, LaunchablePackCustomIconRecord.COLUMN_ICON_PACK]
)
data class LaunchablePackCustomIconRecord(
    @ColumnInfo(name = COLUMN_KEY) val key: String,
    @ColumnInfo(name = COLUMN_ICON_PACK) val iconPack: String,
    val icon: CustomIcon
) {
    companion object {
        const val TABLE_NAME: String = "launchable_pack_custom_icons"
        const val COLUMN_KEY: String = "key"
        const val COLUMN_ICON_PACK: String = "icon_pack"
    }
}
