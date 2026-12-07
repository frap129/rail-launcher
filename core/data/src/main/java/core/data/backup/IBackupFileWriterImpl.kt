package core.data.backup

import android.content.Context
import android.database.sqlite.SQLiteDatabase
import core.data.favorites.FavoriteRecord
import core.data.folders.FolderRecord
import core.data.room.AppDatabase
import core.data.widgets.WidgetRecord
import java.io.BufferedOutputStream
import java.io.File
import java.io.OutputStream
import java.time.Instant
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

private const val SNAPSHOT_FILE_PREFIX: String = "rail-backup-snapshot-"
private const val SNAPSHOT_FILE_SUFFIX: String = ".db"

/** Writes the Manifest, the database copy and the private asset directories into a Backup file. */
class IBackupFileWriterImpl(private val context: Context, private val database: AppDatabase, private val railVersionCode: Long) :
    IBackupFileWriter {
    override fun write(output: OutputStream, createdAt: Instant) {
        val snapshot: File = File.createTempFile(SNAPSHOT_FILE_PREFIX, SNAPSHOT_FILE_SUFFIX, context.cacheDir)
        snapshot.delete()
        try {
            database.openHelper.writableDatabase.execSQL("VACUUM INTO ?", arrayOf<Any>(snapshot.absolutePath))
            ZipOutputStream(BufferedOutputStream(output)).use { zip ->
                zip.writeEntry(
                    name = BackupFileFormat.MANIFEST_ENTRY,
                    content = createManifest(createdAt = createdAt, snapshot = snapshot).toJson().toByteArray(Charsets.UTF_8)
                )
                zip.putNextEntry(ZipEntry(BackupFileFormat.DATABASE_ENTRY))
                snapshot.inputStream().use { input -> input.copyTo(zip) }
                zip.closeEntry()
                BackupAssetDirectory.entries.forEach { asset ->
                    zip.writeDirectory(
                        directory = asset.liveDirectory(context),
                        entryPrefix = asset.entryPrefix,
                        excludedSuffix = asset.excludedSuffix
                    )
                }
            }
        } finally {
            snapshot.delete()
        }
    }

    /** Reads the Manifest's values from the [snapshot] file, so they describe the database copy and not the live one. */
    private fun createManifest(createdAt: Instant, snapshot: File): BackupManifest {
        val snapshotDatabase: SQLiteDatabase = SQLiteDatabase.openDatabase(snapshot.path, null, SQLiteDatabase.OPEN_READONLY)
        return try {
            BackupManifest(
                formatVersion = BackupManifest.CURRENT_FORMAT_VERSION,
                railVersionCode = railVersionCode,
                databaseSchemaVersion = snapshotDatabase.version,
                createdAt = createdAt,
                counts = BackupCounts(
                    favorites = snapshotDatabase.countRows(tableName = FavoriteRecord.TABLE_NAME),
                    folders = snapshotDatabase.countRows(tableName = FolderRecord.TABLE_NAME),
                    widgets = snapshotDatabase.countRows(tableName = WidgetRecord.TABLE_NAME)
                )
            )
        } finally {
            snapshotDatabase.close()
        }
    }
}

/** The number of rows in [tableName], as the Backup file's database copy stores them. */
internal fun SQLiteDatabase.countRows(tableName: String): Int = rawQuery("SELECT COUNT(*) FROM $tableName", null).use { cursor ->
    if (cursor.moveToFirst()) cursor.getInt(0) else 0
}

private fun ZipOutputStream.writeEntry(name: String, content: ByteArray) {
    putNextEntry(ZipEntry(name))
    write(content)
    closeEntry()
}

/** Writes the [entryPrefix] entry and every file in [directory] under it, except names ending in [excludedSuffix]. */
private fun ZipOutputStream.writeDirectory(directory: File, entryPrefix: String, excludedSuffix: String? = null) {
    putNextEntry(ZipEntry(entryPrefix))
    closeEntry()
    directory.listFiles().orEmpty()
        .filter { file -> file.isFile && (excludedSuffix == null || !file.name.endsWith(excludedSuffix)) }
        .sortedBy { file -> file.name }
        .forEach { file ->
            putNextEntry(ZipEntry(entryPrefix + file.name))
            file.inputStream().use { input -> input.copyTo(this) }
            closeEntry()
        }
}
