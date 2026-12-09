package core.data.icons

import android.content.ComponentName
import core.data.apps.model.App
import core.data.icons.model.Icon
import core.data.search.SearchMatchTier
import core.data.search.tierFor
import core.util.normalizedWordsForSearch

/** The shortest name word that may match a drawable-name word by name, unless the whole name matches exactly. */
internal const val MIN_SUGGESTION_WORD_LENGTH: Int = 3

/** The most name-similar Suggested icons: the App name tier's cap, and the cap on Shortcut and Folder label suggestions. */
internal const val MAX_NAME_SUGGESTIONS: Int = 12

/** One drawable [packPackageName] offers as a Suggested icon, with the component its appfilter entry maps when known. */
internal data class SuggestedIconCandidate(val packPackageName: String, val drawableName: String, val componentName: ComponentName? = null)

/** The match strength of a [SuggestedIconCandidate] for an App, strongest first. */
private enum class SuggestedIconTier {
    ExactComponent,
    Package,
    NameSimilarity
}

/** How closely a drawable name matches a name: an exact name first, then more matched words, then stronger word matches. */
internal data class NameSimilarity(
    val isExactName: Boolean,
    val matchedWordCount: Int,
    val exactWordCount: Int,
    val weakestMatchTier: SearchMatchTier,
    val drawableWordCount: Int,
    val drawableNameLength: Int
)

/** A [SuggestedIconCandidate] at its [tier], with its [nameSimilarity] when it matched by name alone. */
private data class RankedSuggestedIcon(
    val tier: SuggestedIconTier,
    val candidate: SuggestedIconCandidate,
    val nameSimilarity: NameSimilarity? = null
)

/**
 * The Suggested icons for [app] among [candidates], strongest match first: drawables whose appfilter
 * entry maps [App.componentName] exactly, then those mapping another component of [App.packageName],
 * then those whose drawable name is similar to [App.name] under the Search normalization. A drawable
 * a pack offers under several tiers appears once, at its strongest tier, the name-similarity tier is
 * capped at [MAX_NAME_SUGGESTIONS], and candidates in one tier keep the order [candidates] gives
 * them. The first icon is the best suggestion, which Auto-fill (rail-e0l.8) reads for an uncovered App.
 */
internal fun rankSuggestedIcons(app: App, candidates: List<SuggestedIconCandidate>): List<Icon.PackDrawableIcon> {
    // Only a candidate without a mapped component needs the App name's words.
    val appWords: List<String> by lazy { suggestionWordsFor(name = app.name) }
    return candidates
        .mapNotNull { candidate -> rankCandidate(app = app, appWords = { appWords }, candidate = candidate) }
        .toSuggestedIcons()
}

/**
 * The Suggested icons for a Shortcut or Folder label of [labelWords] among [candidates], by the same
 * name rule and order as an App's name-similarity tier: the most similar first, capped at
 * [MAX_NAME_SUGGESTIONS], and a drawable a pack offers twice appears once.
 */
internal fun rankLabelSuggestedIcons(labelWords: List<String>, candidates: List<SuggestedIconCandidate>): List<Icon.PackDrawableIcon> =
    candidates
        .mapNotNull { candidate ->
            nameSimilarity(nameWords = labelWords, drawableName = candidate.drawableName)?.let { similarity ->
                RankedSuggestedIcon(tier = SuggestedIconTier.NameSimilarity, candidate = candidate, nameSimilarity = similarity)
            }
        }
        .toSuggestedIcons()

/** The words of [name] that Suggested icons match drawable names against, under the Search normalization. */
internal fun suggestionWordsFor(name: String): List<String> = name.normalizedWordsForSearch().distinct()

/** These ranked candidates in rank order, each drawable once at its strongest tier, with the name-similarity tier capped. */
private fun List<RankedSuggestedIcon>.toSuggestedIcons(): List<Icon.PackDrawableIcon> {
    val rankedIcons: List<RankedSuggestedIcon> = sortedWith(rankComparator)
        .distinctBy { ranked -> ranked.candidate.packPackageName to ranked.candidate.drawableName }
    val (mappedIcons: List<RankedSuggestedIcon>, nameSimilarIcons: List<RankedSuggestedIcon>) = rankedIcons.partition { ranked ->
        ranked.tier != SuggestedIconTier.NameSimilarity
    }
    return (mappedIcons + nameSimilarIcons.take(MAX_NAME_SUGGESTIONS))
        .map { ranked ->
            Icon.PackDrawableIcon(packPackageName = ranked.candidate.packPackageName, drawableName = ranked.candidate.drawableName)
        }
}

private val rankComparator: Comparator<RankedSuggestedIcon> =
    compareBy<RankedSuggestedIcon> { ranked -> ranked.tier.ordinal }
        .thenByDescending { ranked -> ranked.nameSimilarity?.isExactName == true }
        // A typo match ranks below every prefix match, however many words it matches.
        .thenBy { ranked -> ranked.nameSimilarity?.weakestMatchTier == SearchMatchTier.Typo }
        .thenByDescending { ranked -> ranked.nameSimilarity?.matchedWordCount ?: 0 }
        .thenByDescending { ranked -> ranked.nameSimilarity?.exactWordCount ?: 0 }
        .thenBy { ranked -> ranked.nameSimilarity?.weakestMatchTier?.ordinal ?: 0 }
        .thenBy { ranked -> ranked.nameSimilarity?.drawableWordCount ?: 0 }
        .thenBy { ranked -> ranked.nameSimilarity?.drawableNameLength ?: 0 }

private fun rankCandidate(app: App, appWords: () -> List<String>, candidate: SuggestedIconCandidate): RankedSuggestedIcon? {
    val componentName: ComponentName? = candidate.componentName
    return when {
        componentName == app.componentName -> RankedSuggestedIcon(tier = SuggestedIconTier.ExactComponent, candidate = candidate)

        componentName?.packageName == app.packageName -> RankedSuggestedIcon(tier = SuggestedIconTier.Package, candidate = candidate)

        else -> nameSimilarity(nameWords = appWords(), drawableName = candidate.drawableName)
            ?.let { similarity ->
                RankedSuggestedIcon(tier = SuggestedIconTier.NameSimilarity, candidate = candidate, nameSimilarity = similarity)
            }
    }
}

/**
 * How closely [drawableName] matches the name words [nameWords], or null when it is not similar:
 * the one Suggested icons name rule for App names and Shortcut and Folder labels. An exact name
 * matches at any word length; otherwise only name words of [MIN_SUGGESTION_WORD_LENGTH] characters
 * or more match, as a whole word, as a word start, or within the Search typo allowance.
 */
internal fun nameSimilarity(nameWords: List<String>, drawableName: String): NameSimilarity? {
    val drawableWords: List<String> = drawableName.normalizedWordsForSearch()
    if (nameWords.isEmpty() || drawableWords.isEmpty()) {
        return null
    }
    val isExactName: Boolean = drawableWords.joinToString(separator = "") == nameWords.joinToString(separator = "")
    val wordMatches: List<WordMatchScore> = if (isExactName) {
        nameWords.map { WordMatchScore(tier = SearchMatchTier.Exact) }
    } else {
        nameWords.mapNotNull { nameWord ->
            wordMatchScore(nameWord = nameWord, drawableWords = drawableWords)
        }
    }
    if (wordMatches.isEmpty()) {
        return null
    }
    return NameSimilarity(
        isExactName = isExactName,
        matchedWordCount = wordMatches.size,
        exactWordCount = wordMatches.count { wordMatch -> wordMatch.tier == SearchMatchTier.Exact },
        weakestMatchTier = wordMatches.maxBy { wordMatch -> wordMatch.tier.ordinal }.tier,
        drawableWordCount = drawableWords.size,
        drawableNameLength = drawableName.length
    )
}

/** The Search tier at which one name word matched a drawable word. */
private data class WordMatchScore(val tier: SearchMatchTier)

/** The [WordMatchScore] of [nameWord] against [drawableWords] at their best Search tier, or null when that tier does not match. */
private fun wordMatchScore(nameWord: String, drawableWords: List<String>): WordMatchScore? {
    if (nameWord.length < MIN_SUGGESTION_WORD_LENGTH) {
        return null
    }
    val bestTier: SearchMatchTier? = drawableWords
        .mapNotNull { drawableWord -> tierFor(normalizedName = drawableWord, query = nameWord) }
        .minByOrNull { tier -> tier.ordinal }
    return when (bestTier) {
        SearchMatchTier.Exact, SearchMatchTier.NameStart, SearchMatchTier.WordStart, SearchMatchTier.Typo ->
            WordMatchScore(tier = bestTier)

        else -> null
    }
}
