package edu.jhu.cobra.commons.graph.storage

import edu.jhu.cobra.commons.graph.GraphWrite

// Design: docs/design-indexed-prepend.md#contentaccessprependindexedid-key-alreadyrecorded-prepended-record-boolean

/**
 * Adds one entry to the stored list [key] of edge [id] and records it in the caller's membership index.
 *
 * Returns false and writes nothing when [alreadyRecorded]. Otherwise it calls [prepended] once for the new list, writes
 * it with one `setEdgeContents` call, reads the value the ACTIVE layer holds for [key] once, and passes that value, not
 * the list written, to [record]; the index so follows the value the storage holds. The storage may hold a value that
 * differs from the one written, for example the merge of the write with content already in the layer.
 *
 * The caller holds the storage critical section. The function takes no lock.
 *
 * @param R The stored list type.
 * @param id The edge storage id.
 * @param key The registered property of the list.
 * @param alreadyRecorded Whether the caller's membership index already holds the entry.
 * @param prepended The list with the entry added to the stored list the caller read.
 * @param record Records the entry against the value the ACTIVE layer holds after the write.
 * @return True when the entry was written and recorded; false when it was already recorded.
 * @throws IllegalStateException when the ACTIVE layer holds no value for [key] after the write.
 */
context(scope: GraphWrite<*>)
public inline fun <R : Any> ContentAccess.prependIndexed(
    id: Int,
    key: PropertyKey<R>,
    alreadyRecorded: Boolean,
    prepended: () -> R,
    record: (R) -> Unit,
): Boolean {
    scope.checkWrite()
    if (alreadyRecorded) return false
    setEdgeContents(id, mapOf(key.name to PropertyValue.capture(key, prepended())))
    record(checkNotNull(getEdgeContent(id, key.name, StorageLayer.ACTIVE)).get(key))
    return true
}
