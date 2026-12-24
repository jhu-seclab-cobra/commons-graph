package edu.jhu.cobra.commons.graph.algorithm

// Design: docs/design-algorithm-closure-index.md#closureindex

/**
 * Returns the reverse closure of [starts] in discovery order and records grouped by predecessor.
 *
 * [incoming] supplies records once per reached vertex in breadth-first order. [predecessors]
 * supplies vertices once per record. Each occurrence adds that record to the vertex's list in
 * encounter order, even for a previously reached vertex. Only nonempty lists appear in the index.
 *
 * Use finite iterations, finitely many reachable vertices and stable vertex equality and hashes.
 * Callback and iteration exceptions propagate.
 */
public fun <V, R> closureIndex(
    starts: Collection<V>,
    incoming: (V) -> Sequence<R>,
    predecessors: (R) -> Iterable<V>,
): Pair<Set<V>, Map<V, List<R>>> {
    val reached = LinkedHashSet<V>()
    val index = HashMap<V, MutableList<R>>()
    forEachClosure(starts, reached, neighbors = { vertex ->
        sequence {
            for (record in incoming(vertex)) {
                for (predecessor in predecessors(record)) {
                    index.getOrPut(predecessor, ::ArrayList).add(record)
                    yield(predecessor)
                }
            }
        }.asIterable()
    })
    return reached to index
}
