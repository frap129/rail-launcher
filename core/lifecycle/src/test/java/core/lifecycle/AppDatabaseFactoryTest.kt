package core.lifecycle

import android.content.Context
import core.data.room.AppDatabase
import core.data.testing.TEST_SDK
import core.data.testing.createVersionedDatabase
import org.junit.After
import org.junit.Assert.assertThrows
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

/** The newest exported schema that predates the first migration, so Rail has no path from it. */
private const val UNSUPPORTED_DATABASE_VERSION: Int = 10

@RunWith(RobolectricTestRunner::class)
@Config(manifest = Config.NONE, sdk = [TEST_SDK])
class AppDatabaseFactoryTest {
    private val inputContext: Context = RuntimeEnvironment.getApplication()

    @After
    fun deleteDatabaseAfterTest() {
        inputContext.deleteDatabase(AppDatabase.DATABASE_NAME)
    }

    @Test
    fun `fails to open a database below the oldest migration instead of wiping it`() {
        createVersionedDatabase(
            context = inputContext,
            name = AppDatabase.DATABASE_NAME,
            version = UNSUPPORTED_DATABASE_VERSION
        )
        val actualDatabase: AppDatabase = createAppDatabase(inputContext)
        try {
            assertThrows(IllegalStateException::class.java) { actualDatabase.openHelper.writableDatabase }
        } finally {
            actualDatabase.close()
        }
    }
}
