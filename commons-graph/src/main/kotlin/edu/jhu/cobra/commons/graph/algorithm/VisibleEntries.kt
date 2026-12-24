package edu.jhu.cobra.commons.graph.algorithm

// Design: docs/design-algorithm-visible-entries.md#foreachvisibleentry

/**
 * Calls [emit] in breadth-first vertex order and then in [entries] order. Each vertex is its own visit
 * key. The first path from [starts] supplies its blocked keys. Entries satisfying [alwaysVisible] bypass
 * the key test. Other entries are visible when [keyOf] is unblocked and block that key for [predecessors].
 *
 * Use finite inputs and stable vertices and keys. With constant-time hashing, equality and membership,
 * expected time apart from callbacks is linear in starts, vertices, entries, predecessor occurrences and
 * keys copied. One extended set per vertex with predecessors is shared by its predecessors. Thread stack
 * depth is constant. Returns no value. Callback and iteration exceptions propagate unchanged.
 */
public inline fun <V, E, K> forEachVisibleEntry(
    starts: Iterable<Pair<V, Set<K>>>,
    entries: (V) -> Iterable<E>,
    keyOf: (E) -> K,
    alwaysVisible: (E) -> Boolean,
    predecessors: (V) -> Sequence<V>,
    emit: (V, E) -> Unit,
): Unit = forEachClosure(
    seeds = starts,
    seen = HashSet(),
    keyOf = { it.first },
    neighbors = { (vertex, blocked) ->
        val keys = ArrayList<K>()
        for (entry in entries(vertex)) {
            if (alwaysVisible(entry)) {
                emit(vertex, entry)
                continue
            }
            val key = keyOf(entry)
            keys.add(key)
            if (key !in blocked) emit(vertex, entry)
        }
        val previous = predecessors(vertex).iterator()
        if (!previous.hasNext()) {
            emptyList()
        } else {
            val extended = blocked + keys
            previous.asSequence().map { it to extended }.asIterable()
        }
    },
)
