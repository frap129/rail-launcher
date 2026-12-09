package core.data.launchables.model

import core.data.icons.IIconRepository
import core.data.icons.model.CustomIcon
import core.data.icons.model.Icon
import core.data.icons.model.badgedFor
import core.data.profiles.ProfileInfo

/** A Launchable's Custom icons: its gallery icon and the pack choices made under each Icon pack. */
data class LaunchableCustomIcons(val galleryIcon: CustomIcon.Image?, val packIconsByPack: Map<String, CustomIcon>) {
    /** The Custom icons that can draw under [iconPackKey]: its choice for that pack, then its gallery icon. */
    internal fun applicableFor(iconPackKey: String): List<CustomIcon> = listOfNotNull(packIconsByPack[iconPackKey], galleryIcon)
}

/** Custom icons by Launchable key for the Icon pack [currentIconPackKey], before their availability is known. */
data class CustomIconChoices(private val iconsByKey: Map<String, LaunchableCustomIcons>, private val currentIconPackKey: String) {
    /** Every key's Custom icons that can draw under the current Icon pack. */
    val applicableCustomIcons: Set<CustomIcon>
        get() = iconsByKey.values.flatMapTo(mutableSetOf()) { customIcons -> customIcons.applicableFor(currentIconPackKey) }

    /** These choices resolved with [availableCustomIcons], the applicable Custom icons still available. */
    fun withAvailableCustomIcons(availableCustomIcons: Set<CustomIcon>): LaunchableIcons = LaunchableIcons(
        iconsByKey = iconsByKey,
        currentIconPackKey = currentIconPackKey,
        availableCustomIcons = availableCustomIcons
    )
}

/** [choices] resolved with the applicable Custom icons this repository finds still available, asked once for all keys. */
suspend fun IIconRepository.resolveLaunchableIcons(choices: CustomIconChoices): LaunchableIcons =
    choices.withAvailableCustomIcons(availableCustomIcons = getAvailableCustomIcons(customIcons = choices.applicableCustomIcons))

/**
 * Custom icons by Launchable key, resolved for the Icon pack [currentIconPackKey], with the
 * applicable Custom icons found still available in [availableCustomIcons].
 */
data class LaunchableIcons(
    private val iconsByKey: Map<String, LaunchableCustomIcons>,
    internal val currentIconPackKey: String,
    internal val availableCustomIcons: Set<CustomIcon>
) {
    operator fun get(key: String): LaunchableCustomIcons? = iconsByKey[key]
}

/**
 * The icon [key]'s applicable Custom icon resolves to for the Icon pack this holds — its choice
 * for that pack, including a System pack choice while the System pack is active, then its
 * gallery icon, whichever is available first — badged for [profile] when it is not null, or null
 * when there is none or every applicable one is gone.
 */
fun LaunchableIcons.resolveCustomIcon(key: String, profile: ProfileInfo? = null): Icon? {
    val customIcon: CustomIcon = this[key]
        ?.applicableFor(currentIconPackKey)
        ?.firstOrNull { icon -> icon in availableCustomIcons }
        ?: return null
    val icon: Icon = customIcon.toIcon()
    return if (profile == null) icon else icon.badgedFor(profile = profile)
}
