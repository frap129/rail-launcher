package core.data.backup

import core.data.fonts.FONT_DIRECTORY
import core.data.icons.ICON_IMAGES_DIRECTORY
import core.data.room.AppDatabase

/** Where a Backup file stores its parts. */
internal object BackupArchive {
    const val MANIFEST_ENTRY: String = "manifest.json"
    const val DATABASE_ENTRY: String = "database/${AppDatabase.DATABASE_NAME}"
    const val ICONS_ENTRY_PREFIX: String = "$ICON_IMAGES_DIRECTORY/"
    const val FONTS_ENTRY_PREFIX: String = "$FONT_DIRECTORY/"
}
