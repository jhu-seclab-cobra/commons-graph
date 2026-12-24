package edu.jhu.cobra.commons.graph.record

import edu.jhu.cobra.commons.graph.poset.Label

// Design: docs/design-loop-record-operations.md#design-overview

/**
 * List references in binding, path, entry value and back-edge order. Each back edge contributes its [source],
 * its [label] unless the mapping returns null, and its value. All other fields use [node].
 * Each field is mapped once and mapper failures propagate unchanged.
 */
public fun <N> LoopRecord<N>.references(
    node: (N) -> Int,
    label: (Label) -> Int?,
    source: (N) -> Int,
): List<Int> = buildList {
    for (row in bindings) {
        add(node(row.binding))
        add(node(row.path))
        row.entryValues.mapTo(this, node)
        for (edge in row.backEdges) {
            add(source(edge.source))
            label(edge.label)?.let(::add)
            add(node(edge.value))
        }
    }
}

/**
 * Copy each binding in order, replacing its back edges with matching [arrivals] in arrival order.
 * Exclude values marked by [isSelf]. A binding without a match gets an empty list.
 */
public fun <N> List<LoopBinding<N>>.withBackEdges(
    arrivals: Iterable<Pair<N, BackEdgeValue<N>>>,
    isSelf: (LoopBinding<N>, BackEdgeValue<N>) -> Boolean,
): List<LoopBinding<N>> {
    val groups = arrivals.groupBy({ it.first }, { it.second })
    return map { binding ->
        binding.copy(backEdges = groups[binding.binding].orEmpty().filterNot { edge -> isSelf(binding, edge) })
    }
}
