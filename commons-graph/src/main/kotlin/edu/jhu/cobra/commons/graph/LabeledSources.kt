package edu.jhu.cobra.commons.graph

// Design: docs/design-labeled-sources.md#labeledsourcesedges-resolve-labels

/**
 * The pairs of a source and a label of the incoming Edges [edges] of one Node: the source of each Edge is resolved
 * once, and one pair is made for each label of the Edge. The pairs are read into a list before the function returns,
 * so no lazy read of the graph outlives a critical section that the caller holds around the call.
 *
 * [resolve] is called once per Edge and [labels] once per Edge after it, in the order of [edges]; a failure of
 * [resolve], such as a source the graph does not hold, reaches the caller unchanged.
 *
 * @param S The resolved source type.
 * @param L The label type.
 * @param edges The incoming Edges of one Node, in the order to read them; read once.
 * @param resolve The source of an Edge.
 * @param labels The labels of an Edge, in the order to list them.
 * @return The pairs in the order of [edges], and of the labels of each Edge within it.
 */
public fun <E, S, L> labeledSources(
    edges: Sequence<E>,
    resolve: (E) -> S,
    labels: (E) -> Iterable<L>,
): List<Pair<S, L>> {
    val pairs = ArrayList<Pair<S, L>>()
    for (edge in edges) {
        val source = resolve(edge)
        for (label in labels(edge)) pairs.add(source to label)
    }
    return pairs
}
