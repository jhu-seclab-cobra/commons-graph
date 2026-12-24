package edu.jhu.cobra.commons.graph

// Design: docs/design-adjacency-reads.md#collectendpointsedges-endpoint-resolve-onepernode-accept

/**
 * Returns the Nodes at the far ends of [edges], as one list: each Edge that [accept] takes gives the node ID that
 * [endpoint] reads from it, and [resolve] gives the Node of that ID. An ID that [resolve] maps to null is dropped.
 * With [onePerNode] an ID is resolved at most once: a later Edge to an ID already taken is skipped, so the first
 * Edge's position fixes the Node's position.
 *
 * The result keeps the order of [edges] and repeats a Node once per accepted Edge to it unless [onePerNode] is set.
 * The edges are consumed once, in order; [accept] is called once per Edge, then [endpoint], then [resolve] once per
 * taken ID. The function enters no critical section and reads no adjacency of its own, so a caller that needs the
 * list to be a snapshot calls it inside the critical section that also reads [edges]
 * ([getEndpoints] does this for a graph).
 *
 * @param endpoint The node ID at the far end of an Edge, its destination for an outgoing read and its source for an
 *   incoming read.
 * @param resolve The Node of an ID, or null when the graph no longer holds it.
 */
public inline fun <E, N : Any> collectEndpoints(
    edges: Sequence<E>,
    endpoint: (E) -> NodeID,
    resolve: (NodeID) -> N?,
    onePerNode: Boolean = false,
    accept: (E) -> Boolean = { true },
): List<N> {
    val taken = if (onePerNode) HashSet<NodeID>() else null
    val nodes = ArrayList<N>()
    for (edge in edges) {
        if (accept(edge)) {
            val id = endpoint(edge)
            if (taken == null || taken.add(id)) resolve(id)?.let(nodes::add)
        }
    }
    return nodes
}
