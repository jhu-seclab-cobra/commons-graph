package edu.jhu.cobra.commons.graph.storage

import edu.jhu.cobra.commons.value.IValue

// Design: docs/design-adjacency-reads.md#istoragereadexactoutgoingprojection-source-kinds-key-supplied

/**
 * Returns the IDs of the exact adjacency rows of [source] for the destination kinds that [kinds] gives and the
 * complete [key], when this storage is [ExactAdjacencyReads] with the constructor projection [projection]; returns null
 * otherwise, so that the caller reads the adjacency by its own scan. A null result means "unsupported", and an empty
 * set means "supported, no row".
 *
 * [kinds] is called once and only on a supported storage, so an unsupported read encodes nothing. On a supported
 * storage [supplied] is called once with those kinds and may return the rows its own source holds; null falls
 * through to [ExactAdjacencyReads.getExactOutgoingEdges]. One projection check, and one read.
 *
 * @param kinds The destination kinds to select, as the stored values of the projection's kind property.
 * @param supplied A read that takes precedence over the storage's own exact read, or null for none.
 */
public inline fun IStorage.readExactOutgoing(
    projection: AdjacencyProjection,
    source: Int,
    kinds: () -> Set<IValue>,
    key: IValue,
    supplied: (Set<IValue>) -> Set<Int>? = { null },
): Set<Int>? {
    val exact = this as? ExactAdjacencyReads
    if (exact == null || exact.adjacencyProjection != projection) return null
    val selected = kinds()
    return supplied(selected) ?: exact.getExactOutgoingEdges(source, selected, key)
}
