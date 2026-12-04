package core.data.backup

import androidx.room.migration.Migration
import core.data.room.APP_DATABASE_MIGRATIONS

/**
 * The oldest AppDatabase schema [currentSchemaVersion] can migrate from through
 * [APP_DATABASE_MIGRATIONS], following the contiguous chain down from the current version.
 */
internal fun oldestRestorableSchemaVersion(currentSchemaVersion: Int): Int {
    val migrationsByEndVersion: Map<Int, Migration> =
        APP_DATABASE_MIGRATIONS.associateBy { migration -> migration.endVersion }
    var oldestVersion: Int = currentSchemaVersion
    while (true) {
        val migration: Migration = migrationsByEndVersion[oldestVersion] ?: break
        if (migration.startVersion != oldestVersion - 1) break
        oldestVersion = migration.startVersion
    }
    return oldestVersion
}
