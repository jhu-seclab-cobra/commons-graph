package edu.jhu.cobra.commons.graph.algorithm

// Design: docs/design-algorithm-expansion-walks.md#design-overview

/**
 * Returns distinct leaves of a finite acyclic expansion in first occurrence order.
 * Calls [acquire] and then [children] on [root] immediately and on descendants as needed.
 * Null children identify a leaf, while an empty list yields nothing. Leaves need stable equality and hash codes.
 * Caller exceptions propagate at the point of access.
 */
public fun <N> expandedLeaves(
    root: N,
    acquire: (N) -> N,
    children: (N) -> List<N>?,
): Sequence<N> {
    val node = acquire(root)
    val members = children(node) ?: return sequenceOf(node)
    return members.asSequence().flatMap { expandedLeaves(it, acquire, children) }.distinct()
}

/**
 * Collects non-null results of [project] in first encounter order from [start], last successor first.
 * The first vertex popped per [keyOf] supplies its projection and then its successors. A null result
 * from [successorsOrNull] ends the walk with null. Reachable keys and successor lists must be finite.
 * Keys and projections need stable equality and hash codes. Caller exceptions propagate unchanged.
 */
public inline fun <V, K, R : Any> projectionsOfReached(
    start: V,
    keyOf: (V) -> K,
    project: (V) -> R?,
    successorsOrNull: (V) -> Iterable<V>?,
): Set<R>? {
    val result = LinkedHashSet<R>()
    val seen = HashSet<K>()
    val pending = ArrayDeque<V>()
    pending.addLast(start)
    while (pending.isNotEmpty()) {
        val vertex = pending.removeLast()
        if (!seen.add(keyOf(vertex))) continue
        project(vertex)?.let(result::add)
        for (next in successorsOrNull(vertex) ?: return null) pending.addLast(next)
    }
    return result
}

/**
 * Returns whether [allowed] accepts every occurrence in the finite acyclic tree from [root].
 * Reads [children] only after acceptance and tests the last child first. Rejection stops the walk.
 * Caller exceptions propagate unchanged.
 */
public inline fun <N> isEveryNodeAllowed(
    root: N,
    children: (N) -> Sequence<N>,
    allowed: (N) -> Boolean,
): Boolean {
    val pending = ArrayDeque<N>()
    pending.addLast(root)
    while (pending.isNotEmpty()) {
        val node = pending.removeLast()
        if (!allowed(node)) return false
        for (child in children(node)) pending.addLast(child)
    }
    return true
}
