package edu.jhu.cobra.commons.graph.algorithm

// Design: docs/design-algorithm-parallel-targets.md#paralleltargetv-lvertex-v-labels-setl

/**
 * A resolved target vertex paired with the union of labels collected across every edge reaching that target.
 *
 * @param V The resolved vertex type.
 * @param L The label type.
 * @property vertex The resolved vertex.
 * @property labels The distinct labels collected from the edges to [vertex].
 */
public data class ParallelTarget<out V, out L>(
    public val vertex: V,
    public val labels: Set<L>,
)

/**
 * Groups the edges of this sequence by their target, unions each target's labels, resolves each distinct target once,
 * and orders the resolved vertices by [position] then [tie], keeping first-edge encounter order when both keys match.
 *
 * [targetOf] and [labelsOf] run once per edge; [resolve] runs once per distinct target in first-edge order;
 * [position] and [tie] run once per resolved vertex.
 *
 * @param E The edge type.
 * @param T The target key type; equality and hash code identify parallel edges.
 * @param V The resolved vertex type.
 * @param L The label type.
 * @param targetOf The target key of an edge.
 * @param labelsOf The labels contributed by an edge.
 * @param resolve Resolves a distinct target key to its vertex.
 * @param position The source coordinate of a resolved vertex.
 * @param tie The tie-breaker identifier of a resolved vertex.
 * @return The resolved targets with their unioned label sets, ordered by position then tie identifier.
 */
public fun <E, T, V, L> Sequence<E>.parallelTargets(
    targetOf: (E) -> T,
    labelsOf: (E) -> Iterable<L>,
    resolve: (T) -> V,
    position: (V) -> SourcePosition,
    tie: (V) -> String,
): List<ParallelTarget<V, L>> {
    val grouped = LinkedHashMap<T, MutableSet<L>>()
    for (edge in this) {
        grouped.getOrPut(targetOf(edge), ::LinkedHashSet).addAll(labelsOf(edge))
    }
    return grouped.entries
        .asSequence()
        .map { (target, labels) -> ParallelTarget(resolve(target), labels) }
        .sortedByPosition(position = { position(it.vertex) }, tie = { tie(it.vertex) })
}
