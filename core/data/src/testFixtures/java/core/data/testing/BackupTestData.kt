package core.data.testing

import android.net.Uri
import core.data.backup.BackupFileFormat
import java.io.File

/** The content URI of the Backup file tests hand to Rail. */
val TEST_BACKUP_URI: Uri = Uri.parse("content://rail.test/backup${BackupFileFormat.FILE_EXTENSION}")

/** The Custom icon file name Backup file tests write into the icons directory. */
const val TEST_ICON_FILE_NAME: String = "custom-icon.png"

/** The Imported font file name Backup file tests write into the fonts directory. */
const val TEST_FONT_FILE_NAME: String = "imported-font.ttf"

/** Writes [content] to [file], creating its directory first. */
fun writeFile(file: File, content: String) {
    file.parentFile?.mkdirs()
    file.writeText(content)
}

/** Writes [content] as [fileName] in [directory], creating the directory first. */
fun writeAssetFile(directory: File, fileName: String, content: String) = writeFile(file = File(directory, fileName), content = content)
