package core.data.icons.model

import org.junit.Assert.assertEquals
import org.junit.Test

private const val INPUT_PACK_PACKAGE: String = "com.example.pack"
private const val INPUT_OTHER_PACK_PACKAGE: String = "com.example.other"

class IconPackTest {
    private val inputCustomPack: IconPack.CustomIconPack = IconPack.CustomIconPack(
        name = "Pack",
        packageName = INPUT_PACK_PACKAGE,
        icon = Icon.ApplicationIcon(packageName = INPUT_PACK_PACKAGE)
    )

    @Test
    fun `selects the installed Icon pack matching the package name`() {
        val inputPacks: Set<IconPack> = setOf(
            IconPack.SystemIconPack,
            inputCustomPack,
            IconPack.CustomIconPack(
                name = "Other",
                packageName = INPUT_OTHER_PACK_PACKAGE,
                icon = Icon.ApplicationIcon(packageName = INPUT_OTHER_PACK_PACKAGE)
            )
        )

        val actualPack: IconPack = inputPacks.selectedIconPack(packageName = INPUT_PACK_PACKAGE)

        assertEquals(inputCustomPack, actualPack)
    }

    @Test
    fun `selects the System pack when no installed Icon pack has the package name`() {
        val inputPacks: Set<IconPack> = setOf(IconPack.SystemIconPack, inputCustomPack)

        val actualPack: IconPack = inputPacks.selectedIconPack(packageName = "com.example.missing")

        assertEquals(IconPack.SystemIconPack, actualPack)
    }

    @Test
    fun `selects the System pack when no package is stored`() {
        val inputPacks: Set<IconPack> = setOf(IconPack.SystemIconPack, inputCustomPack)

        val actualPack: IconPack = inputPacks.selectedIconPack(packageName = null)

        assertEquals(IconPack.SystemIconPack, actualPack)
    }
}
