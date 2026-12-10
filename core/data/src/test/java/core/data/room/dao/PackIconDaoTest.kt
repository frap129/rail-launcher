package core.data.room.dao

import android.content.ComponentName
import core.data.icons.model.Icon
import core.data.testing.InMemoryDatabaseTest
import core.data.testing.SECOND_ICON_PACK_PACKAGE
import core.data.testing.TEST_ICON_PACK_PACKAGE
import org.junit.Assert.assertEquals
import org.junit.Test

private const val APP_PACKAGE_NAME: String = "com.example.app"
private const val PREFIXED_PACKAGE_NAME: String = "com.example.app.extra"
private const val OTHER_PACKAGE_NAME: String = "com.example.other"
private const val UNREAD_ICON_PACK_PACKAGE: String = "com.example.unreadiconpack"

class PackIconDaoTest : InMemoryDatabaseTest() {
    @Test
    fun `getAllForPackages reads only the given packs' icons for components of the given packages`() = databaseTest {
        // Arrange
        val dao: PackIconDao = database.getPackIconDao()
        val inputAppIcon: Icon.PackIcon = packIcon(packageName = APP_PACKAGE_NAME, packPackageName = TEST_ICON_PACK_PACKAGE, resId = 1)
        val inputOtherPackAppIcon: Icon.PackIcon =
            packIcon(packageName = APP_PACKAGE_NAME, packPackageName = SECOND_ICON_PACK_PACKAGE, resId = 2)
        dao.insertAll(
            listOf(
                inputAppIcon,
                inputOtherPackAppIcon,
                packIcon(packageName = PREFIXED_PACKAGE_NAME, packPackageName = TEST_ICON_PACK_PACKAGE, resId = 3),
                packIcon(packageName = OTHER_PACKAGE_NAME, packPackageName = TEST_ICON_PACK_PACKAGE, resId = 4),
                packIcon(packageName = APP_PACKAGE_NAME, packPackageName = UNREAD_ICON_PACK_PACKAGE, resId = 5)
            )
        )

        // Act
        val actualIcons: List<Icon.PackIcon> = dao.getAllForPackages(
            packPackageNames = listOf(TEST_ICON_PACK_PACKAGE, SECOND_ICON_PACK_PACKAGE),
            componentPackageNames = listOf(APP_PACKAGE_NAME)
        )

        // Assert
        assertEquals(setOf(inputAppIcon, inputOtherPackAppIcon), actualIcons.toSet())
    }

    private fun packIcon(packageName: String, packPackageName: String, resId: Int): Icon.PackIcon = Icon.PackIcon(
        componentName = ComponentName(packageName, "$packageName.MainActivity"),
        packPackageName = packPackageName,
        resId = resId
    )
}
