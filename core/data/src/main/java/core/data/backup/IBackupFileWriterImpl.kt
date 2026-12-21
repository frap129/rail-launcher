package core.data.backup

import android.content.Context
import android.database.Cursor
import android.database.sqlite.SQLiteDatabase
import core.data.favorites.FavoriteRecord
import core.data.files.CacheFiles
import core.data.files.ZipFormat
import core.data.files.writeDirectory
import core.data.files.writeEntry
import core.data.folders.FolderRecord
import core.data.room.AppDatabase
import core.data.room.dao.CLEAR_WALLPAPER_ID_CHUNK_SIZE
import core.data.room.dao.CLEAR_WALLPAPER_SQL_PREFIX
import core.data.themes.ThemeRecord
import core.data.wallpapers.copyStoredWallpaper
import core.data.wallpapers.isStoredWallpaperFileName
import core.data.wallpapers.isUsableWallpaperFile
import core.data.widgets.WidgetRecord
import java.io.BufferedOutputStream
import java.io.File
import java.io.IOException
import java.io.InputStream
import java.io.OutputStream
import java.time.Instant
import java.util.UUID
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream
import timber.log.Timber

private const val SNAPSHOT_FILE_PREFIX: String = "rail-backup-snapshot-"
private const val SNAPSHOT_FILE_SUFFIX: String = ".db"
private const val WALLPAPER_STAGING_DIRECTORY_PREFIX: String = "rail-backup-wallpapers-"

/** Writes the Manifest, the database copy and the private asset directories into a Backup file. */
class IBackupFileWriterImpl internal constructor(
    private val context: Context,
    private val database: AppDatabase,
    private val railVersionCode: Long,
    private val copyWallpaperFile: (File, File) -> Unit
) : IBackupFileWriter {
    constructor(context: Context, database: AppDatabase, railVersionCode: Long) : this(
        context = context,
        database = database,
        railVersionCode = railVersionCode,
        copyWallpaperFile = ::copyWallpaperFileContents
    )

    override fun write(output: OutputStream, createdAt: Instant) {
        val snapshot: File = File.createTempFile(SNAPSHOT_FILE_PREFIX, SNAPSHOT_FILE_SUFFIX, context.cacheDir)
        snapshot.delete()
        val stagingDirectory: File = createWallpaperStagingDirectory()
        try {
            database.openHelper.writableDatabase.execSQL("VACUUM INTO ?", arrayOf<Any>(snapshot.absolutePath))
            stageReferencedWallpapers(snapshot = snapshot, stagingDirectory = stagingDirectory)
            ZipOutputStream(BufferedOutputStream(output)).use { zip: ZipOutputStream ->
                zip.writeEntry(
                    name = ZipFormat.MANIFEST_ENTRY,
                    content = createManifest(createdAt = createdAt, snapshot = snapshot).toJson().toByteArray(Charsets.UTF_8)
                )
                zip.putNextEntry(ZipEntry(BackupFileFormat.DATABASE_ENTRY))
                snapshot.inputStream().use { input: InputStream -> input.copyTo(zip) }
                zip.closeEntry()
                BackupAssetDirectory.entries.forEach { asset: BackupAssetDirectory ->
                    val sourceDirectory: File = if (asset == BackupAssetDirectory.WALLPAPERS) {
                        stagingDirectory
                    } else {
                        asset.liveDirectory(context)
                    }
                    zip.writeDirectory(
                        directory = sourceDirectory,
                        entryPrefix = asset.entryPrefix,
                        excludedSuffix = asset.excludedSuffix
                    )
                }
            }
        } finally {
            snapshot.delete()
            deleteWallpaperStagingDirectory(directory = stagingDirectory)
        }
    }

    /** Creates a fresh private directory for wallpapers copied out of the live setup, after removing stale ones. */
    private fun createWallpaperStagingDirectory(): File {
        deleteStaleWallpaperStagingDirectories()
        val directory: File = File(context.cacheDir, WALLPAPER_STAGING_DIRECTORY_PREFIX + UUID.randomUUID())
        if (!directory.mkdirs() && !directory.isDirectory) throw IOException("Could not create the Backup wallpaper staging")
        return directory
    }

    /** Removes wallpaper staging directories a killed Backup left in cache. */
    private fun deleteStaleWallpaperStagingDirectories() {
        CacheFiles.deleteStaleEntries(
            directory = context.cacheDir,
            namePrefix = WALLPAPER_STAGING_DIRECTORY_PREFIX,
            onDeleteFailed = { Timber.w("Could not remove a stale Backup wallpaper staging directory") }
        )
    }

    /**
     * Copies each wallpaper the snapshot's Theme rows reference into [stagingDirectory], clearing
     * the reference in the snapshot copy when its file is missing, damaged or unsafe, so the
     * database copy and the wallpapers written to the Backup file agree.
     */
    private fun stageReferencedWallpapers(snapshot: File, stagingDirectory: File) {
        val snapshotDatabase: SQLiteDatabase = SQLiteDatabase.openDatabase(snapshot.path, null, SQLiteDatabase.OPEN_READWRITE)
        try {
            val references: List<ThemeWallpaperReference> = readThemeWallpaperReferences(snapshotDatabase = snapshotDatabase)
            val liveDirectory: File = BackupAssetDirectory.WALLPAPERS.liveDirectory(context)
            val stagedNames: Set<String> = references
                .map { reference: ThemeWallpaperReference -> reference.fileName }
                .distinct()
                .sorted()
                .filter { fileName: String ->
                    stageWallpaper(sourceDirectory = liveDirectory, fileName = fileName, targetDirectory = stagingDirectory)
                }
                .toSet()
            val invalidIds: List<Long> = references
                .filter { reference: ThemeWallpaperReference -> reference.fileName !in stagedNames }
                .map { reference: ThemeWallpaperReference -> reference.id }
            if (invalidIds.isNotEmpty()) clearWallpaperReferences(snapshotDatabase = snapshotDatabase, themeIds = invalidIds)
        } finally {
            snapshotDatabase.close()
        }
    }

    private fun readThemeWallpaperReferences(snapshotDatabase: SQLiteDatabase): List<ThemeWallpaperReference> = snapshotDatabase.rawQuery(
        "SELECT id, ${ThemeRecord.COLUMN_WALLPAPER} FROM ${ThemeRecord.TABLE_NAME} ORDER BY id ASC",
        null
    ).use { cursor: Cursor ->
        buildList {
            while (cursor.moveToNext()) {
                if (!cursor.isNull(1)) {
                    add(ThemeWallpaperReference(id = cursor.getLong(0), fileName = cursor.getString(1)))
                }
            }
        }
    }

    private fun stageWallpaper(sourceDirectory: File, fileName: String, targetDirectory: File): Boolean {
        if (!isStoredWallpaperFileName(name = fileName)) {
            Timber.w("Skipped a Theme wallpaper the Backup file cannot carry")
            return false
        }
        val source: File = File(sourceDirectory, fileName)
        if (!isUsableWallpaperSource(source = source)) return false
        val target: File = File(targetDirectory, fileName)
        return try {
            copyWallpaperFile(source, target)
            true
        } catch (_: IOException) {
            CacheFiles.deleteEntry(
                entry = target,
                onDeleteFailed = { Timber.w("Could not remove a staged Theme wallpaper") }
            )
            if (!isUsableWallpaperSource(source = source)) return false
            throw IOException("Could not copy a Theme wallpaper into the Backup file")
        }
    }

    private fun isUsableWallpaperSource(source: File): Boolean {
        if (source.isFile && isUsableWallpaperFile(file = source)) return true
        Timber.w("Skipped a missing or damaged Theme wallpaper in the Backup file")
        return false
    }

    private fun clearWallpaperReferences(snapshotDatabase: SQLiteDatabase, themeIds: List<Long>) {
        themeIds.chunked(CLEAR_WALLPAPER_ID_CHUNK_SIZE).forEach { chunk: List<Long> ->
            val placeholders: String = chunk.joinToString(separator = ",") { _: Long -> "?" }
            snapshotDatabase.execSQL("$CLEAR_WALLPAPER_SQL_PREFIX($placeholders)", chunk.toTypedArray())
        }
    }

    private fun deleteWallpaperStagingDirectory(directory: File) {
        CacheFiles.deleteEntry(
            entry = directory,
            onDeleteFailed = { Timber.w("Could not remove the Backup wallpaper staging directory") }
        )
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
                    widgets = snapshotDatabase.countRows(tableName = WidgetRecord.TABLE_NAME),
                    themes = snapshotDatabase.countRows(tableName = ThemeRecord.TABLE_NAME)
                )
            )
        } finally {
            snapshotDatabase.close()
        }
    }
}

/** A Theme's wallpaper reference, read from the database copy before wallpapers are staged. */
private data class ThemeWallpaperReference(val id: Long, val fileName: String)

private fun copyWallpaperFileContents(source: File, target: File) {
    val copied: Long? = copyStoredWallpaper(source = source, target = target)
    if (copied == null || copied != source.length()) throw IOException("Could not copy a Theme wallpaper")
}

/** The number of rows in [tableName], as the Backup file's database copy stores them. */
internal fun SQLiteDatabase.countRows(tableName: String): Int = rawQuery("SELECT COUNT(*) FROM $tableName", null).use { cursor: Cursor ->
    if (cursor.moveToFirst()) cursor.getInt(0) else 0
}
