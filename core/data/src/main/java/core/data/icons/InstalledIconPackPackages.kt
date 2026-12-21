package core.data.icons

import core.data.icons.model.IconPack
import kotlinx.coroutines.CancellationException
import timber.log.Timber

/** The package names of the installed custom Icon packs in this set. */
internal fun Set<IconPack>.installedIconPackPackages(): Set<String> =
    filterIsInstance<IconPack.CustomIconPack>().mapTo(mutableSetOf()) { pack -> pack.packageName }

/** The package names of the installed Icon packs right now, or null when the system could not be read. */
internal suspend fun IIconRepository.readInstalledIconPackPackages(): Set<String>? = try {
    getInstalledIconPacks().installedIconPackPackages()
} catch (exception: CancellationException) {
    throw exception
} catch (exception: Exception) {
    Timber.w(exception, "Could not read the installed Icon packs")
    null
}
