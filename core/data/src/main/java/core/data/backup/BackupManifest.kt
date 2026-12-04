package core.data.backup

import java.time.Instant
import org.json.JSONObject

/** The Manifest a Backup file starts with, describing what the archive holds. */
internal data class BackupManifest(
    val formatVersion: Int,
    val railVersionCode: Long,
    val databaseSchemaVersion: Int,
    val createdAt: Instant,
    val favoritesCount: Int,
    val foldersCount: Int,
    val widgetsCount: Int
) {
    fun toJson(): String = JSONObject()
        .put(KEY_FORMAT_VERSION, formatVersion)
        .put(KEY_RAIL_VERSION_CODE, railVersionCode)
        .put(KEY_DATABASE_SCHEMA_VERSION, databaseSchemaVersion)
        .put(KEY_CREATED_AT, createdAt.toString())
        .put(KEY_FAVORITES_COUNT, favoritesCount)
        .put(KEY_FOLDERS_COUNT, foldersCount)
        .put(KEY_WIDGETS_COUNT, widgetsCount)
        .toString()

    companion object {
        /** Bump when the archive layout or the Manifest changes in a way an older Rail cannot read. */
        const val CURRENT_FORMAT_VERSION: Int = 1
        const val KEY_FORMAT_VERSION: String = "format_version"
        const val KEY_RAIL_VERSION_CODE: String = "rail_version_code"
        const val KEY_DATABASE_SCHEMA_VERSION: String = "database_schema_version"
        const val KEY_CREATED_AT: String = "created_at"
        const val KEY_FAVORITES_COUNT: String = "favorites_count"
        const val KEY_FOLDERS_COUNT: String = "folders_count"
        const val KEY_WIDGETS_COUNT: String = "widgets_count"
    }
}
