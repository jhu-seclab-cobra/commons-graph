package edu.jhu.cobra.commons.graph

// Design: docs/design-adjacency-reads.md#igraph-egetincidentedgesof-direction-groups

/**
 * Returns the Edges of [of] in [direction]: every Edge when [groups] is null, and the Edges of any tag group in
 * [groups] otherwise. The result is what the matching query of this graph returns (`getOutgoingEdges(of)`,
 * `getIncomingEdges(of)` and their `groups` overloads), in the same order and without a copy: one call of that query.
 * An empty [groups] selects no Edge, as the `groups` overloads do.
 */
public fun <E : AbcEdge> IGraph<*, E>.getIncidentEdges(
    of: NodeID,
    direction: EdgeDirection,
    groups: Set<String>? = null,
): Sequence<E> =
    when (direction) {
        EdgeDirection.OUTGOING -> if (groups == null) getOutgoingEdges(of) else getOutgoingEdges(of, groups)
        EdgeDirection.INCOMING -> if (groups == null) getIncomingEdges(of) else getIncomingEdges(of, groups)
    }
