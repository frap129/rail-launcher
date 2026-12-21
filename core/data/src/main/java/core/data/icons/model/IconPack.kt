package core.data.icons.model

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.PrimaryKey

const val SYSTEM_ICON_PACK_NAME: String = "System"

/**
 * The stored Icon pack key for a choice made under the System pack. Empty, so it can never be
 * an installed Icon pack's package name.
 */
const val SYSTEM_ICON_PACK_KEY: String = ""

/** The stored Icon pack key for [packageName], or the System pack key when the System pack is active. */
fun iconPackKeyFor(packageName: String?): String = packageName ?: SYSTEM_ICON_PACK_KEY

sealed class IconPack(open val name: String, open val icon: Icon) {
    data object SystemIconPack : IconPack(SYSTEM_ICON_PACK_NAME, Icon.ApplicationIcon("com.android.egg"))

    @Entity(tableName = "icon_packs")
    data class CustomIconPack(
        override val name: String,
        @PrimaryKey @ColumnInfo(name = CustomIconPack.COLUMN_PACKAGE_NAME) val packageName: String,
        override val icon: Icon.ApplicationIcon
    ) : IconPack(name, icon) {
        companion object {
            const val COLUMN_PACKAGE_NAME: String = "package_name"
        }
    }
}

/** The installed Icon packs in the order the Icon picker lists them. */
fun Iterable<IconPack>.sortedCustomIconPacks(): List<IconPack.CustomIconPack> = filterIsInstance<IconPack.CustomIconPack>()
    .sortedWith(compareBy(String.CASE_INSENSITIVE_ORDER) { pack -> pack.name })

/** The installed Icon pack with [packageName], or the System pack when no installed pack has it. */
fun Iterable<IconPack>.selectedIconPack(packageName: String?): IconPack =
    find { pack -> pack is IconPack.CustomIconPack && pack.packageName == packageName } ?: IconPack.SystemIconPack
