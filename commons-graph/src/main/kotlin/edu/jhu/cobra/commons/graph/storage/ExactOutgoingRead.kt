package edu.jhu.cobra.commons.graph.storage

import edu.jhu.cobra.commons.graph.AbcMultipleGraph
import edu.jhu.cobra.commons.graph.NodeID
import edu.jhu.cobra.commons.value.IValue

// Design: docs/design-adjacency-reads.md#abcmultiplegraphreadexactoutgoingprojection-source-kinds-key-supplied

/**
 * Iterates the registered destination IDs of the selected edges. An observer can use [edgeIds] to capture
 * each edge in its own read scope without first resolving the destination. Consume within the lookup's
 * critical section for a consistent view.
 */
public class ExactOutgoingRead @PublishedApi internal constructor(
    private val graph: AbcMultipleGraph<*, *>,
    public val edgeIds: Set<Int>,
) : Sequence<NodeID> {
    override fun iterator(): Iterator<NodeID> =
        edgeIds.asSequence().mapNotNull { graph.resolveNodeId(graph.storage.getEdgeStructure(it).dst) }.iterator()
}

/**
 * Returns the registered destination IDs for [source], [kinds] and the complete [key]. An unsupported
 * [projection] returns null so the caller can scan instead. A supported miss returns an empty sequence.
 *
 * [kinds] is called once and only on a supported storage, so an unsupported read encodes nothing. On a supported
 * storage [supplied] is called once with those kinds and may return the rows its own source holds; null falls
 * through to [ExactAdjacencyReads.getExactOutgoingEdges]. One projection check, and one read.
 *
 * @param kinds The destination kinds to select, as the stored values of the projection's kind property.
 * @param supplied A read that takes precedence over the storage's own exact read, or null for none.
 */
public inline fun AbcMultipleGraph<*, *>.readExactOutgoing(
    projection: AdjacencyProjection,
    source: Int,
    kinds: () -> Set<IValue>,
    key: IValue,
    supplied: (Set<IValue>) -> Set<Int>? = { null },
): ExactOutgoingRead? {
    val exact = storage as? ExactAdjacencyReads
    if (exact == null || exact.adjacencyProjection != projection) return null
    val selected = kinds()
    return ExactOutgoingRead(this, supplied(selected) ?: exact.getExactOutgoingEdges(source, selected, key))
}
