package edu.jhu.cobra.commons.graph.storage.nio

import edu.jhu.cobra.commons.graph.storage.IStorage
import edu.jhu.cobra.commons.graph.storage.logCompletion
import io.github.oshai.kotlinlogging.KotlinLogging
import java.nio.file.Path
import kotlin.io.path.exists
import kotlin.io.path.fileSize
import kotlin.io.path.isDirectory
import kotlin.io.path.notExists

// Design: docs/design-storage.md#storage-exportimport

private val operationLogger = KotlinLogging.logger {}

/**
 * Exports and imports nodes and edges from storage to a CSV directory.
 *
 * Node CSV format: __nid__ structural column + property columns.
 * Edge CSV format: __eid__, __src__, __dst__, __tag__ structural columns + property columns.
 * Format details live in [NativeCsvFormat]; streaming lives in [NativeCsvWriter] and
 * [NativeCsvReader].
 */
public object NativeCsvIOImpl : IStorageExporter, IStorageImporter {
    override fun isValidFile(file: Path): Boolean {
        if (file.notExists() || !file.isDirectory()) return false
        val nodeFile = file.resolve(NativeCsvFormat.NODE_FILE)
        val edgeFile = file.resolve(NativeCsvFormat.EDGE_FILE)
        return nodeFile.exists() && nodeFile.fileSize() > 0 && edgeFile.exists() && edgeFile.fileSize() > 0
    }

    override fun export(
        dstFile: Path,
        from: IStorage,
        predicate: EntityFilter,
    ): Path {
        NativeCsvWriter(path = dstFile).use { writer ->
            val nodeIDs = from.nodeIDs.filterTo(LinkedHashSet(), predicate)
            nodeIDs.forEach { nodeId ->
                writer.writeNode(nodeId.toString(), from.getNodeProperties(nodeId))
            }
            from.findEdgesForExport(nodeIDs, predicate).forEach { (edgeId, edge) ->
                val (src, dst, tag) = edge
                writer.writeEdge(edgeId.toString(), src.toString(), dst.toString(), tag, from.getEdgeProperties(edgeId))
            }
            for (name in from.metaNames) {
                val value = from.getMeta(name) ?: continue
                writer.writeMeta(name, value)
            }
        }
        return dstFile
    }

    override fun import(
        srcFile: Path,
        into: IStorage,
        predicate: EntityFilter,
    ): IStorage = importRows(srcFile, into, predicate)

    /**
     * Imports the entire graph and returns its destination node IDs in CSV row order.
     */
    public fun importWithNodeOrder(srcFile: Path, into: IStorage): List<Int> =
        buildList { importRows(srcFile, into, predicate = { true }) { add(it) } }

    private fun importRows(
        srcFile: Path,
        into: IStorage,
        predicate: EntityFilter,
        onNodeImported: ((Int) -> Unit)? = null,
    ): IStorage {
        val started = System.nanoTime()
        NativeCsvReader(path = srcFile).use { reader ->
            val (nodeStringToInt, filteredNodeIds) = importNodes(reader, into, predicate, onNodeImported)
            reader.readEdges().forEach { record ->
                if (isFilteredOut(record.edgeId, predicate)) return@forEach
                if (record.src in filteredNodeIds || record.dst in filteredNodeIds) return@forEach
                val srcInt =
                    requireNotNull(nodeStringToInt[record.src]) {
                        "Edge references unknown source node '${record.src}'"
                    }
                val dstInt =
                    requireNotNull(nodeStringToInt[record.dst]) {
                        "Edge references unknown destination node '${record.dst}'"
                    }
                into.addEdge(srcInt, dstInt, record.tag, record.properties)
            }
            reader.readMeta().forEach { (name, value) -> into.setMeta(name, value) }
        }
        logCompletion(operationLogger, "import", into, started)
        return into
    }

    private fun importNodes(
        reader: NativeCsvReader,
        into: IStorage,
        predicate: EntityFilter,
        onNodeImported: ((Int) -> Unit)?,
    ): Pair<Map<String, Int>, Set<String>> {
        val nodeStringToInt = HashMap<String, Int>()
        val filteredNodeIds = HashSet<String>()
        reader.readNodes().forEach { (nodeId, props) ->
            if (isFilteredOut(nodeId, predicate)) {
                filteredNodeIds.add(nodeId)
                return@forEach
            }
            val storageId = into.addNode(props)
            nodeStringToInt[nodeId] = storageId
            onNodeImported?.invoke(storageId)
        }
        return nodeStringToInt to filteredNodeIds
    }

    /**
     * Applies the [EntityFilter] to a CSV entity ID column. The filter operates on the
     * original storage Int IDs; an ID that does not parse as Int (hand-edited CSV) has no
     * original Int identity and is never filtered.
     */
    private fun isFilteredOut(
        entityId: String,
        predicate: EntityFilter,
    ): Boolean {
        val originalId = entityId.toIntOrNull() ?: return false
        return !predicate(originalId)
    }
}
