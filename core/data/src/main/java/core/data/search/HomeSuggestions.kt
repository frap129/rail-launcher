package core.data.search

import core.data.folders.Folder
import core.data.launchables.LaunchableState
import core.data.launchables.launchCountsByResolvedKey
import core.data.launchables.model.Launchable
import core.data.launchables.model.RailLaunchable
import core.data.launchables.resolvedKey
import core.data.launches.LaunchCountRecord
import core.data.launches.combinedLaunchCount
import core.data.popups.PopupItem

/** The Favorites plus Home suggestions Home aims for. */
const val HOME_ROW_TARGET: Int = 8

/** The Launch count a Launchable needs to be a Home suggestion. */
const val HOME_SUGGESTION_MINIMUM_LAUNCH_COUNT: Int = 3

/** The Recent use score, decayed to now, a Launchable needs to be a Home suggestion: about one launch today. */
const val HOME_SUGGESTION_MINIMUM_RECENT_USE_SCORE: Double = 1.0

/** How many times the median Favorite's Recent use score the top candidate's must reach to add one row over the target. */
const val HOME_OVER_TARGET_SCORE_FACTOR: Int = 2

/**
 * The Home suggestions shown below [favorites]: Launchables with at least [HOME_SUGGESTION_MINIMUM_LAUNCH_COUNT] launches and a
 * Recent use score at [nowEpochMs] of at least [HOME_SUGGESTION_MINIMUM_RECENT_USE_SCORE], so an App not opened for two to three
 * weeks drops off. Highest score first, they fill Home up to [HOME_ROW_TARGET] rows. One more row is allowed when the median
 * Favorite's score is above zero and the top candidate's score is at least [HOME_OVER_TARGET_SCORE_FACTOR] times it, so with no
 * Favorites, or a median of zero, there is no extra row; a Favorite with no launch record counts as scoring zero. The keys
 * [homeSuggestionExcludedKeys] returns and keys [suggestibleLaunchableFor] rejects are left out. Rail itself and the private Apps
 * of a Locked Private Space never reach the Launchable State, so their keys resolve to no Launchable here.
 */
fun LaunchableState.homeSuggestions(
    favorites: List<Launchable>,
    launchCounts: List<LaunchCountRecord>,
    folderMembers: Map<String, List<PopupItem>>,
    stoppedKeys: Set<String>,
    nowEpochMs: Long
): List<Launchable> {
    val recordsByResolvedKey: Map<String, List<LaunchCountRecord>> =
        launchCountsByResolvedKey(launchCounts = launchCounts)
    val excludedKeys: Set<String> =
        homeSuggestionExcludedKeys(favorites = favorites, folderMembers = folderMembers, stoppedKeys = stoppedKeys)
            .mapTo(mutableSetOf()) { key -> resolvedKey(key = key) }
    val candidates: List<Pair<Launchable, Double>> = launchCounts
        .asSequence()
        .mapNotNull { record -> suggestibleLaunchableFor(key = record.key) }
        .filterNot { launchable -> launchable.key in excludedKeys }
        .map { launchable ->
            val records: List<LaunchCountRecord> = recordsByResolvedKey[launchable.key].orEmpty()
            val launchCount: Int = records.combinedLaunchCount()
            val score: Double = records.sumOf { record -> record.recentUseScoreAt(nowEpochMs = nowEpochMs) }
            launchable to score.takeIf { launchCount >= HOME_SUGGESTION_MINIMUM_LAUNCH_COUNT }
        }
        .mapNotNull { (launchable, score) -> score?.let { launchable to it } }
        .filter { (_, score) -> score >= HOME_SUGGESTION_MINIMUM_RECENT_USE_SCORE }
        .distinctBy { (launchable, _) -> launchable.key }
        .sortedWith(compareByDescending<Pair<Launchable, Double>> { (_, score) -> score }.thenBy { (launchable, _) -> launchable.name })
        .toList()
    val topScore: Double = candidates.firstOrNull()?.second ?: return emptyList()
    val medianFavoriteScore: Double = favorites
        .map { favorite ->
            recordsByResolvedKey[favorite.key]?.sumOf { record -> record.recentUseScoreAt(nowEpochMs = nowEpochMs) } ?: 0.0
        }
        .median() ?: 0.0
    val extraRows: Int = if (medianFavoriteScore > 0.0 && topScore >= HOME_OVER_TARGET_SCORE_FACTOR * medianFavoriteScore) {
        1
    } else {
        0
    }
    val rows: Int = (HOME_ROW_TARGET - favorites.size).coerceAtLeast(0) + extraRows
    return candidates.take(rows).map { (launchable, _) -> launchable }
}

/**
 * The keys Home never suggests: the [favorites], the Apps of the Folders among them, whose items are
 * in [folderMembers] keyed by the Folder key, and the [stoppedKeys] the user chose Stop suggesting for.
 */
fun homeSuggestionExcludedKeys(
    favorites: List<Launchable>,
    folderMembers: Map<String, List<PopupItem>>,
    stoppedKeys: Set<String>
): Set<String> {
    val memberKeys: List<String> = favorites.flatMap { favorite -> folderMembers[favorite.key].orEmpty() }
        .map { item -> item.launchable.key }
    return favorites.mapTo((memberKeys + stoppedKeys).toMutableSet()) { favorite -> favorite.key }
}

private fun List<Double>.median(): Double? {
    if (isEmpty()) {
        return null
    }
    val sortedScores: List<Double> = sorted()
    val middle: Int = size / 2
    return if (size % 2 == 0) (sortedScores[middle - 1] + sortedScores[middle]) / 2 else sortedScores[middle]
}

/** The Launchable stored under [key] unless it is a Hidden app, Paused, a Folder or one of Rail's built-in Launchables. */
fun LaunchableState.suggestibleLaunchableFor(key: String): Launchable? = visibleLaunchableFor(key = key)?.takeUnless { launchable ->
    launchable.isPaused || launchable is Folder || launchable is RailLaunchable
}
