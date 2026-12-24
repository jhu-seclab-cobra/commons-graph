package edu.jhu.cobra.commons.graph.algorithm

// Design: docs/design-algorithm-memoized-rewrite.md#memoizedrewrite

/**
 * Returns the ordered replacement of [root]. Each [isLeaf] match gives [mapLeaf] without a cache lookup.
 * Other visits reuse a completed result by [keyOf] or return the current vertex alone at an active key.
 * For each new key, visit distinct [children] in encounter order, then test [forceExpansion]. Return the
 * union in first occurrence order if forced or membership changed, otherwise the vertex alone.
 *
 * Use a finite graph with stable keys, vertices and results. With constant-time hashing and equality,
 * expected work per call is linear in visits, child occurrences and the sizes of results combined,
 * excluding callbacks. The cache and suspended visits live in this call. Thread stack depth is bounded
 * independently of graph depth. Callback and iteration exceptions propagate unchanged.
 */
public fun <N, K> memoizedRewrite(
    root: N,
    keyOf: (N) -> K,
    isLeaf: (N) -> Boolean,
    mapLeaf: (N) -> Set<N>,
    children: (N) -> Iterable<N>,
    forceExpansion: (N) -> Boolean,
): Set<N> {
    if (isLeaf(root)) return mapLeaf(root)
    val active = HashSet<K>()
    val completed = HashMap<K, Set<N>>()
    val visit = DeepRecursiveFunction<N, Set<N>> { vertex ->
        if (isLeaf(vertex)) return@DeepRecursiveFunction mapLeaf(vertex)
        val key = keyOf(vertex)
        completed[key]?.let { return@DeepRecursiveFunction it }
        if (!active.add(key)) return@DeepRecursiveFunction setOf(vertex)
        val members = children(vertex).toSet()
        val mapped = LinkedHashSet<N>()
        for (member in members) mapped.addAll(callRecursive(member))
        val forced = forceExpansion(vertex)
        active.remove(key)
        val result = if (forced || mapped != members) mapped else setOf(vertex)
        completed[key] = result
        result
    }
    return visit(root)
}
