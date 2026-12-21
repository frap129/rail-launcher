package core.data.backup

import android.content.Context
import core.data.testing.TEST_FONT_FILE_NAME
import core.data.testing.TEST_ICON_FILE_NAME
import core.data.testing.TEST_SDK
import core.data.testing.TEST_WALLPAPER_STORED_NAME
import core.data.testing.createWallpaperDraftFile
import core.data.testing.privateWallpaperDraftDirectory
import core.data.testing.writeAssetFile
import core.data.testing.writeFile
import java.io.File
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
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
private const val INPUT_OLD_WALLPAPER: String = "old wallpaper"
private const val INPUT_NEW_WALLPAPER: String = "new wallpaper"

@RunWith(RobolectricTestRunner::class)
@Config(manifest = Config.NONE, sdk = [TEST_SDK])
class BackupRestoreRecoveryTest {
    private val context: Context = RuntimeEnvironment.getApplication()

    @Before
    fun cleanBefore() = cleanRestoreFiles(context = context)

    @After
    fun cleanAfter() = cleanRestoreFiles(context = context)

    @Test
    fun `keeps the old setup when a Restore stopped before moving anything`() {
        writePreparedRestore()
        writeLiveAssets(icon = INPUT_OLD_ICON, font = INPUT_OLD_FONT, wallpaper = INPUT_OLD_WALLPAPER)
        writeStagedAssets(icon = INPUT_NEW_ICON, font = INPUT_NEW_FONT, wallpaper = INPUT_NEW_WALLPAPER)

        recoverInterruptedBackupRestore(context = context)

        assertSetup(database = INPUT_OLD_DATABASE, icon = INPUT_OLD_ICON, font = INPUT_OLD_FONT, wallpaper = INPUT_OLD_WALLPAPER)
        assertRestoreFilesRemoved()
    }

    @Test
    fun `puts the old database back when a Restore stopped after moving it aside`() {
        writePreparedRestore()
        writeLiveAssets(icon = INPUT_OLD_ICON, font = INPUT_OLD_FONT, wallpaper = INPUT_OLD_WALLPAPER)
        moveFile(source = BackupRestoreFiles.liveDatabaseFile(context), target = BackupRestoreFiles.asideDatabaseFile(context))

        recoverInterruptedBackupRestore(context = context)

        assertSetup(database = INPUT_OLD_DATABASE, icon = INPUT_OLD_ICON, font = INPUT_OLD_FONT, wallpaper = INPUT_OLD_WALLPAPER)
        assertRestoreFilesRemoved()
    }

    @Test
    fun `puts the old setup back when a Restore stopped after swapping only the database`() {
        writePreparedRestore()
        writeLiveAssets(icon = INPUT_OLD_ICON, font = INPUT_OLD_FONT, wallpaper = INPUT_OLD_WALLPAPER)
        swapDatabase()

        recoverInterruptedBackupRestore(context = context)

        assertSetup(database = INPUT_OLD_DATABASE, icon = INPUT_OLD_ICON, font = INPUT_OLD_FONT, wallpaper = INPUT_OLD_WALLPAPER)
        assertRestoreFilesRemoved()
    }

    @Test
    fun `puts the old setup back when a Restore stopped after replacing one asset directory`() {
        writePreparedRestore()
        writeLiveAssets(icon = INPUT_OLD_ICON, font = INPUT_OLD_FONT, wallpaper = INPUT_OLD_WALLPAPER)
        writeStagedAssets(icon = INPUT_NEW_ICON, font = INPUT_NEW_FONT, wallpaper = INPUT_NEW_WALLPAPER)
        swapDatabase()
        moveFile(source = BackupAssetDirectory.ICONS.liveDirectory(context), target = BackupAssetDirectory.ICONS.asideDirectory(context))
        moveFile(source = BackupAssetDirectory.ICONS.stagingDirectory(context), target = BackupAssetDirectory.ICONS.liveDirectory(context))

        recoverInterruptedBackupRestore(context = context)

        assertSetup(database = INPUT_OLD_DATABASE, icon = INPUT_OLD_ICON, font = INPUT_OLD_FONT, wallpaper = INPUT_OLD_WALLPAPER)
        assertRestoreFilesRemoved()
    }

    @Test
    fun `puts the old setup back when a Restore stopped after swapping the database and assets`() {
        writePreparedRestore()
        writeLiveAssets(icon = INPUT_OLD_ICON, font = INPUT_OLD_FONT, wallpaper = INPUT_OLD_WALLPAPER)
        writeStagedAssets(icon = INPUT_NEW_ICON, font = INPUT_NEW_FONT, wallpaper = INPUT_NEW_WALLPAPER)
        swapDatabase()
        swapAssets()

        recoverInterruptedBackupRestore(context = context)

        assertSetup(database = INPUT_OLD_DATABASE, icon = INPUT_OLD_ICON, font = INPUT_OLD_FONT, wallpaper = INPUT_OLD_WALLPAPER)
        assertRestoreFilesRemoved()
    }

    @Test
    fun `finishes a rollback a Restore stopped in the middle of`() {
        writePreparedRestore()
        writeFile(file = BackupRestoreFiles.liveDatabaseFile(context), content = INPUT_NEW_DATABASE)
        writeFile(file = BackupRestoreFiles.asideDatabaseFile(context), content = INPUT_OLD_DATABASE)
        writeAssetFile(
            directory = BackupAssetDirectory.ICONS.liveDirectory(context),
            fileName = TEST_ICON_FILE_NAME,
            content = INPUT_NEW_ICON
        )
        writeAssetFile(
            directory = BackupAssetDirectory.ICONS.asideDirectory(context),
            fileName = TEST_ICON_FILE_NAME,
            content = INPUT_OLD_ICON
        )
        writeAssetFile(
            directory = BackupAssetDirectory.FONTS.liveDirectory(context),
            fileName = TEST_FONT_FILE_NAME,
            content = INPUT_OLD_FONT
        )
        writeAssetFile(
            directory = BackupAssetDirectory.WALLPAPERS.liveDirectory(context),
            fileName = TEST_WALLPAPER_STORED_NAME,
            content = INPUT_OLD_WALLPAPER
        )

        recoverInterruptedBackupRestore(context = context)

        assertSetup(database = INPUT_OLD_DATABASE, icon = INPUT_OLD_ICON, font = INPUT_OLD_FONT, wallpaper = INPUT_OLD_WALLPAPER)
        assertRestoreFilesRemoved()
    }

    @Test
    fun `removes the swapped-in assets when a Restore with no old assets stopped mid-swap`() {
        writePreparedRestore()
        writeStagedAssets(icon = INPUT_NEW_ICON, font = INPUT_NEW_FONT, wallpaper = INPUT_NEW_WALLPAPER)
        swapDatabase()
        swapAssets(absentAsides = true)

        recoverInterruptedBackupRestore(context = context)

        assertDatabase(content = INPUT_OLD_DATABASE)
        assertNoLiveAssetDirectories(context = context)
        assertRestoreFilesRemoved()
    }

    @Test
    fun `keeps the new setup when a Restore stopped after committing the database`() {
        writePreparedRestore()
        writeLiveAssets(icon = INPUT_NEW_ICON, font = INPUT_NEW_FONT, wallpaper = INPUT_NEW_WALLPAPER)
        writeAssetFile(
            directory = BackupAssetDirectory.ICONS.asideDirectory(context),
            fileName = TEST_ICON_FILE_NAME,
            content = INPUT_OLD_ICON
        )
        writeAssetFile(
            directory = BackupAssetDirectory.FONTS.asideDirectory(context),
            fileName = TEST_FONT_FILE_NAME,
            content = INPUT_OLD_FONT
        )
        writeAssetFile(
            directory = BackupAssetDirectory.WALLPAPERS.asideDirectory(context),
            fileName = TEST_WALLPAPER_STORED_NAME,
            content = INPUT_OLD_WALLPAPER
        )
        moveFile(source = BackupRestoreFiles.stagingDatabaseFile(context), target = BackupRestoreFiles.liveDatabaseFile(context))

        recoverInterruptedBackupRestore(context = context)

        assertSetup(database = INPUT_NEW_DATABASE, icon = INPUT_NEW_ICON, font = INPUT_NEW_FONT, wallpaper = INPUT_NEW_WALLPAPER)
        assertRestoreFilesRemoved()
    }

    @Test
    fun `keeps the new setup when a Restore stopped after deleting the asides`() {
        writeFile(file = BackupRestoreFiles.journalFile(context), content = "restore journal")
        writeFile(file = BackupRestoreFiles.liveDatabaseFile(context), content = INPUT_NEW_DATABASE)
        writeLiveAssets(icon = INPUT_NEW_ICON, font = INPUT_NEW_FONT, wallpaper = INPUT_NEW_WALLPAPER)

        recoverInterruptedBackupRestore(context = context)

        assertSetup(database = INPUT_NEW_DATABASE, icon = INPUT_NEW_ICON, font = INPUT_NEW_FONT, wallpaper = INPUT_NEW_WALLPAPER)
        assertRestoreFilesRemoved()
    }

    @Test
    fun `puts the old wallpapers back when a Restore stopped while replacing wallpapers`() {
        writePreparedRestore()
        writeLiveAssets(icon = INPUT_OLD_ICON, font = INPUT_OLD_FONT, wallpaper = INPUT_OLD_WALLPAPER)
        writeStagedAssets(icon = INPUT_NEW_ICON, font = INPUT_NEW_FONT, wallpaper = INPUT_NEW_WALLPAPER)
        swapDatabase()
        BackupAssetDirectory.entries
            .filter { asset: BackupAssetDirectory -> asset != BackupAssetDirectory.WALLPAPERS }
            .forEach { asset: BackupAssetDirectory ->
                moveFile(source = asset.liveDirectory(context), target = asset.asideDirectory(context))
                moveFile(source = asset.stagingDirectory(context), target = asset.liveDirectory(context))
            }
        moveFile(
            source = BackupAssetDirectory.WALLPAPERS.liveDirectory(context),
            target = BackupAssetDirectory.WALLPAPERS.asideDirectory(context)
        )

        recoverInterruptedBackupRestore(context = context)

        assertSetup(database = INPUT_OLD_DATABASE, icon = INPUT_OLD_ICON, font = INPUT_OLD_FONT, wallpaper = INPUT_OLD_WALLPAPER)
        assertRestoreFilesRemoved()
    }

    @Test
    fun `keeps live wallpapers and drafts when recovering an old two-directory Restore rollback`() {
        writePreparedRestore()
        writeLiveAssets(icon = INPUT_OLD_ICON, font = INPUT_OLD_FONT, wallpaper = INPUT_OLD_WALLPAPER)
        val inputDraftFile: File = createWallpaperDraftFile(
            directory = privateWallpaperDraftDirectory(context = context),
            content = INPUT_OLD_WALLPAPER
        )
        moveFile(source = BackupRestoreFiles.liveDatabaseFile(context), target = BackupRestoreFiles.asideDatabaseFile(context))

        recoverInterruptedBackupRestore(context = context)

        assertSetup(database = INPUT_OLD_DATABASE, icon = INPUT_OLD_ICON, font = INPUT_OLD_FONT, wallpaper = INPUT_OLD_WALLPAPER)
        assertRestoreFilesRemoved()
        assertEquals(INPUT_OLD_WALLPAPER, inputDraftFile.readText())
    }

    @Test
    fun `keeps live wallpapers for an old two-directory Restore journal that committed`() {
        writeFile(file = BackupRestoreFiles.journalFile(context), content = "restore journal")
        writeFile(file = BackupRestoreFiles.liveDatabaseFile(context), content = INPUT_NEW_DATABASE)
        writeLiveAssets(icon = INPUT_NEW_ICON, font = INPUT_NEW_FONT, wallpaper = INPUT_NEW_WALLPAPER)
        writeAssetFile(
            directory = BackupAssetDirectory.WALLPAPERS.liveDirectory(context),
            fileName = TEST_WALLPAPER_STORED_NAME,
            content = INPUT_OLD_WALLPAPER
        )
        writeAssetFile(
            directory = BackupAssetDirectory.ICONS.asideDirectory(context),
            fileName = TEST_ICON_FILE_NAME,
            content = INPUT_OLD_ICON
        )
        writeAssetFile(
            directory = BackupAssetDirectory.FONTS.asideDirectory(context),
            fileName = TEST_FONT_FILE_NAME,
            content = INPUT_OLD_FONT
        )

        recoverInterruptedBackupRestore(context = context)

        assertDatabase(content = INPUT_NEW_DATABASE)
        assertEquals(INPUT_NEW_ICON, File(BackupAssetDirectory.ICONS.liveDirectory(context), TEST_ICON_FILE_NAME).readText())
        assertEquals(INPUT_NEW_FONT, File(BackupAssetDirectory.FONTS.liveDirectory(context), TEST_FONT_FILE_NAME).readText())
        assertEquals(
            INPUT_OLD_WALLPAPER,
            File(BackupAssetDirectory.WALLPAPERS.liveDirectory(context), TEST_WALLPAPER_STORED_NAME).readText()
        )
        assertRestoreFilesRemoved()
    }

    @Test
    fun `removes Theme wallpaper drafts when a committed Restore is recovered`() {
        writeFile(file = BackupRestoreFiles.journalFile(context), content = "restore journal")
        writeFile(file = BackupRestoreFiles.liveDatabaseFile(context), content = INPUT_NEW_DATABASE)
        writeLiveAssets(icon = INPUT_NEW_ICON, font = INPUT_NEW_FONT, wallpaper = INPUT_NEW_WALLPAPER)
        val inputDraftFile: File = createWallpaperDraftFile(
            directory = privateWallpaperDraftDirectory(context = context),
            content = INPUT_OLD_WALLPAPER
        )

        recoverInterruptedBackupRestore(context = context)

        assertSetup(database = INPUT_NEW_DATABASE, icon = INPUT_NEW_ICON, font = INPUT_NEW_FONT, wallpaper = INPUT_NEW_WALLPAPER)
        assertRestoreFilesRemoved()
        assertFalse(inputDraftFile.exists())
    }

    @Test
    fun `keeps drafts and live assets when recovery died after its rollback but before removing the journal`() {
        writePreparedRestore()
        writeLiveAssets(icon = INPUT_OLD_ICON, font = INPUT_OLD_FONT, wallpaper = INPUT_OLD_WALLPAPER)
        writeStagedAssets(icon = INPUT_NEW_ICON, font = INPUT_NEW_FONT, wallpaper = INPUT_NEW_WALLPAPER)
        val inputDraftFile: File = createWallpaperDraftFile(directory = privateWallpaperDraftDirectory(context = context))
        swapDatabase()
        swapAssets()
        keepingRestoreJournal { recoverInterruptedBackupRestore(context = context) }
        assertTrue(BackupRestoreFiles.journalFile(context).exists())

        recoverInterruptedBackupRestore(context = context)

        assertSetup(database = INPUT_OLD_DATABASE, icon = INPUT_OLD_ICON, font = INPUT_OLD_FONT, wallpaper = INPUT_OLD_WALLPAPER)
        assertRestoreFilesRemoved()
        assertTrue(inputDraftFile.isFile)
    }

    @Test
    fun `rolls back even when the rolling-back phase cannot be written`() {
        writePreparedRestore()
        writeLiveAssets(icon = INPUT_OLD_ICON, font = INPUT_OLD_FONT, wallpaper = INPUT_OLD_WALLPAPER)
        swapDatabase()
        BackupRestoreFiles.journalFile(context).apply {
            delete()
            mkdirs()
        }

        recoverInterruptedBackupRestore(context = context)

        assertSetup(database = INPUT_OLD_DATABASE, icon = INPUT_OLD_ICON, font = INPUT_OLD_FONT, wallpaper = INPUT_OLD_WALLPAPER)
        assertRestoreFilesRemoved()
    }

    @Test
    fun `removes drafts for a prepared journal whose Restore committed`() {
        writeRestoreJournal(context = context)
        writeFile(file = BackupRestoreFiles.liveDatabaseFile(context), content = INPUT_NEW_DATABASE)
        val inputDraftFile: File = createWallpaperDraftFile(directory = privateWallpaperDraftDirectory(context = context))

        recoverInterruptedBackupRestore(context = context)

        assertDatabase(content = INPUT_NEW_DATABASE)
        assertRestoreFilesRemoved()
        assertFalse(inputDraftFile.exists())
    }

    private fun writePreparedRestore() {
        writeFile(file = BackupRestoreFiles.liveDatabaseFile(context), content = INPUT_OLD_DATABASE)
        writeFile(file = BackupRestoreFiles.stagingDatabaseFile(context), content = INPUT_NEW_DATABASE)
        writeFile(file = BackupRestoreFiles.journalFile(context), content = "restore journal")
    }

    private fun writeLiveAssets(icon: String, font: String, wallpaper: String) {
        writeAssetFile(directory = BackupAssetDirectory.ICONS.liveDirectory(context), fileName = TEST_ICON_FILE_NAME, content = icon)
        writeAssetFile(directory = BackupAssetDirectory.FONTS.liveDirectory(context), fileName = TEST_FONT_FILE_NAME, content = font)
        writeAssetFile(
            directory = BackupAssetDirectory.WALLPAPERS.liveDirectory(context),
            fileName = TEST_WALLPAPER_STORED_NAME,
            content = wallpaper
        )
    }

    private fun writeStagedAssets(icon: String, font: String, wallpaper: String) {
        writeAssetFile(directory = BackupAssetDirectory.ICONS.stagingDirectory(context), fileName = TEST_ICON_FILE_NAME, content = icon)
        writeAssetFile(directory = BackupAssetDirectory.FONTS.stagingDirectory(context), fileName = TEST_FONT_FILE_NAME, content = font)
        writeAssetFile(
            directory = BackupAssetDirectory.WALLPAPERS.stagingDirectory(context),
            fileName = TEST_WALLPAPER_STORED_NAME,
            content = wallpaper
        )
    }

    private fun swapDatabase() {
        moveFile(source = BackupRestoreFiles.liveDatabaseFile(context), target = BackupRestoreFiles.asideDatabaseFile(context))
        moveFile(source = BackupRestoreFiles.stagingDatabaseFile(context), target = BackupRestoreFiles.liveDatabaseFile(context))
    }

    private fun swapAssets(absentAsides: Boolean = false) {
        BackupAssetDirectory.entries.forEach { asset ->
            if (absentAsides) {
                markAsideAbsent(aside = asset.asideDirectory(context))
            } else {
                moveFile(source = asset.liveDirectory(context), target = asset.asideDirectory(context))
            }
            moveFile(source = asset.stagingDirectory(context), target = asset.liveDirectory(context))
        }
    }

    private fun assertSetup(database: String, icon: String, font: String, wallpaper: String) {
        assertDatabase(content = database)
        assertEquals(icon, File(BackupAssetDirectory.ICONS.liveDirectory(context), TEST_ICON_FILE_NAME).readText())
        assertEquals(font, File(BackupAssetDirectory.FONTS.liveDirectory(context), TEST_FONT_FILE_NAME).readText())
        assertEquals(
            wallpaper,
            File(BackupAssetDirectory.WALLPAPERS.liveDirectory(context), TEST_WALLPAPER_STORED_NAME).readText()
        )
    }

    private fun assertDatabase(content: String) {
        assertEquals(content, BackupRestoreFiles.liveDatabaseFile(context).readText())
    }

    private fun assertRestoreFilesRemoved() {
        assertFalse(BackupRestoreFiles.journalFile(context).exists())
        assertFalse(BackupRestoreFiles.asideDatabaseFile(context).exists())
        assertFalse(BackupRestoreFiles.stagingDatabaseFile(context).exists())
        assertFalse(BackupRestoreFiles.stagingRoot(context).exists())
        BackupAssetDirectory.entries.forEach { asset ->
            assertFalse(asset.asideDirectory(context).exists())
            assertFalse(absentMarker(aside = asset.asideDirectory(context)).exists())
        }
    }
}
