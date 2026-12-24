package edu.jhu.cobra.commons.graph

import edu.jhu.cobra.commons.graph.storage.criticalSection

// Design: docs/design-adjacency-reads.md#abcmultiplegraphn-egetendpointsof-direction-groups-onepernode-accept

/**
 * Returns the Nodes at the far ends of the Edges of [of] in [direction] that [accept] takes, read under [groups] as
 * [getIncidentEdges] reads them. The Edge read, the calls of [accept] and the Node lookups share one critical section
 * of [storage], so the answer is one snapshot that needs no further adjacency read to iterate. The Nodes follow
 * [collectEndpoints]: the order of the Edges, a repeat per accepted Edge, an ID the graph no longer holds dropped, and
 * with [onePerNode] one Node per ID. One adjacency read, one call of [accept] per Edge, at most one [getNode] per
 * taken endpoint and one list copy.
 *
 * @param groups The tag groups to read, or null for every Edge of the Node.
 * @param onePerNode Keep the first Edge to each node ID only.
 * @param accept Whether an Edge counts.
 */
public fun <N : AbcNode, E : AbcEdge> AbcMultipleGraph<N, E>.getEndpoints(
    of: NodeID,
    direction: EdgeDirection,
    groups: Set<String>? = null,
    onePerNode: Boolean = false,
    accept: (E) -> Boolean = { true },
): Sequence<N> {
    val outgoing = direction == EdgeDirection.OUTGOING
    val snapshot =
        storage.criticalSection {
            collectEndpoints(
                getIncidentEdges(of, direction, groups),
                endpoint = { if (outgoing) it.dstNid else it.srcNid },
                resolve = { getNode(it) },
                onePerNode = onePerNode,
                accept = accept,
            )
        }
    return snapshot.asSequence()
}
