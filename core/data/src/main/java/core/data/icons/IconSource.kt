package core.data.icons

import android.content.ComponentName
import android.content.Context
import android.content.pm.LauncherApps
import android.content.pm.ShortcutInfo
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.drawable.AdaptiveIconDrawable
import android.graphics.drawable.BitmapDrawable
import android.graphics.drawable.Drawable
import android.os.UserHandle
import androidx.core.content.ContextCompat
import core.data.icons.model.Icon
import core.data.icons.model.IconShape
import core.data.icons.model.toCustomIcon
import core.data.icons.model.unwrapShaped
import core.data.profiles.IProfileSource
import core.data.shortcuts.SHORTCUT_RESOLVE_FLAGS
import core.data.shortcuts.ShortcutKey
import core.util.resolveIconPack
import java.io.File

internal sealed interface IconSource {
    /** The key Coil stores this icon's image under; it changes with the App update time. */
    val cacheKey: String

    /** The icon's identity across App updates, which the Home icon cache keys its stored bitmaps on. */
    val identity: String get() = cacheKey

    fun loadDrawable(context: Context): Drawable?
}

private class RailIconSource(private val resId: Int) : IconSource {
    override val cacheKey: String = "rail:$resId"

    override fun loadDrawable(context: Context): Drawable? = ContextCompat.getDrawable(context, resId)
}

/** An App's launcher activity icon: [rawDrawable] when the Home icon cache already holds it, else the system's. */
private class ActivityIconSource(
    private val icon: Icon.ActivityIcon,
    private val profile: UserHandle?,
    private val profileSource: IProfileSource?,
    private val rawDrawable: Drawable?
) : IconSource {
    override val identity: String = "activity:${icon.componentName.flattenToString()}"
    override val cacheKey: String = "$identity:${icon.lastUpdateTime}"

    override fun loadDrawable(context: Context): Drawable? = rawDrawable ?: if (profile != null && profileSource != null) {
        profileSource.activityIcon(componentName = icon.componentName, user = profile)
    } else {
        context.packageManager.getActivityIcon(icon.componentName)
    }
}

private class ApplicationIconSource(
    private val packageName: String,
    private val profile: UserHandle?,
    private val profileSource: IProfileSource?
) : IconSource {
    override val cacheKey: String = "application:$packageName"

    override fun loadDrawable(context: Context): Drawable? = if (profile != null && profileSource != null) {
        profileSource.applicationIcon(packageName = packageName, user = profile)
    } else {
        context.packageManager.getApplicationIcon(packageName)
    }
}

private class PackIconSource(private val componentName: ComponentName, private val packPackageName: String, private val resId: Int) :
    IconSource {
    override val cacheKey: String = "pack:$packPackageName:${componentName.flattenToString()}:$resId"

    override fun loadDrawable(context: Context): Drawable? =
        resolveIconPack(context = context, packPackageName = packPackageName)?.getDrawable(resId = resId)
}

private class PackDrawableIconSource(private val icon: Icon.PackDrawableIcon) : IconSource {
    override val cacheKey: String = icon.toCustomIcon().format()

    override fun loadDrawable(context: Context): Drawable? = runCatching {
        resolveIconPack(context = context, packPackageName = icon.packPackageName)?.getDrawable(drawableName = icon.drawableName)
    }.getOrNull()
}

private class ImageIconSource(private val icon: Icon.ImageIcon, private val iconShape: IconShape) : IconSource {
    override val cacheKey: String = icon.toCustomIcon().format()

    override fun loadDrawable(context: Context): Drawable? {
        val file: File = iconImageFile(context = context, fileName = icon.fileName)?.takeIf { candidate -> candidate.isFile } ?: return null
        val bitmap: Bitmap? = BitmapFactory.decodeFile(file.absolutePath, BitmapFactory.Options().apply { inScaled = false })
        return bitmap?.let { decoded -> ShapeMaskedDrawable(BitmapDrawable(context.resources, decoded), iconShape) }
    }
}

private class FolderIconSource(private val shade: Int, private val iconShape: IconShape) : IconSource {
    override val cacheKey: String = "folder:$shade"

    override fun loadDrawable(context: Context): Drawable = FolderIconDrawable(context = context, shade = shade, iconShape = iconShape)
}

private class ShapedIconSource(
    private val icon: Icon,
    private val shape: IconShape,
    profileSource: IProfileSource?,
    profile: UserHandle?,
    rawDrawable: Drawable?
) : IconSource {
    private val source: IconSource =
        icon.toSource(profileSource = profileSource, profile = profile, iconShape = shape, rawDrawable = rawDrawable)
    override val cacheKey: String = "${source.cacheKey}:shape:${shape.name}"

    override fun loadDrawable(context: Context): Drawable? {
        val drawable: Drawable = source.loadDrawable(context) ?: return null
        // A Folder draws its own tile in the shape and a gallery image already clips to it.
        return if (icon is Icon.FolderIcon || icon is Icon.ImageIcon) {
            drawable
        } else {
            ShapeMaskedDrawable(icon = drawable, iconShape = shape)
        }
    }
}

private class ReshapedIconSource(
    private val icon: Icon,
    private val shape: IconShape,
    profileSource: IProfileSource?,
    profile: UserHandle?,
    rawDrawable: Drawable?
) : IconSource {
    private val source: IconSource =
        icon.toSource(profileSource = profileSource, profile = profile, iconShape = shape, rawDrawable = rawDrawable)
    override val cacheKey: String = "${source.cacheKey}:reshape:${shape.name}"

    override fun loadDrawable(context: Context): Drawable? {
        val drawable: Drawable = source.loadDrawable(context) ?: return null
        // An adaptive icon is clipped to the same mask a plate follows, never plated;
        // a non-adaptive one is scaled onto its tinted plate in that mask.
        return if (drawable is AdaptiveIconDrawable) {
            ShapeMaskedDrawable(icon = drawable, iconShape = shape)
        } else {
            ReshapedIconDrawable(icon = drawable, iconShape = shape, plateColor = drawable.dominantColor())
        }
    }
}

private class DotIconSource(private val icon: Icon.DotIcon, profileSource: IProfileSource?, profile: UserHandle?, rawDrawable: Drawable?) :
    IconSource {
    private val source: IconSource = icon.icon.toSource(profileSource = profileSource, profile = profile, rawDrawable = rawDrawable)
    private val dotToken: String = when (icon) {
        is Icon.DotIcon.DominantDotIcon -> ":dot:dominant"
        is Icon.DotIcon.AccentDotIcon -> ":dot:accent:${icon.accentColorArgb}"
    }
    override val cacheKey: String = "${source.cacheKey}$dotToken"

    override fun loadDrawable(context: Context): Drawable? {
        val drawable: Drawable = source.loadDrawable(context) ?: return null
        val color: Int = when (icon) {
            is Icon.DotIcon.DominantDotIcon -> drawable.dominantColor()
            is Icon.DotIcon.AccentDotIcon -> icon.accentColorArgb
        }
        return DotIconDrawable(icon = drawable, color = color)
    }
}

private class ProfileIconSource(
    private val icon: Icon,
    private val profile: UserHandle,
    profileSource: IProfileSource?,
    rawDrawable: Drawable?
) : IconSource {
    private val source: IconSource = icon.toSource(profileSource = profileSource, profile = profile, rawDrawable = rawDrawable)
    override val identity: String = "${source.identity}:profile:$profile"
    override val cacheKey: String = "${source.cacheKey}:profile:$profile"

    override fun loadDrawable(context: Context): Drawable? {
        val iconDrawable: Drawable = source.loadDrawable(context) ?: return null
        return iconDrawable.badgedFor(packageManager = context.packageManager, user = profile) ?: iconDrawable
    }
}

private class ShortcutIconSource(private val packageName: String, private val shortcutId: String, private val profile: UserHandle) :
    IconSource {
    override val cacheKey: String = ShortcutKey(packageName = packageName, id = shortcutId, profile = profile).format()

    override fun loadDrawable(context: Context): Drawable? {
        val launcherApps: LauncherApps = context.getSystemService(LauncherApps::class.java)
        val shortcutIcon: Drawable? = runCatching {
            val shortcutInfo: ShortcutInfo? = launcherApps.getShortcuts(
                LauncherApps.ShortcutQuery().apply {
                    setPackage(packageName)
                    setQueryFlags(SHORTCUT_RESOLVE_FLAGS)
                    setShortcutIds(listOf(shortcutId))
                },
                profile
            )?.firstOrNull { shortcut -> shortcut.id == shortcutId }
            shortcutInfo?.let { info -> launcherApps.getShortcutIconDrawable(info, context.resources.displayMetrics.densityDpi) }
        }.getOrNull()
        if (shortcutIcon != null) {
            return shortcutIcon
        }
        return runCatching {
            launcherApps.getApplicationInfo(packageName, 0, profile).let { appInfo ->
                context.packageManager.getApplicationIcon(appInfo)
            }
        }.getOrNull()
    }
}

/**
 * This icon's source. [rawDrawable], when given, is the raw App icon the Home icon cache read for
 * the Activity icon under any shape and badge, which then draws over it instead of loading it.
 */
internal fun Icon.toSource(
    profileSource: IProfileSource? = null,
    profile: UserHandle? = null,
    iconShape: IconShape = IconShape.SYSTEM_DEFAULT,
    rawDrawable: Drawable? = null
): IconSource = when (this) {
    is Icon.ActivityIcon -> ActivityIconSource(icon = this, profile = profile, profileSource = profileSource, rawDrawable = rawDrawable)

    is Icon.ApplicationIcon -> ApplicationIconSource(packageName = packageName, profile = profile, profileSource = profileSource)

    is Icon.FolderIcon -> FolderIconSource(shade = shade, iconShape = iconShape)

    is Icon.ImageIcon -> ImageIconSource(icon = this, iconShape = iconShape)

    is Icon.PackIcon -> PackIconSource(componentName, packPackageName, resId)

    is Icon.PackDrawableIcon -> PackDrawableIconSource(icon = this)

    is Icon.DotIcon -> DotIconSource(icon = this, profileSource = profileSource, profile = profile, rawDrawable = rawDrawable)

    is Icon.ProfileIcon -> ProfileIconSource(icon = icon, profile = this.profile, profileSource = profileSource, rawDrawable = rawDrawable)

    is Icon.RailIcon -> RailIconSource(resId)

    is Icon.ReshapedIcon ->
        ReshapedIconSource(icon = icon, shape = shape, profileSource = profileSource, profile = profile, rawDrawable = rawDrawable)

    is Icon.ShapedIcon ->
        ShapedIconSource(icon = icon, shape = shape, profileSource = profileSource, profile = profile, rawDrawable = rawDrawable)

    is Icon.ShortcutIcon -> ShortcutIconSource(packageName = packageName, shortcutId = shortcutId, profile = this.profile)
}

/**
 * The identity across App updates of the raw icon under this icon's shape: what the Home icon cache
 * keys its stored icons and revalidations on.
 */
val Icon.identity: String get() = unwrapShaped().toSource().identity
