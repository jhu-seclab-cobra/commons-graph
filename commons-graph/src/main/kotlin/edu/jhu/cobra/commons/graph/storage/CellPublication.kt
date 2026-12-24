package edu.jhu.cobra.commons.graph.storage

import edu.jhu.cobra.commons.graph.GraphWrite

// Design: docs/design-cell-publication.md#contentaccesspublishcellid-family-cell-membership-prepare-record-anchor-onnewcell

/**
 * Publishes one cell of an indexed family of edge [id], with its membership anchor when the cell is new.
 *
 * Reads the stored cell in the ACTIVE layer once and gets the caller's membership index entry from it through
 * [membership]. Calls [prepare] once for the new root. When that root is the stored instance, it returns with no write
 * and no further call. Otherwise it writes the cell, together with the anchor when the cell was absent and [anchor] is
 * given, in one `setEdgeContents` call; then, for an absent cell, calls [onNewCell]; then calls [record] with the index
 * entry and the root written.
 *
 * The caller holds the storage critical section. The function takes no lock.
 *
 * @param T The root type of a cell.
 * @param M The membership index entry of one cell.
 * @param id The edge storage id.
 * @param family The registered family; its name is the property of the anchor.
 * @param cell The property name of the cell.
 * @param membership The index entry that follows the stored root, or the absent value for an absent cell.
 * @param prepare The new root from the stored root and its index entry; the stored instance when nothing changes.
 * @param record Records the change against the index entry and the root written.
 * @param anchor The new anchor members from the old ones, used only when the cell was absent; null writes no anchor.
 * @param onNewCell Runs after the write of an absent cell; null runs nothing.
 */
context(scope: GraphWrite<*>)
@Suppress("LongParameterList") // Each caller rule is its own function; a holder of them would allocate per call.
public fun <T : Any, M> ContentAccess.publishCell(
    id: Int,
    family: IndexedPropertyKey<T>,
    cell: String,
    membership: (T?) -> M,
    prepare: (T?, M) -> T,
    record: (M, T) -> Unit,
    anchor: ((List<String>) -> List<String>)? = null,
    onNewCell: (() -> Unit)? = null,
) {
    scope.checkWrite()
    val stored = getEdgeContent(id, cell, StorageLayer.ACTIVE)?.get(family)
    val entry = membership(stored)
    val updated = prepare(stored, entry)
    if (updated === stored) return
    val change = linkedMapOf<String, PropertyValue?>(cell to PropertyValue.capture(family, updated))
    if (stored == null && anchor != null) {
        val members = getEdgeContent(id, family.name, StorageLayer.ACTIVE)?.members(family).orEmpty()
        change[family.name] = PropertyValue.membership(family, anchor(members))
    }
    setEdgeContents(id, change)
    if (stored == null) onNewCell?.invoke()
    record(entry, updated)
}
