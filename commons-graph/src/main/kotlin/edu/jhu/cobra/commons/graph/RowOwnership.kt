package edu.jhu.cobra.commons.graph

import edu.jhu.cobra.commons.graph.storage.IStorage
import edu.jhu.cobra.commons.graph.storage.StorageDelegate

// Design: docs/design-row-ownership.md#abcmultiplegraph-holdsrownode-abcnode-requireclaim-boolean-rolematches-int---boolean---true--boolean

@PublishedApi
internal fun IStorage.includesStorageOf(node: AbcNode): Boolean {
    var current: IStorage = this
    while (!node.doUseStorage(current)) {
        current = (current as? StorageDelegate)?.delegate ?: return false
    }
    return true
}

// Read the expected ID only after the row exists and its stored ID has been read.
@PublishedApi
internal inline fun IStorage.hasNodeAt(row: Int, id: () -> NodeID): Boolean =
    containsNode(row) && lookupNodeId(row) == id()

/**
 * Whether the row of [node] lies in this graph's storage and is held as the caller requires, and whether the row has
 * the role the caller tests. The checks run in this order and stop at the first that fails:
 *
 * 1. the storage [node] uses is [storage] or a delegate of it, found by following [StorageDelegate.delegate];
 * 2. the row [AbcNode.storageId] exists in [storage];
 * 3. that row carries the ID of [node];
 * 4. the claim holds: when this graph has a node of the ID of [node], that node is at the same row; when it has none,
 *    the claim holds only if [requireClaim] is false (a node of another graph that this graph has not claimed yet);
 * 5. [roleMatches] returns true for the row.
 *
 * [roleMatches] runs once and last, so it reads a row that exists, carries the ID and holds the claim. It reads the
 * row of [storage]; a property the node's wrapper overrides plays no part. The function reads and writes nothing else.
 * Cost: one pass along the delegate chain, one row probe, one ID read, one node lookup and one [roleMatches] call.
 *
 * @param node The node to test; it may belong to another graph on the same storage chain.
 * @param requireClaim Whether a node this graph has not registered fails the claim.
 * @param roleMatches The role test of the caller for the row of [node]; it accepts every row by default.
 */
public inline fun AbcMultipleGraph<*, *>.holdsRow(
    node: AbcNode,
    requireClaim: Boolean,
    roleMatches: (Int) -> Boolean = { true },
): Boolean {
    val row = node.storageId
    val persisted =
        storage.includesStorageOf(node) && storage.hasNodeAt(row) { node.id }
    return persisted && (getNode(node.id)?.let { it.storageId == row } ?: !requireClaim) && roleMatches(row)
}
