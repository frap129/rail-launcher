package core.data.testing

import android.net.Uri
import core.data.backup.BackupArchive

/** The content URI of the Backup file tests hand to Rail. */
val TEST_BACKUP_URI: Uri = Uri.parse("content://rail.test/backup${BackupArchive.FILE_EXTENSION}")
