package edu.jhu.cobra.commons.graph

import edu.jhu.cobra.commons.graph.AbcMultipleGraph.Companion.PROP_NODE_ID
import edu.jhu.cobra.commons.graph.poset.LABEL_PROP
import edu.jhu.cobra.commons.graph.storage.IStorage
import edu.jhu.cobra.commons.graph.storage.criticalSection
import edu.jhu.cobra.commons.value.StrVal

// Design: docs/design-graph.md#abcmultiplegraph

/** Graph rows in Storage. OTHER denotes a Label or a parent link between Labels. */
public enum class RowKind { GRAPH_NODE, GRAPH_EDGE, OTHER }

/** Returns the text ID on node row [storageId], or null when the row carries no text ID. */
public fun IStorage.lookupNodeId(storageId: Int): NodeID? = (getNodeProperty(storageId, PROP_NODE_ID) as? StrVal)?.core

/** Returns the Node ID of [storageId]. A row without a text ID raises [IllegalStateException]. */
public fun IStorage.getNodeId(storageId: Int): NodeID =
    lookupNodeId(storageId) ?: error("Storage row $storageId misses $PROP_NODE_ID")

/** Classifies node row [storageId]. A row with neither a Node ID nor a Label raises [IllegalStateException]. */
public fun IStorage.getNodeRowKind(storageId: Int): RowKind = criticalSection {
    when {
        lookupNodeId(storageId) != null -> RowKind.GRAPH_NODE
        getNodeProperty(storageId, LABEL_PROP) is StrVal -> RowKind.OTHER
        else -> error(
            "Storage row $storageId is neither a graph node (no $PROP_NODE_ID) " +
                "nor a label row (no $LABEL_PROP): ${getNodeProperties(storageId)}",
        )
    }
}

/** Classifies edge row [edgeId]. Unknown or mismatched endpoint kinds raise [IllegalStateException]. */
public fun IStorage.getEdgeRowKind(edgeId: Int): RowKind = criticalSection {
    val (src, dst) = getEdgeStructure(edgeId)
    val kind = getNodeRowKind(src)
    check(kind == getNodeRowKind(dst)) { "Storage edge $edgeId joins a graph node and a label row" }
    if (kind == RowKind.GRAPH_NODE) RowKind.GRAPH_EDGE else RowKind.OTHER
}
