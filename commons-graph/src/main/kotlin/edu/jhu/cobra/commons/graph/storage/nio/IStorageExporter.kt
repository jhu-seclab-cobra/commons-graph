package edu.jhu.cobra.commons.graph.storage.nio

import edu.jhu.cobra.commons.graph.storage.IStorage
import java.nio.file.Path

// Design: docs/design-storage.md#storage-exportimport

/**
 * Filter function for selecting entities in storage based on their Int ID.
 */
public typealias EntityFilter = (Int) -> Boolean

public interface IStorageExporter {
    /**
     * Exports data from an [IStorage] object to a destination file specified by [dstFile].
     *
     * An edge is exported only when both endpoint nodes are exported.
     *
     * @param dstFile The path to the destination file.
     * @param from The [IStorage] object from which to export data.
     * @param predicate An [EntityFilter] on node and edge IDs. By default, it accepts all IDs.
     * @return The path to the exported file.
     */
    public fun export(
        dstFile: Path,
        from: IStorage,
        predicate: EntityFilter = { true },
    ): Path
}

internal fun IStorage.findEdgesForExport(
    exportedNodeIDs: Set<Int>,
    predicate: EntityFilter,
): Sequence<Pair<Int, IStorage.EdgeStructure>> =
    edgeIDs
        .asSequence()
        .filter(predicate)
        .mapNotNull { edgeId ->
            val edge = getEdgeStructure(edgeId)
            if (edge.src in exportedNodeIDs && edge.dst in exportedNodeIDs) edgeId to edge else null
        }
