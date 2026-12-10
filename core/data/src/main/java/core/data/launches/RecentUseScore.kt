package core.data.launches

import core.util.MILLIS_PER_WEEK
import kotlin.math.log2
import kotlin.math.pow

private const val RECENT_USE_HALF_LIFE_MS: Long = MILLIS_PER_WEEK

/** The half-lives between [fromEpochMs] and [toEpochMs] at the seven-day Recent use half-life, positive when [toEpochMs] is later. */
internal fun halfLivesBetween(fromEpochMs: Long, toEpochMs: Long): Double = (toEpochMs - fromEpochMs).toDouble() / RECENT_USE_HALF_LIFE_MS

/** The base-2 log of the stored score plus the half-lives between the epoch and its update. */
internal val LaunchCountRecord.recentUseRank: Double
    get() = log2(recentUseScore) + halfLivesBetween(fromEpochMs = 0L, toEpochMs = scoreUpdatedAt)

/** The total launch count of these records as one Launchable's launches. */
internal fun List<LaunchCountRecord>.combinedLaunchCount(): Int = sumOf { record -> record.launchCount }

/**
 * The combined Recent use rank of these records as one Launchable's launches: the rank of their
 * summed scores decayed to any common moment, so it equals ranking the summed decayed scores.
 * Empty records rank below every record.
 */
internal fun List<LaunchCountRecord>.combinedRecentUseRank(): Double {
    val ranks: List<Double> = map { record -> record.recentUseRank }
    val highestRank: Double = ranks.maxOrNull() ?: return Double.NEGATIVE_INFINITY
    return highestRank + log2(ranks.sumOf { rank -> 2.0.pow(rank - highestRank) })
}
