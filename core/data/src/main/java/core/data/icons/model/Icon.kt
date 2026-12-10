package core.data.icons.model

import android.content.ComponentName
import android.os.UserHandle
import androidx.room.ColumnInfo
import androidx.room.Entity
import core.data.profiles.ProfileInfo

/**
 * The update time of an App icon whose caller reads none, as App Widget host icons do: an icon
 * that carries it never takes part in the Home icon cache.
 */
const val UNKNOWN_APP_UPDATE_TIME: Long = 0L

sealed class Icon {
    data class RailIcon(val resId: Int) : Icon()

    /** The launcher activity icon of [componentName] from the App package updated at [lastUpdateTime], or [UNKNOWN_APP_UPDATE_TIME]. */
    data class ActivityIcon(val componentName: ComponentName, val lastUpdateTime: Long) : Icon()

    data class ApplicationIcon(val packageName: String) : Icon()

    data class ShortcutIcon(val packageName: String, val shortcutId: String, val profile: UserHandle) : Icon()

    /** A Rail-drawn Folder icon in one of three accent shades. */
    data class FolderIcon(val shade: Int) : Icon()

    /** A drawable from an icon pack, stored by name so a pack update can keep it. */
    data class PackDrawableIcon(val packPackageName: String, val drawableName: String) : Icon()

    /** A gallery image file in Rail's private icons directory, drawn clipped to the system icon mask. */
    data class ImageIcon(val fileName: String) : Icon()

    /** [icon] carrying the system badge of a non-personal [profile]. */
    data class ProfileIcon(val icon: Icon, val profile: UserHandle) : Icon()

    /** [icon] drawn clipped to [shape]. */
    data class ShapedIcon(val icon: Icon, val shape: IconShape) : Icon()

    /** A non-adaptive App, Icon pack or Shortcut [icon] fitted onto a tinted plate in [shape] by Reshape old icons. */
    data class ReshapedIcon(val icon: Icon, val shape: IconShape) : Icon()

    /** [icon] drawn as a coloured dot by the Dots Icon style, in its dominant colour or a resolved Accent colour. */
    sealed class DotIcon : Icon() {
        /** The icon the dot replaces. */
        abstract val icon: Icon

        /** [icon] drawn as a dot in its dominant colour by the Dots Icon style. */
        data class DominantDotIcon(override val icon: Icon) : DotIcon()

        /** [icon] drawn as a dot in the resolved Accent colour [accentColorArgb] by the Dots Icon style. */
        data class AccentDotIcon(override val icon: Icon, val accentColorArgb: Int) : DotIcon()
    }

    @Entity(
        tableName = "icons",
        primaryKeys = [PackIcon.COLUMN_COMPONENT_NAME, PackIcon.COLUMN_PACK_PACKAGE_NAME]
    )
    data class PackIcon(
        @ColumnInfo(name = PackIcon.COLUMN_COMPONENT_NAME) val componentName: ComponentName,
        @ColumnInfo(name = PackIcon.COLUMN_PACK_PACKAGE_NAME) val packPackageName: String,
        @ColumnInfo(name = PackIcon.COLUMN_RES_ID) val resId: Int
    ) : Icon() {
        companion object {
            const val COLUMN_COMPONENT_NAME: String = "component_name"
            const val COLUMN_PACK_PACKAGE_NAME: String = "pack_package_name"
            const val COLUMN_RES_ID: String = "res_id"
        }
    }
}

/**
 * This icon with every [Icon.ShapedIcon], [Icon.ReshapedIcon] and [Icon.DotIcon] wrapper removed,
 * keeping a Profile badge around the result: the raw icon under its shape or dot. The one unwrap
 * walk the cache key and pack-drawable readings share, so they cannot disagree about what an icon
 * under a shape is.
 */
internal fun Icon.unwrapShaped(): Icon = when (this) {
    is Icon.ShapedIcon -> icon.unwrapShaped()
    is Icon.ReshapedIcon -> icon.unwrapShaped()
    is Icon.DotIcon -> icon.unwrapShaped()
    is Icon.ProfileIcon -> Icon.ProfileIcon(icon = icon.unwrapShaped(), profile = profile)
    else -> this
}

/**
 * This icon drawn in [iconAppearance]: the Dots Icon style wraps every icon, Rail icons included,
 * in a dot; otherwise the system default leaves it unchanged unless Reshape old icons fits a
 * non-adaptive App, Icon pack or Shortcut icon onto a tinted plate in that shape, and any other
 * shape wraps it only, so a Profile badge stays outside the shape or dot. Folder and gallery
 * icons are clipped only, never plated, and built-in Rail icons are returned unchanged.
 */
fun Icon.shapedFor(iconAppearance: IconAppearance): Icon = when (this) {
    is Icon.ShapedIcon -> icon.shapedFor(iconAppearance = iconAppearance)

    is Icon.ReshapedIcon -> icon.shapedFor(iconAppearance = iconAppearance)

    is Icon.DotIcon -> icon.shapedFor(iconAppearance = iconAppearance)

    is Icon.ProfileIcon -> icon.shapedFor(iconAppearance = iconAppearance)
        .takeIf { shapedIcon -> shapedIcon !== icon }
        ?.let { shapedIcon -> Icon.ProfileIcon(icon = shapedIcon, profile = profile) } ?: this

    else -> if (iconAppearance.style == IconStyle.DOTS) {
        dottedFor(iconAppearance = iconAppearance)
    } else {
        when (this) {
            is Icon.RailIcon -> this

            is Icon.FolderIcon, is Icon.ImageIcon -> if (iconAppearance.shape == IconShape.SYSTEM_DEFAULT) {
                this
            } else {
                Icon.ShapedIcon(icon = this, shape = iconAppearance.shape)
            }

            else -> when {
                iconAppearance.reshapeOldIcons -> Icon.ReshapedIcon(icon = this, shape = iconAppearance.shape)
                iconAppearance.shape == IconShape.SYSTEM_DEFAULT -> this
                else -> Icon.ShapedIcon(icon = this, shape = iconAppearance.shape)
            }
        }
    }
}

/** This icon as a dot in [iconAppearance]: an Accent colour dot carries its appearance's Accent colour. */
private fun Icon.dottedFor(iconAppearance: IconAppearance): Icon.DotIcon =
    when (val dotAppearance: DotAppearance = iconAppearance.dotAppearance) {
        is DotAppearance.Accent -> Icon.DotIcon.AccentDotIcon(icon = this, accentColorArgb = dotAppearance.accentColorArgb)
        DotAppearance.Dominant -> Icon.DotIcon.DominantDotIcon(icon = this)
    }

/**
 * This icon as a pack drawable, unwrapping any [Icon.ShapedIcon], [Icon.ReshapedIcon] or
 * [Icon.DotIcon], or null when it is not one.
 */
val Icon.packDrawableIconOrNull: Icon.PackDrawableIcon?
    get() = unwrapShaped() as? Icon.PackDrawableIcon

/** The drawable name of this icon as a pack drawable, unwrapping any [Icon.ShapedIcon], or null when it is not one. */
val Icon.packDrawableNameOrNull: String?
    get() = packDrawableIconOrNull?.drawableName

/** The system-badged form of this icon for [profile], or this icon for the personal Profile. */
fun Icon.badgedFor(profile: ProfileInfo): Icon =
    if (profile.kind.isPersonal) this else Icon.ProfileIcon(icon = this, profile = profile.user)

/** The Activity icon of [componentName], badged for [profile]: what an App without a pack or Custom icon shows. */
fun activityIconFor(componentName: ComponentName, profile: ProfileInfo, lastUpdateTime: Long): Icon =
    Icon.ActivityIcon(componentName = componentName, lastUpdateTime = lastUpdateTime).badgedFor(profile = profile)
