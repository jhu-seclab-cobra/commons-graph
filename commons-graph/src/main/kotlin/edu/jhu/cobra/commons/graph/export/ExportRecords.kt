package edu.jhu.cobra.commons.graph.export

import edu.jhu.cobra.commons.graph.AbcEdge
import edu.jhu.cobra.commons.graph.RowKind
import edu.jhu.cobra.commons.graph.getEdgeRowKind
import edu.jhu.cobra.commons.graph.poset.IPoset
import edu.jhu.cobra.commons.graph.storage.IStorage
import edu.jhu.cobra.commons.value.IValue
import edu.jhu.cobra.commons.value.toJsonTree

// Design: docs/design-export-records.md#function-specifications

/**
 * Builds the export record of every edge between graph rows of [storage], in a total order.
 *
 * An edge joining a graph row and a label row, or a row of neither kind, is a corrupt storage; a parent link
 * between two label rows is no record. Each record is a map with the keys `from`, `to`, `type`, `label` and
 * `props`: the source and destination Node IDs, the edge type name, the sorted label texts and the properties in key
 * order as [toSortedJsonProperties] gives them. The records are ordered by source Node ID, destination Node ID,
 * type name, the label texts joined by a comma and finally the edge tag, which is no record key.
 *
 * @param storage the storage whose edge rows are exported
 * @param graphEdges the wrappers of the edges, each storage edge of kind [RowKind.GRAPH_EDGE] exactly once
 * @return one record per edge of kind [RowKind.GRAPH_EDGE]
 * @throws IllegalStateException when two wrappers share one storage edge, a graph edge has no wrapper, or an
 *   edge row joins a graph row and a label row
 */
public fun edgeRecords(
    storage: IStorage,
    graphEdges: Sequence<AbcEdge>,
): List<Map<String, Any?>> {
    val edges =
        buildMap {
            for (edge in graphEdges) {
                check(put(edge.storageId, edge) == null) { "Storage edge ${edge.storageId} has multiple graph wrappers" }
            }
        }
    return storage.edgeIDs
        .filter { storage.getEdgeRowKind(it) == RowKind.GRAPH_EDGE }
        .map { edgeId ->
            val edge = checkNotNull(edges[edgeId]) { "Storage edge $edgeId has no typed graph wrapper" }
            edge.eTag to edgeRecord(edge)
        }.sortedWith(
            compareBy<Pair<String, Map<String, Any?>>> { it.second["from"] as String }
                .thenBy { it.second["to"] as String }
                .thenBy { it.second["type"] as String }
                .thenBy { (it.second["label"] as List<*>).joinToString(",") }
                .thenBy { it.first },
        ).map { it.second }
}

private fun edgeRecord(edge: AbcEdge): Map<String, Any?> =
    linkedMapOf(
        "from" to edge.srcNid,
        "to" to edge.dstNid,
        "type" to edge.type.name,
        "label" to edge.labels.map { it.core }.sorted(),
        "props" to edge.asMap().toSortedJsonProperties(emptySet()),
    )

/**
 * Builds one export record per named parent link of each label of [poset], read through the poset and never as
 * node rows. [IPoset.allLabels] adds the structural bounds, which have no parents. Each record is a map with the
 * keys `label`, `parent` and `name`, in that key order; the records are ordered by label text, parent text and
 * link name.
 *
 * @param poset the label hierarchy to export
 * @return the records of every parent link
 */
public fun labelOrderRecords(poset: IPoset): List<Map<String, Any?>> =
    poset.allLabels
        .flatMap { label ->
            poset.getParents(label).map { (name, parent) ->
                linkedMapOf<String, Any?>("label" to label.core, "parent" to parent.core, "name" to name)
            }
        }.sortedWith(
            compareBy<Map<String, Any?>> { it["label"] as String }
                .thenBy { it["parent"] as String }
                .thenBy { it["name"] as String },
        )

/**
 * Drops the entries whose key is in [promoted], the keys a caller writes as record fields of their own, orders
 * the rest by key and projects each value with [toJsonTree].
 *
 * @param promoted the keys to drop
 * @return a map that iterates in key order and holds JSON trees
 */
public fun Map<String, IValue>.toSortedJsonProperties(promoted: Set<String>): Map<String, Any?> =
    entries
        .filter { it.key !in promoted }
        .sortedBy { it.key }
        .associateTo(LinkedHashMap()) { it.key to it.value.toJsonTree() }
