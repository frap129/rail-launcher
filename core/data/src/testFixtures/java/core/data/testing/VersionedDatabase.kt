package core.data.testing

import android.content.Context
import androidx.sqlite.db.SupportSQLiteDatabase
import androidx.sqlite.db.SupportSQLiteOpenHelper
import androidx.sqlite.db.framework.FrameworkSQLiteOpenHelperFactory
import core.data.room.AppDatabase
import java.net.URL
import org.json.JSONArray
import org.json.JSONObject

private const val TABLE_NAME_PLACEHOLDER: String = "\${TABLE_NAME}"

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

/**
 * Creates [name] at [version] from its exported Room schema, runs [insertRows] and [testBody]
 * against it, and closes it.
 */
fun withAppDatabaseFromSchema(
    context: Context,
    name: String,
    version: Int,
    insertRows: (SupportSQLiteDatabase) -> Unit = {},
    testBody: (SupportSQLiteDatabase) -> Unit
) {
    createVersionedDatabase(
        context = context,
        name = name,
        version = version,
        createTables = { db ->
            db.createSchemaTables(version = version)
            insertRows(db)
        },
        testBody = testBody
    )
}

/**
 * Creates [name] at [version] from its exported Room schema, runs [insertRows] on it and closes it,
 * so Room can migrate and validate it when the caller opens it.
 */
fun createAppDatabaseFromSchema(context: Context, name: String, version: Int, insertRows: (SupportSQLiteDatabase) -> Unit = {}) {
    withAppDatabaseFromSchema(context = context, name = name, version = version, insertRows = insertRows, testBody = {})
}

/** Creates every table and index [version]'s exported Room schema records. */
private fun SupportSQLiteDatabase.createSchemaTables(version: Int) {
    val schemaResource: URL =
        checkNotNull(AppDatabase::class.java.classLoader?.getResource("${AppDatabase::class.java.name}/$version.json")) {
            "Missing the exported Room schema for version $version"
        }
    val entities: JSONArray = JSONObject(schemaResource.readText()).getJSONObject("database").getJSONArray("entities")
    for (index in 0 until entities.length()) {
        val entity: JSONObject = entities.getJSONObject(index)
        val tableName: String = entity.getString("tableName")
        execSQL(entity.getString("createSql").replace(TABLE_NAME_PLACEHOLDER, tableName))
        val indices: JSONArray = entity.optJSONArray("indices") ?: JSONArray()
        for (indexPosition in 0 until indices.length()) {
            execSQL(indices.getJSONObject(indexPosition).getString("createSql").replace(TABLE_NAME_PLACEHOLDER, tableName))
        }
    }
}
