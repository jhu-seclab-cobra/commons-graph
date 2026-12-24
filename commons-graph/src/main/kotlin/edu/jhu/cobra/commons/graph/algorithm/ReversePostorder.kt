package edu.jhu.cobra.commons.graph.algorithm

// Design: docs/design-algorithm-reverse-postorder.md#reversepostorderroot-k-successors-k---iterablek-listk

/**
 * Returns each key reachable from [root] once, in reverse depth-first finish order. Each key is
 * marked at discovery and [successors] is requested once then, in caller iteration order.
 * Iteration and callback exceptions propagate unchanged.
 *
 * For a finite graph with stable constant-time hashing and equality, expected work excluding callbacks
 * is linear in reachable keys and successor occurrences. The result and search use linear space in keys,
 * apart from data held by iterators. The explicit iterator stack keeps call stack depth constant.
 */
public fun <K> reversePostorder(
    root: K,
    successors: (K) -> Iterable<K>,
): List<K> {
    val seen = hashSetOf(root)
    val finished = ArrayList<K>()
    val stack = ArrayDeque<Pair<K, Iterator<K>>>()
    stack.addLast(root to successors(root).iterator())
    while (stack.isNotEmpty()) {
        val (key, pending) = stack.last()
        if (!pending.hasNext()) {
            finished.add(key)
            stack.removeLast()
            continue
        }
        val next = pending.next()
        if (seen.add(next)) stack.addLast(next to successors(next).iterator())
    }
    return finished.asReversed()
}
