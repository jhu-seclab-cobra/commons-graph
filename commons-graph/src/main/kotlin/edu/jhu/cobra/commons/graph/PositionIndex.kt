package edu.jhu.cobra.commons.graph

import edu.jhu.cobra.commons.graph.poset.Label
import edu.jhu.cobra.commons.graph.storage.StorageLayer

// Design: docs/design-position-index.md#positionindexp-e-r

/**
 * The outgoing edges of nodes grouped by position, with the selection of each node and position cached.
 *
 * [at] reads the outgoing edges of a node once, puts each edge in the group of its position, and calls [select] once
 * per node and position for the edges of that group. A later call for the same node and position returns the cached
 * result; a call for another position of the same node reads no edge.
 *
 * Not thread-safe: one owner calls every operation. The class takes no lock; a caller that needs the read and the
 * selection to see one state passes it to [at] as `within`.
 *
 * @param P The position type, compared by `equals` and `hashCode`.
 * @param E The edge type.
 * @param R The type of one selected result.
 * @param outgoing The outgoing edges of a node.
 * @param positionOf The position of an edge.
 * @param select The results for the edges of one position, in the order the caller keeps; it gets no edge of another
 *   position and an empty list for a position no edge holds.
 */
public class PositionIndex<P, E, R>(
    private val outgoing: (NodeID) -> Sequence<E>,
    private val positionOf: (E) -> P,
    private val select: (P, List<E>) -> List<R>,
) {
    private val groups = HashMap<NodeID, Map<P, List<E>>>()

    private val selected = HashMap<Pair<NodeID, P>, List<R>>()

    /**
     * The selection of [node] at [position].
     *
     * @param within Runs the read and the selection of a cache miss; it must return what its argument returns. It is
     *   not called for a cached result.
     */
    public fun at(
        node: NodeID,
        position: P,
        within: (() -> List<R>) -> List<R> = { it() },
    ): List<R> =
        selected.getOrPut(node to position) {
            within {
                select(position, groups.getOrPut(node) { outgoing(node).groupBy(positionOf) }[position].orEmpty())
            }
        }
}

/**
 * The results for the [labels] of one edge, each built by [emit] from the label and the layer that holds it: the
 * active layer when the label is in `labelsIn(StorageLayer.ACTIVE)`, otherwise the frozen layer when it is in
 * `labelsIn(StorageLayer.FROZEN)`. A label in neither layer gives no result. The results keep the order of [labels].
 *
 * Each layer is read once. A null set of a layer holds no label.
 */
public inline fun <R> labelsByLayer(
    labels: Iterable<Label>,
    labelsIn: (StorageLayer) -> Set<Label>?,
    emit: (Label, StorageLayer) -> R,
): List<R> {
    val active = labelsIn(StorageLayer.ACTIVE).orEmpty()
    val frozen = labelsIn(StorageLayer.FROZEN).orEmpty()
    return labels.mapNotNull { label ->
        when (label) {
            in active -> emit(label, StorageLayer.ACTIVE)
            in frozen -> emit(label, StorageLayer.FROZEN)
            else -> null
        }
    }
}
