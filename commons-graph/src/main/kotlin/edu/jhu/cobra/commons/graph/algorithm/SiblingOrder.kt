package edu.jhu.cobra.commons.graph.algorithm

// Design: docs/design-algorithm-sibling-order.md#design-overview

/**
 * Returns the edges of a finite parent chain in order from the top down to [start].
 *
 * @param start The node whose parent edge is read first.
 * @param parentEdge Reads one edge per node, or null at the top.
 * @param source Reads each edge's source once. Null ends the chain and keeps that edge.
 * @return The edges in reverse order of discovery, empty when [start] has no parent edge.
 */
public inline fun <N, E> pathFromTop(
    start: N,
    parentEdge: (N) -> E?,
    source: (E) -> N?,
): List<E> {
    val path = mutableListOf<E>()
    forEachOnChain(start = parentEdge(start), next = { source(it)?.let(parentEdge) }) { path.add(it) }
    path.reverse()
    return path
}

/**
 * Finds the first position in both lists where the keys differ.
 *
 * @param one The list supplying the first element of the pair.
 * @param two The list supplying the second element of the pair.
 * @param key Called once per compared element up to and including the first difference.
 * @return The original pair of elements, or null if the shorter list ends without a difference.
 */
public inline fun <E, K> firstDivergence(
    one: List<E>,
    two: List<E>,
    key: (E) -> K,
): Pair<E, E>? {
    for (index in 0 until minOf(one.size, two.size)) {
        val left = one[index]
        val right = two[index]
        if (key(left) != key(right)) return left to right
    }
    return null
}
