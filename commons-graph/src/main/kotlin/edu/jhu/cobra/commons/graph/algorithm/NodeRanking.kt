package edu.jhu.cobra.commons.graph.algorithm

// Design: docs/design-algorithm-component-order.md#noderankingk-public

/**
 * The ranking of the nodes of one graph by the position of each node in the flattened [tarjanScc] order, with the
 * rule that says when new edges may have made it stale.
 *
 * [rebuild] ranks a graph and remembers it. An edge a caller later reports with [observeEdge] marks the ranking
 * dirty only when it ends at a node of [required] and the remembered graph has no such edge; every other edge leaves
 * the ranking as it is. The holder takes no thread-safety measure.
 *
 * Each [rebuild] costs one [tarjanScc] run, and each [observeEdge] costs one lookup in the neighbors of its start.
 */
public class NodeRanking<K> {
    private var rankedGraph: Map<K, Collection<K>> = emptyMap()

    /** The nodes whose new incoming edges make the ranking dirty. */
    public var required: Set<K> = emptySet()

    /** The rank of each node of the last ranked graph; the nodes of the first component have the lowest ranks. */
    public var ranks: Map<K, Int> = emptyMap()
        private set

    /** The number of calls of [rebuild]. */
    public var builds: Int = 0
        private set

    /** Whether an observed edge asked for a new ranking since the last [rebuild]. */
    public var isDirty: Boolean = false
        private set

    /**
     * Reports an edge from [from] to [to]. The ranking becomes dirty when [to] is in [required] and the neighbors of
     * [from] in the last ranked graph do not hold [to]; a [from] without an entry in that graph has no neighbors.
     */
    public fun observeEdge(
        from: K,
        to: K,
    ) {
        if (to in required && to !in rankedGraph[from].orEmpty()) isDirty = true
    }

    /**
     * Ranks [graph] by its [tarjanScc] order, remembers it without a copy and clears the dirty flag. The caller
     * does not mutate [graph] while it is the last ranked graph.
     *
     * @return The new [ranks].
     */
    public fun rebuild(graph: Map<K, Collection<K>>): Map<K, Int> {
        ranks = tarjanScc(graph).flatten().withIndex().associate { (index, node) -> node to index }
        rankedGraph = graph
        isDirty = false
        builds++
        return ranks
    }
}
