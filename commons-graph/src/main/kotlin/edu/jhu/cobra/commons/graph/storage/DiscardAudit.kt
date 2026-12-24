package edu.jhu.cobra.commons.graph.storage

import edu.jhu.cobra.commons.graph.storage.IStorage.EdgeStructure

// Design: docs/design-storage-publication.md#touched-entity-audit

/** The reads of the interpretation view that classify a discard, in logical IDs. */
internal class ViewReads(
    val containsNode: (Int) -> Boolean,
    val containsEdge: (Int) -> Boolean,
    val edgeStructure: (Int) -> EdgeStructure,
)

/** Classifies the entities an operation touches, from what the view shows before and after it. */
internal class DiscardAudit(
    private val view: ViewReads,
    private val touchedNodes: Set<Int>,
    val touchedEdges: Set<Int>,
) {
    /** Audits the entities the [dropped] segments add, change or delete. */
    constructor(view: ViewReads, dropped: Collection<Segment>) : this(
        view,
        dropped.flatMapTo(LinkedHashSet()) { it.nodes.touched() },
        dropped.flatMapTo(LinkedHashSet()) { it.edges.touched() },
    )

    private val nodesBefore = touchedNodes.filterTo(HashSet(), view.containsNode)
    private val edgesBefore = touchedEdges.filter(view.containsEdge).associateWith(view.edgeStructure)

    /** The notice of the operation, read once its segments have left the view. */
    fun notice(): RevertNotice {
        val nodesAfter = touchedNodes.filterTo(HashSet(), view.containsNode)
        val edgesAfter = touchedEdges.filterTo(HashSet(), view.containsEdge)
        return RevertNotice(
            removed = StorageEntityIds(nodesBefore - nodesAfter, edgesBefore.keys - edgesAfter),
            restored = StorageEntityIds(nodesAfter, edgesAfter),
            edgeStructuresBefore = edgesBefore,
        )
    }
}

private fun EntityWrites.touched(): Set<Int> = added.keys + changed.keys + deleted
