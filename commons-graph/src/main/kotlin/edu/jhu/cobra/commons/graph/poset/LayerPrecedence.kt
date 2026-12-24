package edu.jhu.cobra.commons.graph.poset

import edu.jhu.cobra.commons.graph.storage.StorageLayer

// Design: docs/design-layer-precedence.md#selectbylayeredges-labels-active-frozen-contextof-selected-t

/**
 * The edges of one key that the first label of [labels] selects, reading the active layer before the frozen layer.
 *
 * Each label is tried in order. A label that some edge holds in its active labels selects those edges in
 * [StorageLayer.ACTIVE]. Otherwise a label whose context no active label of these edges has selects the edges that
 * hold it in their frozen labels, in [StorageLayer.FROZEN]; a label whose context an active label wrote selects
 * nothing from the frozen layer. The first label that selects edges ends the search and [selected] builds the result
 * from them; the function returns null when no label selects.
 *
 * The active labels are read once per edge. The contexts of the active labels are read at the first label that
 * reaches the frozen test, and the frozen labels, once per edge, at the first label that reaches the frozen read, so
 * a search answered by an active label reads neither. Nothing is decoded here: [selected] runs once, for the chosen
 * edges only.
 *
 * @param E The type of an edge.
 * @param T The type [selected] builds.
 * @param edges The edges of one key, in the order the result keeps.
 * @param labels The labels to try, nearest first.
 * @param active The labels of an edge in the active layer.
 * @param frozen The labels of an edge in the frozen layer.
 * @param contextOf The context of a label; an active label hides the frozen labels of its context.
 * @param selected Builds the result from the chosen edges, the label that chose them and their layer.
 * @return The result of [selected], or null when no label selects an edge.
 */
public inline fun <E, T> selectByLayer(
    edges: List<E>,
    labels: Iterable<Label>,
    active: (E) -> Set<Label>,
    frozen: (E) -> Set<Label>,
    contextOf: (Label) -> Label,
    selected: (List<E>, Label, StorageLayer) -> T,
): T? {
    if (edges.isEmpty()) return null
    val activeLabels = edges.map(active)
    var frozenLabels: List<Set<Label>>? = null
    var written: Set<Label>? = null
    for (label in labels) {
        val inActive = holding(edges, activeLabels, label)
        if (inActive.isNotEmpty()) return selected(inActive, label, StorageLayer.ACTIVE)
        if (contextOf(label) in (written ?: writtenContexts(activeLabels, contextOf).also { written = it })) continue
        val inFrozen = holding(edges, frozenLabels ?: edges.map(frozen).also { frozenLabels = it }, label)
        if (inFrozen.isNotEmpty()) return selected(inFrozen, label, StorageLayer.FROZEN)
    }
    return null
}

/** The edges of [edges] whose labels in [held] include [label], in order; no allocation when there is none. */
@PublishedApi
internal fun <E> holding(
    edges: List<E>,
    held: List<Set<Label>>,
    label: Label,
): List<E> {
    var found: ArrayList<E>? = null
    for (at in edges.indices) {
        if (label in held[at]) (found ?: ArrayList<E>().also { found = it }).add(edges[at])
    }
    return found ?: emptyList()
}
