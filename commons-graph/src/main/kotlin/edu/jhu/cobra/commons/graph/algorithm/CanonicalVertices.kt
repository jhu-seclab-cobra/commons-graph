package edu.jhu.cobra.commons.graph.algorithm

import edu.jhu.cobra.commons.graph.NodeID

// Design: docs/design-algorithm-canonical-vertices.md#canonicalvertices

/**
 * Keeps one vertex for each identity among [vertices]: the vertex whose ID is the lowest of the vertices that share
 * that identity. The kept vertices are ordered by the text key of their identity.
 *
 * [identityOf] is called once for each input vertex and [orderKey] once for each kept vertex. IDs are compared as
 * text. Among vertices with equal identity and equal ID the first in input order stays. Two identities with equal
 * keys keep the order of the first input vertex of each identity.
 *
 * @param vertices The candidate vertices; they may repeat and may share an identity.
 * @param identityOf The identity of a vertex; two vertices with equal identities are one value.
 * @param idOf The ID of a vertex.
 * @param orderKey The text key of an identity; it orders the result.
 * @return The kept vertices, one for each identity, ordered by [orderKey] of their identity; empty for no input.
 */
public inline fun <V : Any, I> canonicalVertices(
    vertices: Iterable<V>,
    identityOf: (V) -> I,
    idOf: (V) -> NodeID,
    orderKey: (I) -> String,
): List<V> {
    val kept = LinkedHashMap<I, V>()
    for (vertex in vertices) {
        val identity = identityOf(vertex)
        val held = kept[identity]
        if (held == null || idOf(vertex) < idOf(held)) kept[identity] = vertex
    }
    val keyed = kept.entries.map { (identity, vertex) -> orderKey(identity) to vertex }
    return keyed.sortedBy { it.first }.map { it.second }
}
