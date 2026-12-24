package edu.jhu.cobra.commons.graph.algorithm

// Design: docs/design-algorithm-walk.md#design-overview

/**
 * Hands each item reachable from [start] to [visit], breadth first, with the start excluded.
 *
 * The adjacency of a key is read when that key reaches the front of the queue, once per expanded key, so the walk
 * sees the graph as it is at the time of the call. A key is marked when it is enqueued: an item reached by several
 * adjacency items (a diamond, a parallel edge, a cycle back to the start) is handed over once, at its first reach,
 * and the start never. The walk is iterative and allocates no list of the reached items.
 *
 * @param start The key the walk starts from; its own item is not handed over, also when a cycle leads back to it.
 * @param adjacent The adjacency items one key leads to, in the order the walk takes them.
 * @param resolve The item an adjacency item reaches, or null for an adjacency item that reaches none, which the
 *   walk skips.
 * @param keyOf The key of a reached item; two items with equal keys are one item.
 * @param visit Receives each reached item once, in breadth-first order.
 */
public inline fun <K, A, N> forEachBreadthFirst(
    start: K,
    adjacent: (K) -> Sequence<A>,
    resolve: (A) -> N?,
    keyOf: (N) -> K,
    visit: (N) -> Unit,
) {
    val seen = hashSetOf(start)
    val queue = ArrayDeque<K>().also { it.add(start) }
    while (queue.isNotEmpty()) {
        for (item in adjacent(queue.removeFirst())) {
            val next = resolve(item) ?: continue
            val key = keyOf(next)
            if (seen.add(key)) {
                visit(next)
                queue.add(key)
            }
        }
    }
}

/**
 * The items reachable from [start], breadth first, with the start excluded, as a lazy sequence over
 * [forEachBreadthFirst].
 *
 * Nothing is read until the sequence is consumed, and the adjacency of a key is read only when the consumer asks
 * for an item beyond the items of the keys before it, so a consumer that stops early leaves the remaining
 * adjacencies unread. Each iteration of the sequence is a new walk.
 *
 * @param start The key the walk starts from; its own item is not given.
 * @param adjacent The adjacency items one key leads to, read when that key reaches the front of the queue.
 * @param resolve The item an adjacency item reaches, or null for an adjacency item that reaches none.
 * @param keyOf The key of a reached item.
 * @return Each reached item once, in breadth-first order.
 */
public fun <K, A, N> breadthFirstSequence(
    start: K,
    adjacent: (K) -> Sequence<A>,
    resolve: (A) -> N?,
    keyOf: (N) -> K,
): Sequence<N> = sequence { forEachBreadthFirst(start, adjacent, resolve, keyOf) { yield(it) } }

/**
 * The keys of [start] and of every item reachable from it through items that [admits] accepts, in the order the
 * items were first reached.
 *
 * The start is always in the result, whatever [admits] says of it. An item is marked when first reached and
 * [admits] tests it once; a rejected item is not in the result and is not expanded. Expansion is last reached,
 * first expanded, so a [next] with side effects sees that order. [next] is called once per item in the result.
 *
 * @param start The item the search starts from.
 * @param next The items one item leads to.
 * @param keyOf The key of an item; two items with equal keys are one item.
 * @param admits Whether a reached item belongs to the result and is expanded.
 * @return The keys in discovery order; its size is the number of items expanded.
 */
public fun <K, N> reachableKeys(
    start: N,
    next: (N) -> Sequence<N>,
    keyOf: (N) -> K,
    admits: (N) -> Boolean,
): Set<K> {
    val startKey = keyOf(start)
    val seen = hashSetOf(startKey)
    val included = linkedSetOf(startKey)
    val pending = ArrayDeque<N>()
    pending.addLast(start)
    while (pending.isNotEmpty()) {
        for (item in next(pending.removeLast())) {
            val key = keyOf(item)
            if (!seen.add(key) || !admits(item)) continue
            included += key
            pending.addLast(item)
        }
    }
    return included
}
