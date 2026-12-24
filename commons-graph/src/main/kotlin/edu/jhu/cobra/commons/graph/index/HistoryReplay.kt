package edu.jhu.cobra.commons.graph.index

import edu.jhu.cobra.commons.value.StoredTreeLink
import edu.jhu.cobra.commons.value.newestFirst

// Design: docs/design-captured-history.md#replaybylabel

/**
 * Replays this persistent history of (label, input) pairs oldest first and groups the inputs by label.
 *
 * Labels appear in the order of their oldest pair, and the inputs of each label in recording order. A null history
 * replays as no pairs. Each pair is visited once.
 *
 * @param L The label type, compared by `equals` and `hashCode`.
 * @param I The input type, compared by `equals` and `hashCode`.
 * @param repeated Builds the message of the failure for a pair that an earlier entry already holds.
 * @return The inputs of each label.
 * @throws IllegalStateException with the message of [repeated] when the same pair occurs twice.
 */
public fun <L, I> StoredTreeLink<Pair<L, I>>?.replayByLabel(repeated: (L, I) -> String): Map<L, List<I>> {
    val grouped = LinkedHashMap<L, MutableList<I>>()
    val seen = HashSet<Pair<L, I>>()
    for (pair in newestFirst().asReversed()) {
        check(seen.add(pair)) { repeated(pair.first, pair.second) }
        grouped.getOrPut(pair.first) { ArrayList() }.add(pair.second)
    }
    return grouped
}
