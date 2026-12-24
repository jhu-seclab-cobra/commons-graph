package edu.jhu.cobra.commons.graph

// Design: docs/design-typed-edge-check.md#requiretypededgeedge-kind

/**
 * Checks that [edge] satisfies the contract of [kind] in order: its edge type read through
 * [TypedEdgeKind.edgeTypeProperty] equals [TypedEdgeKind.edgeType], its source Node exists in this Graph and
 * carries [TypedEdgeKind.fromType], and its destination Node exists in this Graph and carries
 * [TypedEdgeKind.toType] (each read through [TypedEdgeKind.nodeTypeName]). Writes nothing; the first failing check
 * ends the call without reading the remaining ends.
 *
 * @throws IllegalArgumentException "<edge> must be <edgeType>" if the edge type differs;
 *   "Source of <edge> must be <fromType>" if the source Node is absent or carries another type;
 *   "Target of <edge> must be <toType>" if the destination Node is absent or carries another type.
 */
public fun <N : AbcNode, E : AbcEdge, T : IEntity.Type> AbcMultipleGraph<N, E>.requireTypedEdge(
    edge: E,
    kind: TypedEdgeKind<E, T>,
) {
    require(kind.edgeTypeProperty.get(edge) == kind.edgeType) { "$edge must be ${kind.edgeType.name}" }
    requireEnd(edge.srcNid, kind.fromType, edge, "Source", kind.nodeTypeName)
    requireEnd(edge.dstNid, kind.toType, edge, "Target", kind.nodeTypeName)
}

private fun AbcMultipleGraph<*, *>.requireEnd(
    nodeId: NodeID,
    expected: IEntity.Type,
    edge: AbcEdge,
    role: String,
    nodeTypeName: (AbcNode) -> String?,
) {
    val node = getNode(whoseID = nodeId)
    require(node != null && nodeTypeName(node) == expected.name) { "$role of $edge must be ${expected.name}" }
}
