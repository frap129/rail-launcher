package core.data.prefs

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.PrimaryKey
import core.data.icons.IIconRepository
import core.data.icons.model.CustomIcon
import core.data.icons.model.iconPackKeyFor
import core.data.launchables.model.LaunchableCustomIcons
import core.data.launchables.model.LaunchableIcons
import core.data.launchables.model.LaunchableNames
import core.data.launchables.withActivityAliasSwapResolvedKeys
import core.data.room.BooleanColumnDefault

/**
 * A Launchable's stored customization: its custom [name], its gallery Custom icon in [icon] and
 * whether it is Hidden. Choices made from an Icon pack are stored per pack instead, in
 * [LaunchablePackCustomIconRecord].
 */
@Entity(tableName = LaunchableCustomization.TABLE_NAME)
data class LaunchableCustomization(
    @PrimaryKey val key: String,
    val name: String? = null,
    val icon: CustomIcon.Image? = null,
    @ColumnInfo(name = COLUMN_HIDDEN, defaultValue = BooleanColumnDefault.FALSE) val isHidden: Boolean = false
) {
    companion object {
        const val TABLE_NAME: String = "launchable_customizations"
        const val COLUMN_HIDDEN: String = "hidden"
    }
}

/** The customized names by Launchable key. */
internal fun List<LaunchableCustomization>.toLaunchableNames(): LaunchableNames = LaunchableNames(
    associate { customization -> customization.key to customization.name }
)

/**
 * The Custom icons by Launchable key for the pack active while [currentIconPackPackageName] is
 * set: each customization's gallery icon, with the pack choices made under each Icon pack from
 * [packCustomIcons], asking [iconRepository] once which of the applicable Custom icons are
 * still available.
 */
internal suspend fun List<LaunchableCustomization>.toLaunchableIcons(
    packCustomIcons: List<LaunchablePackCustomIconRecord>,
    currentIconPackPackageName: String?,
    iconRepository: IIconRepository
): LaunchableIcons {
    val galleryIconsByKey: Map<String, CustomIcon.Image?> = associate { customization ->
        customization.key to customization.icon
    }
    val packIconsByKey: Map<String, Map<String, CustomIcon>> = packCustomIcons.groupBy(
        keySelector = LaunchablePackCustomIconRecord::key,
        valueTransform = { record -> record.iconPack to record.icon }
    ).mapValues { (_, packIcons) -> packIcons.toMap() }
    val keys: Set<String> = galleryIconsByKey.keys + packIconsByKey.keys
    val icons: LaunchableIcons = LaunchableIcons(
        iconsByKey = keys.associateWith { key ->
            LaunchableCustomIcons(
                galleryIcon = galleryIconsByKey[key],
                packIconsByPack = packIconsByKey[key].orEmpty()
            )
        },
        currentIconPackKey = iconPackKeyFor(packageName = currentIconPackPackageName),
        availableCustomIcons = emptySet()
    )
    return icons.copy(availableCustomIcons = iconRepository.getAvailableCustomIcons(customIcons = icons.applicableCustomIcons))
}

/**
 * These customizations with each stored key in [resolutions] replaced by its resolved key. When
 * both the stored key and the resolved key have a row, the resolved key's row wins entirely.
 */
internal fun List<LaunchableCustomization>.withActivityAliasSwapResolvedKeys(
    resolutions: Map<String, String>
): List<LaunchableCustomization> = withActivityAliasSwapResolvedKeys(
    resolutions = resolutions,
    keyOf = LaunchableCustomization::key,
    merge = { current, _, resolvedKey -> current.copy(key = resolvedKey) }
)

/** The keys of the Hidden apps. */
internal fun List<LaunchableCustomization>.toHiddenKeys(): Set<String> =
    filter { customization -> customization.isHidden }.mapTo(mutableSetOf(), LaunchableCustomization::key)
