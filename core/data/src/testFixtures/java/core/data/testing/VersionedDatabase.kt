package core.data.testing

import android.content.Context
import androidx.sqlite.db.SupportSQLiteDatabase
import androidx.sqlite.db.SupportSQLiteOpenHelper
import androidx.sqlite.db.framework.FrameworkSQLiteOpenHelperFactory

/**
 * Deletes [name] if it exists, creates it at [version] with [createTables], runs [testBody]
 * against it and closes it, keeping the file for the caller to open again.
 */
fun createVersionedDatabase(
    context: Context,
    name: String,
    version: Int,
    createTables: (SupportSQLiteDatabase) -> Unit = {},
    testBody: (SupportSQLiteDatabase) -> Unit = {}
) {
    context.deleteDatabase(name)
    val callback: SupportSQLiteOpenHelper.Callback = object : SupportSQLiteOpenHelper.Callback(version) {
        override fun onCreate(db: SupportSQLiteDatabase) = createTables(db)
        override fun onUpgrade(db: SupportSQLiteDatabase, oldVersion: Int, newVersion: Int) = Unit
    }
    val configuration: SupportSQLiteOpenHelper.Configuration = SupportSQLiteOpenHelper.Configuration.builder(context)
        .name(name)
        .callback(callback)
        .build()
    FrameworkSQLiteOpenHelperFactory().create(configuration).use { helper -> testBody(helper.writableDatabase) }
}
