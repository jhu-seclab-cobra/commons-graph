package edu.jhu.cobra.commons.graph

// Design: docs/design-ordered-children.md#orderedchildrenedges-sequencee-ordinal-e---int-resolve-e---n-accept-e---boolean---true--listn

@PublishedApi
internal inline fun <E> selectOrderedEdges(
    edges: Sequence<E>,
    crossinline ordinal: (E) -> Int,
    accept: (E) -> Boolean,
): List<E> {
    val selected = ArrayList<E>()
    for (edge in edges) {
        if (accept(edge)) selected.add(edge)
    }
    if (selected.size > 1) selected.sortWith { a, b -> ordinal(a).compareTo(ordinal(b)) }
    return selected
}

/**
 * Returns the resolved endpoints of the Edges in [edges] that [accept] keeps, ordered by ascending [ordinal].
 *
 * Accepted Edges are collected once and sorted with a stable sort, so Edges with equal ordinals keep their order in
 * [edges]. Each selected Edge is passed to [resolve] once, in sorted order; a null result is dropped. The function
 * enters no critical section and reads no adjacency of its own, so a caller that needs a snapshot calls it inside
 * the critical section that also reads [edges].
 *
 * @param edges The Edges to select from, in storage or caller order.
 * @param ordinal The integer ordinal by which accepted Edges are ordered.
 * @param resolve The endpoint of a selected Edge, or null when the Edge has no endpoint to return.
 * @param accept Whether an Edge is kept before sorting.
 * @return The resolved endpoints in ascending [ordinal] order.
 */
public inline fun <E, N : Any> orderedChildren(
    edges: Sequence<E>,
    crossinline ordinal: (E) -> Int,
    resolve: (E) -> N?,
    accept: (E) -> Boolean = { true },
): List<N> {
    val selected = selectOrderedEdges(edges, ordinal, accept)
    if (selected.isEmpty()) return emptyList()
    val nodes = ArrayList<N>(selected.size)
    for (edge in selected) {
        resolve(edge)?.let(nodes::add)
    }
    return nodes
}

/**
 * Returns the `(ordinal, endpoint)` pairs of the Edges in [edges] that [accept] keeps, ordered by ascending [ordinal].
 *
 * Accepted Edges are collected once and sorted with a stable sort, so Edges with equal ordinals keep their order in
 * [edges]. Each selected Edge is passed to [resolve] once, in sorted order; a null result is dropped while every
 * kept endpoint retains the ordinal of its own Edge. The function enters no critical section and reads no adjacency
 * of its own.
 *
 * @param edges The Edges to select from, in storage or caller order.
 * @param ordinal The integer ordinal by which accepted Edges are ordered and paired with each resolved endpoint.
 * @param resolve The endpoint of a selected Edge, or null when the Edge has no endpoint to return.
 * @param accept Whether an Edge is kept before sorting.
 * @return The `(ordinal, endpoint)` pairs in ascending [ordinal] order.
 */
public inline fun <E, N : Any> orderedIndexedChildren(
    edges: Sequence<E>,
    crossinline ordinal: (E) -> Int,
    resolve: (E) -> N?,
    accept: (E) -> Boolean = { true },
): List<Pair<Int, N>> {
    val selected = selectOrderedEdges(edges, ordinal, accept)
    if (selected.isEmpty()) return emptyList()
    val entries = ArrayList<Pair<Int, N>>(selected.size)
    for (edge in selected) {
        resolve(edge)?.let { entries.add(ordinal(edge) to it) }
    }
    return entries
}
