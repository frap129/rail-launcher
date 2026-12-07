package core.data.backup

import android.content.Context
import core.data.room.AppDatabase
import core.data.testing.TEST_SDK
import java.io.File
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

private const val INPUT_OLD_DATABASE: String = "old database"
private const val INPUT_NEW_DATABASE: String = "new database"
private const val INPUT_OLD_ICON: String = "old icon"
private const val INPUT_NEW_ICON: String = "new icon"
private const val INPUT_OLD_FONT: String = "old font"
private const val INPUT_NEW_FONT: String = "new font"
private const val INPUT_ICON_FILE_NAME: String = "custom-icon.png"
private const val INPUT_FONT_FILE_NAME: String = "imported-font.ttf"

@RunWith(RobolectricTestRunner::class)
@Config(manifest = Config.NONE, sdk = [TEST_SDK])
class BackupRestoreRecoveryTest {
    private val context: Context = RuntimeEnvironment.getApplication()

    @Before
    fun cleanBefore() = cleanRestoreFiles()

    @After
    fun cleanAfter() = cleanRestoreFiles()

    @Test
    fun `keeps the old setup when a Restore stopped before moving anything`() {
        writePreparedRestore()
        writeLiveAssets(icon = INPUT_OLD_ICON, font = INPUT_OLD_FONT)
        writeStagedAssets(icon = INPUT_NEW_ICON, font = INPUT_NEW_FONT)

        recoverInterruptedBackupRestore(context = context)

        assertSetup(database = INPUT_OLD_DATABASE, icon = INPUT_OLD_ICON, font = INPUT_OLD_FONT)
        assertRestoreFilesRemoved()
    }

    @Test
    fun `puts the old icons back when a Restore stopped after moving them aside`() {
        writePreparedRestore()
        writeStagedAssets(icon = INPUT_NEW_ICON, font = INPUT_NEW_FONT)
        writeLiveAssets(icon = INPUT_OLD_ICON, font = INPUT_OLD_FONT)
        moveFile(source = BackupAssetDirectory.ICONS.liveDirectory(context), target = BackupAssetDirectory.ICONS.asideDirectory(context))

        recoverInterruptedBackupRestore(context = context)

        assertSetup(database = INPUT_OLD_DATABASE, icon = INPUT_OLD_ICON, font = INPUT_OLD_FONT)
        assertRestoreFilesRemoved()
    }

    @Test
    fun `puts the old assets back when a Restore stopped before the database commit`() {
        writePreparedRestore()
        writeStagedAssets(icon = INPUT_NEW_ICON, font = INPUT_NEW_FONT)
        writeLiveAssets(icon = INPUT_OLD_ICON, font = INPUT_OLD_FONT)
        moveFile(source = BackupAssetDirectory.ICONS.liveDirectory(context), target = BackupAssetDirectory.ICONS.asideDirectory(context))
        moveFile(source = BackupAssetDirectory.FONTS.liveDirectory(context), target = BackupAssetDirectory.FONTS.asideDirectory(context))
        moveFile(source = BackupAssetDirectory.ICONS.stagingDirectory(context), target = BackupAssetDirectory.ICONS.liveDirectory(context))
        moveFile(source = BackupAssetDirectory.FONTS.stagingDirectory(context), target = BackupAssetDirectory.FONTS.liveDirectory(context))

        recoverInterruptedBackupRestore(context = context)

        assertSetup(database = INPUT_OLD_DATABASE, icon = INPUT_OLD_ICON, font = INPUT_OLD_FONT)
        assertRestoreFilesRemoved()
    }

    @Test
    fun `keeps the new setup when a Restore stopped after the database commit`() {
        writePreparedRestore()
        writeStagedAssets(icon = INPUT_NEW_ICON, font = INPUT_NEW_FONT)
        writeLiveAssets(icon = INPUT_OLD_ICON, font = INPUT_OLD_FONT)
        moveFile(source = BackupAssetDirectory.ICONS.liveDirectory(context), target = BackupAssetDirectory.ICONS.asideDirectory(context))
        moveFile(source = BackupAssetDirectory.FONTS.liveDirectory(context), target = BackupAssetDirectory.FONTS.asideDirectory(context))
        moveFile(source = BackupAssetDirectory.ICONS.stagingDirectory(context), target = BackupAssetDirectory.ICONS.liveDirectory(context))
        moveFile(source = BackupAssetDirectory.FONTS.stagingDirectory(context), target = BackupAssetDirectory.FONTS.liveDirectory(context))
        moveFile(source = BackupRestoreFiles.stagingDatabaseFile(context), target = BackupRestoreFiles.liveDatabaseFile(context))

        recoverInterruptedBackupRestore(context = context)

        assertSetup(database = INPUT_NEW_DATABASE, icon = INPUT_NEW_ICON, font = INPUT_NEW_FONT)
        assertRestoreFilesRemoved()
    }

    @Test
    fun `keeps the new setup when a Restore stopped after deleting the asides`() {
        writePreparedRestore()
        writeFile(file = BackupRestoreFiles.liveDatabaseFile(context), content = INPUT_NEW_DATABASE)
        BackupRestoreFiles.stagingDatabaseFile(context).delete()
        writeLiveAssets(icon = INPUT_NEW_ICON, font = INPUT_NEW_FONT)

        recoverInterruptedBackupRestore(context = context)

        assertSetup(database = INPUT_NEW_DATABASE, icon = INPUT_NEW_ICON, font = INPUT_NEW_FONT)
        assertRestoreFilesRemoved()
    }

    private fun writePreparedRestore() {
        writeFile(file = BackupRestoreFiles.liveDatabaseFile(context), content = INPUT_OLD_DATABASE)
        writeFile(file = BackupRestoreFiles.stagingDatabaseFile(context), content = INPUT_NEW_DATABASE)
        writeFile(file = BackupRestoreFiles.journalFile(context), content = "restore journal")
    }

    private fun writeLiveAssets(icon: String, font: String) {
        writeFile(file = File(BackupAssetDirectory.ICONS.liveDirectory(context), INPUT_ICON_FILE_NAME), content = icon)
        writeFile(file = File(BackupAssetDirectory.FONTS.liveDirectory(context), INPUT_FONT_FILE_NAME), content = font)
    }

    private fun writeStagedAssets(icon: String, font: String) {
        writeFile(file = File(BackupAssetDirectory.ICONS.stagingDirectory(context), INPUT_ICON_FILE_NAME), content = icon)
        writeFile(file = File(BackupAssetDirectory.FONTS.stagingDirectory(context), INPUT_FONT_FILE_NAME), content = font)
    }

    private fun writeFile(file: File, content: String) {
        file.parentFile?.mkdirs()
        file.writeText(content)
    }

    private fun assertSetup(database: String, icon: String, font: String) {
        assertEquals(database, BackupRestoreFiles.liveDatabaseFile(context).readText())
        assertEquals(icon, File(BackupAssetDirectory.ICONS.liveDirectory(context), INPUT_ICON_FILE_NAME).readText())
        assertEquals(font, File(BackupAssetDirectory.FONTS.liveDirectory(context), INPUT_FONT_FILE_NAME).readText())
    }

    private fun assertRestoreFilesRemoved() {
        assertFalse(BackupRestoreFiles.journalFile(context).exists())
        assertFalse(BackupRestoreFiles.stagingDatabaseFile(context).exists())
        assertFalse(BackupRestoreFiles.stagingRoot(context).exists())
        assertFalse(BackupAssetDirectory.ICONS.asideDirectory(context).exists())
        assertFalse(BackupAssetDirectory.FONTS.asideDirectory(context).exists())
    }

    private fun cleanRestoreFiles() {
        context.deleteDatabase(AppDatabase.DATABASE_NAME)
        context.deleteDatabase(STAGING_DATABASE_NAME)
        BackupRestoreFiles.journalFile(context).delete()
        BackupRestoreFiles.stagingRoot(context).deleteRecursively()
        BackupAssetDirectory.ICONS.asideDirectory(context).deleteRecursively()
        BackupAssetDirectory.FONTS.asideDirectory(context).deleteRecursively()
        BackupAssetDirectory.ICONS.liveDirectory(context).deleteRecursively()
        BackupAssetDirectory.FONTS.liveDirectory(context).deleteRecursively()
    }
}
