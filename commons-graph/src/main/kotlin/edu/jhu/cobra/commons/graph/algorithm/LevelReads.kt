package edu.jhu.cobra.commons.graph.algorithm

// Design: docs/design-algorithm-level-reads.md#readlevels

/**
 * Reads the candidates a frontier reaches level by level, one batch per level, taking from each group the first
 * candidate that is eligible.
 *
 * The frontier starts as [inputs]. While it is not empty, [expand] gives its candidates in order. For each candidate,
 * [group] gives its group and a candidate with no group is skipped. A group new to [seen] is added to it at once and
 * then [eligible] is asked about the candidate, which joins the batch when it holds; a candidate whose group is
 * already in [seen] is skipped without a call of [eligible], so an ineligible first candidate uses up its group. An
 * empty batch ends the call; otherwise [readBatch] gives the next frontier. [readBatch] is called once per nonempty
 * batch, [group] once per candidate and [eligible] once per group new to [seen].
 *
 * @param inputs The first frontier.
 * @param seen The groups already read; the caller owns it and it keeps its content after the call, so a later call
 *   with the same set reads no group again.
 * @param expand The candidates of a frontier, in the order they are taken.
 * @param group The group of a candidate, or null for a candidate that stands for no group; candidates of one group
 *   are read through one of them.
 * @param eligible Whether the first candidate of a new group is read.
 * @param readBatch Reads the kept candidates, in the order they were taken, and returns the next frontier.
 */
public inline fun <N, G> readLevels(
    inputs: List<N>,
    seen: MutableSet<G>,
    expand: (List<N>) -> Iterable<N>,
    group: (N) -> G?,
    eligible: (N) -> Boolean,
    readBatch: (Set<N>) -> List<N>,
) {
    var frontier = inputs
    while (frontier.isNotEmpty()) {
        val batch = LinkedHashSet<N>()
        for (candidate in expand(frontier)) {
            val key = group(candidate) ?: continue
            if (seen.add(key) && eligible(candidate)) batch += candidate
        }
        frontier = if (batch.isEmpty()) emptyList() else readBatch(batch)
    }
}
