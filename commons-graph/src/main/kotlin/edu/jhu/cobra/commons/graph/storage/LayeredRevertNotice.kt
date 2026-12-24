package edu.jhu.cobra.commons.graph.storage

// Design: docs/design-storage.md#revertnotice-and-storageentityids

/** The notice of dropping [active]'s data over [frozen], read before the drop. */
internal fun activeLayerDropNotice(
    active: ActiveLayer,
    frozen: FrozenLayer?,
): RevertNotice {
    // An active row the frozen layer also holds is a promoted copy, which the drop restores.
    val removedNodes = HashSet<Int>()
    val restoredNodes = HashSet<Int>()
    for (id in active.nodeIds) (if (frozen?.containsNode(id) == true) restoredNodes else removedNodes).add(id)
    val removedEdges = HashSet<Int>()
    val restoredEdges = HashSet<Int>(active.deletedEdgeIds)
    for (id in active.edgeEndpoints.keys) (if (frozen?.containsEdge(id) == true) restoredEdges else removedEdges).add(id)
    // Every active edge is removed or restored, so the active structures are all those of affected, visible edges.
    return RevertNotice(
        removed = StorageEntityIds(removedNodes, removedEdges),
        restored = StorageEntityIds(restoredNodes, restoredEdges),
        edgeStructuresBefore = HashMap(active.edgeEndpoints),
    )
}
