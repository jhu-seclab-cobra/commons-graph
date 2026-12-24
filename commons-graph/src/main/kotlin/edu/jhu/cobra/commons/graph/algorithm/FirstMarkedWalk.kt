package edu.jhu.cobra.commons.graph.algorithm

// Design: docs/design-algorithm-first-marked-walk.md#firstmarkedwalk

/**
 * Returns the first pair removed for each [keyOf] in breadth-first order, starting with [start] and [startMarker].
 *
 * Each removal computes the key once. Only the first pair for a key supplies [incoming] pairs.
 * [accept] tests the expanded vertex and each incoming vertex once per pair, in sequence order.
 * A rejected pair leaves its key available. Markers may be null.
 *
 * Use finite sequences and finitely many reachable keys with stable equality and hash codes.
 * Callback and iteration exceptions propagate.
 */
public fun <V, K, M> firstMarkedWalk(
    start: V,
    startMarker: M,
    keyOf: (V) -> K,
    incoming: (V) -> Sequence<Pair<V, M>>,
    accept: (from: V, next: V) -> Boolean,
): List<Pair<V, M>> {
    val reached = LinkedHashMap<K, Pair<V, M>>()
    propagateInsertion(
        start = start to startMarker,
        insertIfAbsent = { pair -> reached.putIfAbsent(keyOf(pair.first), pair) == null },
        readers = { (vertex, _) -> incoming(vertex).filter { pair -> accept(vertex, pair.first) } },
    )
    return reached.values.toList()
}
