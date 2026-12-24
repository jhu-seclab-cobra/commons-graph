package edu.jhu.cobra.commons.graph.algorithm

// Design: docs/design-algorithm-component-order.md#dependentclosuregraph-mapk-collectionk-joins-setk---boolean-setk

/**
 * Returns the nodes of every component of [graph] that [joins] accepts, together with the nodes of every component
 * that has a node with an edge into a node already returned.
 *
 * An edge from `a` to `b` means `a` depends on `b`, so the result holds the accepted components and everything that
 * depends on them directly or through other components. The components are those of [tarjanScc], visited in the order
 * it returns them, so every component a component depends on is decided before it and the walk is one pass.
 *
 * The cost is O(V + E) plus one call of [joins] per component.
 *
 * @param graph The out-neighbors of each node; a neighbor without an entry has none.
 * @param joins Whether a component joins the result by its own members; called once per component, before the edges
 *   of the component are read, with the component in the order of [tarjanScc].
 * @return The nodes of the components that joined; their iteration order is unspecified.
 */
public fun <K> dependentClosure(
    graph: Map<K, Collection<K>>,
    joins: (Set<K>) -> Boolean,
): Set<K> {
    val closure = HashSet<K>()
    for (component in tarjanScc(graph)) {
        if (joins(component) || component.any { node -> graph[node].orEmpty().any(closure::contains) }) {
            closure.addAll(component)
        }
    }
    return closure
}
