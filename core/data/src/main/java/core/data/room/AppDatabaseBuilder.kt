package core.data.room

import android.content.Context
import androidx.room.Room
import androidx.room.RoomDatabase

/**
 * Builds [AppDatabase] with every migration Rail ships, so no caller opens it without a migration
 * path. [configure] adds only what a caller needs beyond that, such as a callback or journal mode.
 */
fun buildAppDatabase(context: Context, name: String, configure: RoomDatabase.Builder<AppDatabase>.() -> Unit = {}): AppDatabase =
    Room.databaseBuilder(context, AppDatabase::class.java, name)
        .addMigrations(*APP_DATABASE_MIGRATIONS)
        .apply(configure)
        .build()
