package edu.jhu.cobra.commons.graph.algorithm

import java.util.PriorityQueue

// Design: docs/design-algorithm-component-order.md#schedulecomponentsgraph-mapk-collectionk-readyorder-comparatorsetk-listsetk

/**
 * Places the strongly connected components of [graph] so that a component comes after every distinct component it has
 * an edge into, and among the components that may be placed next takes the one [readyOrder] ranks first.
 *
 * An edge from `a` to `b` means `a` depends on `b`. The components are those of [tarjanScc]. A component is ready when
 * every distinct component it depends on is placed. The ready components wait in a priority queue ordered by
 * [readyOrder]; when two ready components compare equal, the queue decides.
 *
 * The cost is O(V + E) for the components and their dependencies plus O(C log C) for the queue of C components, and
 * one comparison of [readyOrder] costs what its caller makes it.
 *
 * @param graph The out-neighbors of each node; a neighbor without an entry has none.
 * @param readyOrder Ranks two ready components; the one that compares lower is placed first. It receives the
 *   components of [tarjanScc].
 * @return Every component once, in placement order.
 */
public fun <K> scheduleComponents(
    graph: Map<K, Collection<K>>,
    readyOrder: Comparator<Set<K>>,
): List<Set<K>> {
    val components = tarjanScc(graph)
    val componentOf = HashMap<K, Int>()
    components.forEachIndexed { index, component -> component.forEach { componentOf[it] = index } }
    val dependents = List(components.size) { mutableListOf<Int>() }
    val pending = IntArray(components.size)
    components.forEachIndexed { index, component ->
        val dependencies = HashSet<Int>()
        for (node in component) graph[node].orEmpty().mapTo(dependencies) { componentOf.getValue(it) }
        dependencies.remove(index)
        pending[index] = dependencies.size
        dependencies.forEach { dependents[it] += index }
    }
    val ready = PriorityQueue<Int>(Comparator { left, right -> readyOrder.compare(components[left], components[right]) })
    components.indices.filterTo(ready) { pending[it] == 0 }
    val order = ArrayList<Set<K>>(components.size)
    while (ready.isNotEmpty()) {
        val next = ready.poll()
        order += components[next]
        dependents[next].forEach { if (--pending[it] == 0) ready.add(it) }
    }
    return order
}
