package edu.jhu.cobra.commons.graph.algorithm

// Design: docs/design-algorithm-reverse-search.md#design-overview

/**
 * The keys one [boundedBackwardSearch] reached.
 *
 * @property visited The keys admitted and expanded, each once; the start key is in it only when a cycle reaches it
 *   through an admitted key.
 * @property stopped The keys that [boundedBackwardSearch] was told to stop at, whose predecessors were not read.
 */
public class BoundedReach<K>(
    public val visited: Set<K>,
    public val stopped: Set<K>,
)

/**
 * Walks backward from [start] over [predecessors] and returns the keys it admitted and the keys it stopped at.
 *
 * The predecessors of a key are read once per expansion. For each predecessor, [stop] is asked first: a stopped
 * key joins the stopped set and is not expanded, whether or not it was met before. Otherwise a key that is not yet
 * visited and that [admit] accepts joins the visited set and is expanded once; [admit] is not asked again for a key
 * already visited. A key that [admit] rejects is not remembered, so it is asked again at its next occurrence. The
 * start is expanded first and joins the visited set only when a cycle leads back to it through an admitted key,
 * in which case it is expanded once more. The order the pending keys are taken in changes neither set.
 *
 * @param start The key the search starts from.
 * @param predecessors The keys one key follows, read when that key is expanded.
 * @param stop Whether a predecessor ends its path; by default none does.
 * @param admit Whether a predecessor that is not stopped belongs to the search; by default every one does.
 * @return The visited and the stopped keys.
 */
public fun <K> boundedBackwardSearch(
    start: K,
    predecessors: (K) -> Sequence<K>,
    stop: (K) -> Boolean = { false },
    admit: (K) -> Boolean = { true },
): BoundedReach<K> {
    val visited = HashSet<K>()
    val stopped = HashSet<K>()
    val pending = ArrayDeque<K>()
    pending.addLast(start)
    while (pending.isNotEmpty()) {
        for (key in predecessors(pending.removeLast())) {
            if (stop(key)) {
                stopped += key
            } else if (key !in visited && admit(key)) {
                visited += key
                pending.addLast(key)
            }
        }
    }
    return BoundedReach(visited, stopped)
}
