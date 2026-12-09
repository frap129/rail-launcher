package core.data.icons

import android.graphics.Bitmap
import kotlinx.coroutines.flow.StateFlow

/**
 * An App's raw icon as the Home icon cache stores it: [bitmap] holds a non-adaptive icon as drawn,
 * or, when [isAdaptive], an adaptive icon's layers unmasked over its whole bounds, so any Icon
 * shape can clip it when it draws.
 */
data class HomeIcon(val bitmap: Bitmap, val isAdaptive: Boolean)

/**
 * The raw App icons Rail keeps on disk for every icon it draws, keyed by [HomeIconCacheKey], so an
 * icon draws without loading its App's resources. Icon shape, Reshape old icons and Dots draw over
 * the stored icon and never take part in its key. The icons live in Rail's cache directory, which
 * Android cloud backup and device transfer never carry.
 */
interface IHomeIconCache {
    /** The stored icon for [key], or null when none is stored or it cannot be read. */
    suspend fun read(key: HomeIconCacheKey): HomeIcon?

    /** Stores [icon] as [key]'s icon, replacing the icon's earlier versions. */
    suspend fun write(key: HomeIconCacheKey, icon: HomeIcon)

    /** Removes every stored icon of [packageName]. */
    suspend fun evict(packageName: String)

    /**
     * How often a revalidation replaced each icon's stored bitmap in this process, by icon
     * identity. A change means every size of that icon must load its bitmap again, so Coil's
     * memory key and the icons on screen follow this one signal.
     */
    val generations: StateFlow<Map<String, Long>>

    /** The revalidation generation of [identity], for callers that only need its current value. */
    fun generation(identity: String): Long

    /**
     * Claims [key]'s one background revalidation until the next configuration change that can alter
     * system icons, returning whether it was unclaimed.
     */
    fun claimRevalidation(key: HomeIconCacheKey): Boolean

    /**
     * How many configuration changes that can alter system icons (night mode, locale, or the
     * system's resources and overlays) this process has seen. Each one releases every revalidation
     * claim and joins Coil's memory key, so every icon drawn after it is read and revalidated again.
     */
    val configurationGeneration: Long
}
