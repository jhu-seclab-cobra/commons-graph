package edu.jhu.cobra.commons.graph.algorithm

// Design: docs/design-positive-search.md#haspositivepathtostart-n-neighbors-n---iterablen-matches-n---boolean-boolean

/**
 * Whether a path of at least one step leads from [start] to a node for which [matches] holds, searched breadth first.
 *
 * The neighbors of a node are tested in the order given, before the next node is expanded, and the search stops at the
 * first neighbor that [matches] accepts. A neighbor is tested once however often it is reached, and a neighbor equal
 * to [start] is tested like any other, so a cycle back to the start is a path of positive length. [start] itself is
 * never tested as a match and is expanded once. A neighbor that fails the test is expanded once, in the order it was
 * first reached. [neighbors] is called once per expanded node.
 *
 * @param start The node the search starts from.
 * @param neighbors The nodes one node leads to; the nodes themselves are the keys, so they have stable equality and
 *   hash code.
 * @param matches Whether a neighbor is the node searched for.
 * @return Whether some node reachable from [start] by a path of at least one step matches.
 */
public inline fun <N> hasPositivePathTo(
    start: N,
    neighbors: (N) -> Iterable<N>,
    matches: (N) -> Boolean,
): Boolean {
    val seen = HashSet<N>()
    val pending = ArrayDeque<N>()
    pending.addLast(start)
    while (pending.isNotEmpty()) {
        for (next in neighbors(pending.removeFirst())) {
            if (!seen.add(next)) continue
            if (matches(next)) return true
            if (next != start) pending.addLast(next)
        }
    }
    return false
}
