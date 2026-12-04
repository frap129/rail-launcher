package core.data.widgets

import androidx.room.RoomDatabase
import androidx.sqlite.db.SupportSQLiteDatabase

/**
 * Puts the default Header in the Widget Area. Runs on a fresh database, so a new database never
 * starts with an empty Widget Area.
 */
class WidgetAreaSeedCallback : RoomDatabase.Callback() {
    override fun onCreate(db: SupportSQLiteDatabase) {
        seed(db)
    }
}

private fun seed(db: SupportSQLiteDatabase) {
    db.execSQL("INSERT INTO widget_places (position, height_dp, current_page) VALUES (0, NULL, 0)")
    db.execSQL(
        "INSERT INTO widgets " +
            "(place_id, page_position, kind, app_widget_id, provider, profile_serial, extends_under_rail) " +
            "VALUES (last_insert_rowid(), 0, 'HEADER', NULL, NULL, NULL, 0)"
    )
}
