package edu.jhu.cobra.commons.graph.algorithm

// Design: docs/design-algorithm-acquisition-and-checks.md#requireminimumchildren

/**
 * Reads [bound] once for [node]. If present, counts [children] once and throws the result of
 * [failure] with the node, label, minimum and actual count when too few children are present.
 */
public inline fun <N, L> requireMinimumChildren(
    node: N,
    bound: (N) -> Pair<L, Int>?,
    children: (N, L) -> Sequence<*>,
    failure: (node: N, label: L, minimum: Int, found: Int) -> Throwable,
) {
    val (label, minimum) = bound(node) ?: return
    val found = children(node, label).count()
    if (found < minimum) throw failure(node, label, minimum, found)
}
