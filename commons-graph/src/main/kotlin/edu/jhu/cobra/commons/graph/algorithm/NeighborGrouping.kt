package edu.jhu.cobra.commons.graph.algorithm

// Design: docs/design-algorithm-neighbor-grouping.md#design-overview

/**
 * The distinct neighbors of each source in these pairs of a source and an optional neighbor. A pair without a
 * neighbor adds none, so a source that occurs only with null has no entry.
 *
 * The sequence is read once.
 *
 * @return Each source in the order of its first pair with a neighbor, with its neighbors in the order of their
 *   first pair; each neighbor occurs once under its source.
 */
public fun <S, N : Any> Sequence<Pair<S, N?>>.distinctNeighbors(): Map<S, List<N>> =
    neighborSets().mapValues { (_, neighbors) -> neighbors.toList() }

/**
 * The distinct neighbors of each source in these pairs, split under the category of each neighbor; a pair without a
 * neighbor adds none and a source that occurs only with null has no entry.
 *
 * The sequence is read once. [category] is called once per distinct neighbor of a source.
 *
 * @param category The key of a neighbor.
 * @return Each source as in [distinctNeighbors], with the categories of its neighbors in the order of the first
 *   neighbor of each category and the neighbors of a category in the order of their first pair.
 */
public fun <S, N : Any, C> Sequence<Pair<S, N?>>.distinctNeighbors(category: (N) -> C): Map<S, Map<C, List<N>>> =
    neighborSets().mapValues { (_, neighbors) -> neighbors.groupBy(category) }

/**
 * The pairs of a neighbor and the source it was found from, for each source of this sequence.
 *
 * The result is lazy: [neighbors] is called once per source when the result is read, in the order of the sources.
 *
 * @param neighbors The neighbors of a source.
 * @return Each pair once, at its first occurrence, in the order of the sources and then of their neighbors.
 */
public fun <S, N> Sequence<S>.distinctNeighborPairs(neighbors: (S) -> Sequence<N>): Sequence<Pair<N, S>> =
    flatMap { source -> neighbors(source).map { it to source } }.distinct()

private fun <S, N : Any> Sequence<Pair<S, N?>>.neighborSets(): Map<S, Set<N>> {
    val sets = LinkedHashMap<S, MutableSet<N>>()
    for ((source, neighbor) in this) {
        if (neighbor != null) sets.getOrPut(source) { LinkedHashSet() }.add(neighbor)
    }
    return sets
}
