package edu.jhu.cobra.commons.graph.storage

import edu.jhu.cobra.commons.graph.storage.IStorage.EdgeStructure

// Design: docs/design-observed-images.md#design-overview

/** The plain reads of [storage]; they report no supplier and give no supplied exact read. */
internal class PlainReads(
    private val storage: ContentStorage,
) : ObservedReads {
    override fun identity(id: Int) = Unit

    override fun nodeContents(id: Int): ContentMap = storage.nodeContents(id)

    override fun edgeContents(id: Int): ContentMap = storage.edgeContents(id)

    override fun edgeStructure(id: Int): EdgeStructure = storage.getEdgeStructure(id)

    override fun incoming(
        id: Int,
        groups: Set<String>?,
    ): Set<Int> = if (groups == null) storage.getIncomingEdges(id) else storage.getIncomingEdges(id, groups)

    override fun outgoing(
        id: Int,
        groups: Set<String>?,
    ): Set<Int> = if (groups == null) storage.getOutgoingEdges(id) else storage.getOutgoingEdges(id, groups)
}
