package edu.jhu.cobra.commons.graph.storage

import edu.jhu.cobra.commons.graph.EdgeDirection

// Design: docs/design-supplied-edge-walk.md#suppliededgereadswalksuppliededgesnoderow-direction-observe-accepttag-resolveendpoint-build

/**
 * Walks the supplied incident edges of [nodeRow] in [direction], keeping each edge whose tag [acceptTag] accepts
 * and whose both endpoints [resolveEndpoint] resolves, reporting its structure's suppliers to [observe] before
 * calling [build], and offering a delayed read of its supplied contents that reports its suppliers to [observe]
 * only when invoked. Returns an empty sequence when [nodeRow] is null.
 *
 * @param E The caller's endpoint type.
 * @param R The caller's edge record type.
 * @param nodeRow The storage row of the node, or null when the graph holds no row for it.
 * @param direction Whether to walk outgoing or incoming edges of [nodeRow].
 * @param observe Receives the contributing [WriteBuffer] suppliers of each kept edge's structure and of its
 *   contents when forced.
 * @param acceptTag Decides whether an edge with the given tag is kept.
 * @param resolveEndpoint Resolves a logical endpoint row ID, or returns null to drop the edge before reporting.
 * @param build Constructs the caller's edge record from the resolved endpoints, tag, and delayed contents read.
 */
public inline fun <E : Any, R : Any> SuppliedEdgeReads.walkSuppliedEdges(
    nodeRow: Int?,
    direction: EdgeDirection,
    noinline observe: (Set<WriteBuffer>) -> Unit,
    crossinline acceptTag: (String) -> Boolean,
    crossinline resolveEndpoint: (Int) -> E?,
    crossinline build: (src: E, dst: E, tag: String, contents: () -> ContentMap) -> R,
): Sequence<R> {
    if (nodeRow == null) return emptySequence()
    val ids =
        when (direction) {
            EdgeDirection.OUTGOING -> getSuppliedOutgoingEdges(nodeRow).value
            EdgeDirection.INCOMING -> getSuppliedIncomingEdges(nodeRow).value
        }
    return ids.asSequence().mapNotNull { id ->
        val structure = getSuppliedEdgeStructure(id)
        val edge = structure.value
        val src = if (acceptTag(edge.tag)) resolveEndpoint(edge.src) else null
        val dst = if (src != null) resolveEndpoint(edge.dst) else null
        if (src == null || dst == null) {
            null
        } else {
            observe(structure.suppliers)
            build(src, dst, edge.tag) { getSuppliedEdgeContents(id).observed(observe) }
        }
    }
}
