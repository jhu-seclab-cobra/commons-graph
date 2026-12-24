package edu.jhu.cobra.commons.graph.algorithm

// Design: docs/design-algorithm-terminal-vertices.md#terminalvertices

/**
 * Lazily yields vertices satisfying [stop], taking [starts] one at a time in order. Mark each [keyOf]
 * on first push across all starts. Expand only nonmatches, pushing [predecessors] in iteration order,
 * last pushed first. A yield suspends the search before the next test or expansion.
 *
 * Use stable keys and finite predecessor lists. For S starts consumed, V discovered keys and E predecessor
 * occurrences read, expected time is O(1 + S + V + E) with constant-time hashing and equality apart from
 * callbacks. Each iteration uses O(1 + V) space and constant thread stack depth. Exceptions propagate on demand.
 */
public fun <V, K> terminalVertices(
    starts: Sequence<V>,
    keyOf: (V) -> K,
    stop: (V) -> Boolean,
    predecessors: (V) -> Iterable<V>,
): Sequence<V> = sequence {
    val seen = HashSet<K>()
    val pending = ArrayDeque<V>()
    for (start in starts) {
        if (seen.add(keyOf(start))) pending.addLast(start)
        while (pending.isNotEmpty()) {
            val vertex = pending.removeLast()
            if (stop(vertex)) {
                yield(vertex)
                continue
            }
            for (previous in predecessors(vertex)) {
                if (seen.add(keyOf(previous))) pending.addLast(previous)
            }
        }
    }
}
