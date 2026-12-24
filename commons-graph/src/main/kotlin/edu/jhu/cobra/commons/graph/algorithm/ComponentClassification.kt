package edu.jhu.cobra.commons.graph.algorithm

// Design: docs/design-algorithm-component-classification.md#classifycomponents

/**
 * Classifies [root] and every unclassified key reachable from it over [predecessors] by whether its strongly
 * connected component in that expansion holds a key accepted by [isMarked], recording the result for every key of
 * each component in [classified].
 *
 * A completed predecessor closure cannot reach a later unseen key; no earlier strongly connected component can merge
 * with this closure. Edges to keys already in [classified] are therefore dropped, and [predecessors] is never read
 * for a classified key. When [root] is already in [classified], nothing is expanded and its stored result is returned.
 *
 * For each unclassified key reachable over unclassified keys from [root], [predecessors] is read once and [isMarked]
 * runs at most once; [tarjanScc] runs once on that expansion.
 *
 * @param root The key whose classification is requested.
 * @param classified Classifications retained across calls; updated for every key in the new expansion.
 * @param predecessors The keys that [root] or a reached key has incoming edges from; read once per expanded key.
 * @param isMarked Whether a key marks its strongly connected component as true; called at most once per expanded key.
 * @return The classification stored for [root] in [classified].
 */
public inline fun <K> classifyComponents(
    root: K,
    classified: MutableMap<K, Boolean>,
    predecessors: (K) -> Iterable<K>,
    isMarked: (K) -> Boolean,
): Boolean {
    classified[root]?.let { return it }
    // A completed predecessor closure cannot reach a later unseen key; no old SCC can merge with this closure.
    val graph = LinkedHashMap<K, List<K>>()
    val work = ArrayDeque<K>()
    work.addLast(root)
    while (work.isNotEmpty()) {
        val node = work.removeLast()
        if (node in classified || node in graph) continue
        val inputs = predecessors(node).filterNot { it in classified }
        graph[node] = inputs
        inputs.forEach(work::addLast)
    }
    for (component in tarjanScc(graph)) {
        val marked = component.any(isMarked)
        for (member in component) classified[member] = marked
    }
    return classified.getValue(root)
}
