package edu.jhu.cobra.commons.graph.algorithm

// Design: docs/design-algorithm-edge-targets.md#sequenceetargetsandownersendpoints-e---k-targets-e---sett-owner-e---o

/**
 * Indexes targets and owners in one pass over the edges, with one map assignment per edge and one
 * set insertion per edge and target pair. Exceptions from the supplied functions propagate unchanged.
 *
 * @param endpoints The key of each edge, read once.
 * @param targets The set selected by each edge, read once and retained without copying.
 * @param owner The owner of an edge, read once only when the edge selects at least one target.
 * @return The last target set for each endpoint key and the distinct owners of each target in
 *   first-encounter order across all edges, including those with a repeated key.
 */
public fun <E, K, T, O> Sequence<E>.targetsAndOwners(
    endpoints: (E) -> K,
    targets: (E) -> Set<T>,
    owner: (E) -> O,
): Pair<Map<K, Set<T>>, Map<T, Set<O>>> {
    val byEndpoints = HashMap<K, Set<T>>()
    val owners = HashMap<T, MutableSet<O>>()
    for (edge in this) {
        val selected = targets(edge)
        byEndpoints[endpoints(edge)] = selected
        if (selected.isEmpty()) continue
        val edgeOwner = owner(edge)
        for (target in selected) owners.getOrPut(target, ::LinkedHashSet).add(edgeOwner)
    }
    return byEndpoints to owners
}
