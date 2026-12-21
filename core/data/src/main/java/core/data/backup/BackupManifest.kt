package core.data.backup

import java.time.Instant
import org.json.JSONObject

/** The Manifest a Backup file starts with, describing what it holds. */
internal data class BackupManifest(
    val formatVersion: Int,
    val railVersionCode: Long,
    val databaseSchemaVersion: Int,
    val createdAt: Instant,
    val counts: BackupCounts
) {
    fun toJson(): String = JSONObject()
        .put(KEY_FORMAT_VERSION, formatVersion)
        .put(KEY_RAIL_VERSION_CODE, railVersionCode)
        .put(KEY_DATABASE_SCHEMA_VERSION, databaseSchemaVersion)
        .put(KEY_CREATED_AT, createdAt.toString())
        .put(KEY_FAVORITES_COUNT, counts.favorites)
        .put(KEY_FOLDERS_COUNT, counts.folders)
        .put(KEY_WIDGETS_COUNT, counts.widgets)
        .put(KEY_THEMES_COUNT, counts.themes)
        .toString()

    fun toPreview(): BackupPreview = BackupPreview(
        createdAt = createdAt,
        railVersionCode = railVersionCode,
        counts = counts
    )

    companion object {
        /** The first Backup file format version. */
        internal const val INITIAL_FORMAT_VERSION: Int = 1

        /** The format version that added saved Theme counts, Theme wallpapers and their references. */
        internal const val THEMES_FORMAT_VERSION: Int = 2

        /** Bump when the Backup file layout or the Manifest changes in a way an older Rail cannot read. */
        const val CURRENT_FORMAT_VERSION: Int = THEMES_FORMAT_VERSION

        const val KEY_FORMAT_VERSION: String = "format_version"
        const val KEY_RAIL_VERSION_CODE: String = "rail_version_code"
        const val KEY_DATABASE_SCHEMA_VERSION: String = "database_schema_version"
        const val KEY_CREATED_AT: String = "created_at"
        const val KEY_FAVORITES_COUNT: String = "favorites_count"
        const val KEY_FOLDERS_COUNT: String = "folders_count"
        const val KEY_WIDGETS_COUNT: String = "widgets_count"
        const val KEY_THEMES_COUNT: String = "themes_count"

        /** Reads a Manifest from [json], or null when it lacks a value or is not valid JSON. */
        fun fromJson(json: String): BackupManifest? = runCatching {
            val data: JSONObject = JSONObject(json)
            val formatVersion: Int = data.getInt(KEY_FORMAT_VERSION)
            BackupManifest(
                formatVersion = formatVersion,
                railVersionCode = data.getLong(KEY_RAIL_VERSION_CODE),
                databaseSchemaVersion = data.getInt(KEY_DATABASE_SCHEMA_VERSION),
                createdAt = Instant.parse(data.getString(KEY_CREATED_AT)),
                counts = BackupCounts(
                    favorites = data.getInt(KEY_FAVORITES_COUNT),
                    folders = data.getInt(KEY_FOLDERS_COUNT),
                    widgets = data.getInt(KEY_WIDGETS_COUNT),
                    themes = if (formatVersion >= THEMES_FORMAT_VERSION) data.getInt(KEY_THEMES_COUNT) else 0
                )
            ).takeIf { manifest -> manifest.hasValidValues() }
        }.getOrNull()
    }
}

/** Whether every value this Manifest reads from a Backup file is one Rail can use. */
private fun BackupManifest.hasValidValues(): Boolean = formatVersion > 0 &&
    databaseSchemaVersion > 0 &&
    counts.favorites >= 0 &&
    counts.folders >= 0 &&
    counts.widgets >= 0 &&
    counts.themes >= 0
