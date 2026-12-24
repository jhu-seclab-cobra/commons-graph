package edu.jhu.cobra.commons.graph

// Design: docs/design-edge-removal.md#removeedgesedges-matches-remove

/**
 * Removes the Edges of [edges] that [matches] accepts. The accepted Edges are collected first, in one pass over
 * [edges] that calls [matches] once per Edge, and only then is [remove] called once per collected Edge, in that order.
 * So a [remove] that changes the adjacency [edges] reads cannot alter which Edges were selected, and an addition that
 * follows the call sees every accepted Edge removed.
 *
 * The function enters no critical section; a caller that needs the read, the removals and the addition to be one step
 * calls it inside its own. It is `inline`, so the two lambdas add no call object.
 *
 * @param edges The Edges of one Node, in the order to test them.
 * @param matches Whether to remove an Edge; it sees every Edge of [edges] once.
 * @param remove The removal of one accepted Edge.
 */
public inline fun <E> removeEdges(
    edges: Sequence<E>,
    matches: (E) -> Boolean,
    remove: (E) -> Unit,
) {
    val selected = ArrayList<E>()
    for (edge in edges) if (matches(edge)) selected.add(edge)
    for (edge in selected) remove(edge)
}
