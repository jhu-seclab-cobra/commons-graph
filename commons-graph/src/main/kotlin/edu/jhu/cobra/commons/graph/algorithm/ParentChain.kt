package edu.jhu.cobra.commons.graph.algorithm

// Design: docs/design-parent-chain.md#design-overview

/**
 * Hands [start] and each item of its chain to [visit], in order: [start], then `next(start)`, and so on until [next]
 * gives null. An absent [start] is an empty chain.
 *
 * [next] runs once per visited item, after [visit] of that item. The walk is a loop with no sequence, no list and no
 * mark of the visited items, so the chain must be finite: a chain that returns to a visited item does not end and is
 * the caller's fault.
 *
 * @param start The first item, or null for an empty chain.
 * @param next The item after an item, or null at the chain end; for a parent chain, the parent.
 * @param visit Receives each item once, nearest the start first.
 */
public inline fun <N : Any> forEachOnChain(
    start: N?,
    next: (N) -> N?,
    visit: (N) -> Unit,
) {
    var current = start
    while (current != null) {
        visit(current)
        current = next(current)
    }
}

/**
 * The first item of the chain from [start] that [accepts] accepts, or null when none does.
 *
 * [accepts] runs once per item up to and including the match, and [next] once per item before the match; neither
 * runs beyond the match. The requirements of [forEachOnChain] on the chain hold.
 *
 * @param start The first item, or null for an empty chain.
 * @param next The item after an item, or null at the chain end.
 * @param accepts Whether an item is the one wanted.
 * @return The first accepted item, or null.
 */
public inline fun <N : Any> firstOnChain(
    start: N?,
    next: (N) -> N?,
    accepts: (N) -> Boolean,
): N? {
    var current = start
    while (current != null && !accepts(current)) current = next(current)
    return current
}

/**
 * The number of items of the chain from [start] before the first item for which [isBoundary] holds, or the length
 * of the chain when none does. The boundary item is not counted and [next] does not run on it.
 *
 * [isBoundary] runs once per item up to and including the boundary item, and [next] once per counted item. The
 * requirements of [forEachOnChain] on the chain hold.
 *
 * @param start The first item, or null for an empty chain.
 * @param next The item after an item, or null at the chain end.
 * @param isBoundary Whether an item ends the count.
 * @return The number of items before the boundary.
 */
public inline fun <N : Any> countOnChain(
    start: N?,
    next: (N) -> N?,
    isBoundary: (N) -> Boolean,
): Int {
    var count = 0
    var current = start
    while (current != null && !isBoundary(current)) {
        count++
        current = next(current)
    }
    return count
}
