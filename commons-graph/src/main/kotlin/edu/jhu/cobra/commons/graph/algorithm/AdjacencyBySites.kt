package edu.jhu.cobra.commons.graph.algorithm

// Design: docs/design-algorithm-adjacency-by-sites.md#adjacencybysites

/**
 * Projects a two-step relation over [vertices]—from each vertex to its intermediate [sites], and from each site to
 * its [targets]—into a map from each vertex key [idOf] to the distinct target keys of all its sites.
 *
 * Every vertex receives an entry in the order of [vertices], even when it has no sites or its sites have no targets
 * (its set is empty). Within each vertex, targets keep their first-occurrence order across sites. A target key that
 * is not a vertex key stays in the target set and receives no map entry. Keys are expected to be distinct; if [idOf]
 * yields an equal key twice, the later vertex replaces the earlier set and keeps the first position.
 *
 * [cancel] runs once per vertex immediately before [sites]; [sites] is called once per vertex and [targets] once per
 * site, in vertex then site order, reading each returned sequence lazily once without copying.
 *
 * @param V The vertex type.
 * @param S The intermediate site type.
 * @param K The key type; equality and hash code determine key distinctness in the map and target sets.
 * @param vertices The outer vertices in the order their keys appear in the result; read once.
 * @param idOf Extracts the map key of a vertex.
 * @param sites Produces the intermediate sites of a vertex; called once per vertex and read lazily once.
 * @param targets Produces the target keys of a site; called once per site and read lazily once.
 * @param cancel Cancellation check invoked once per vertex before [sites].
 * @return A map in vertex encounter order mapping each vertex key to a set of distinct target keys in first-seen
 *   order.
 */
public fun <V, S, K> adjacencyBySites(
    vertices: Sequence<V>,
    idOf: (V) -> K,
    sites: (V) -> Sequence<S>,
    targets: (S) -> Sequence<K>,
    cancel: () -> Unit = {},
): Map<K, Set<K>> {
    val graph = LinkedHashMap<K, Set<K>>()
    for (vertex in vertices) {
        cancel()
        graph[idOf(vertex)] = sites(vertex).flatMap(targets).toSet()
    }
    return graph
}
