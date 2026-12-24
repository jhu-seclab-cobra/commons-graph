package edu.jhu.cobra.commons.graph.algorithm

// Design: docs/design-algorithm-reverse-propagation.md#propagatetoroots

/**
 * Propagates the declarations of every node reachable from [roots] over [parents] back along the reverse edges to the
 * roots that reach them. A declaration does not pass a node that holds a declaration of the same key.
 *
 * Each reachable node is read once for its parents and once for its declarations, and each key set is built once. A
 * node marked by an earlier search is not cleared: every search tags its marks with its own generation.
 *
 * @param roots The nodes that receive declarations; they are read in the iteration order of the set.
 * @param parents The parents of a node; read once per reachable node, and the same order for the same node.
 * @param declarations The declarations a node holds; read once per reachable node.
 * @param keyOf The key of a declaration; a node holding a declaration with an equal key blocks the declaration.
 * @param counters Receives the work of the search.
 * @return Each root with each declaration that reaches it, in the order the searches reach the roots. The search
 *   starts when the sequence is iterated, and each iteration runs its own search.
 */
public fun <N, D, K> propagateToRoots(
    roots: Set<N>,
    parents: (N) -> Iterable<N>,
    declarations: (N) -> List<D>,
    keyOf: (D) -> K,
    counters: ReverseSearchCounters,
): Sequence<Pair<N, D>> = Sequence { ReverseSearch(roots, parents, declarations, keyOf, counters).results().iterator() }

// One search. A held node is a node read once, with its declarations and the keys of those declarations.
private class ReverseSearch<N, D, K>(
    private val roots: Set<N>,
    private val parents: (N) -> Iterable<N>,
    private val declarations: (N) -> List<D>,
    private val keyOf: (D) -> K,
    private val counters: ReverseSearchCounters,
) {

    private class Held<D, K>(val declarations: List<D>, val keys: Set<K>)

    private val held = LinkedHashMap<N, Held<D, K>>()
    private val reverse = HashMap<N, MutableList<N>>()

    fun results(): Sequence<Pair<N, D>> = sequence {
        collect()
        // A fresh tag resets a search in O(1); clearing a hash set could scan its retained capacity.
        val visited = HashMap<N, Any>()
        val pending = ArrayDeque<N>()
        for ((owner, local) in held) for (declaration in local.declarations) {
            propagate(owner, declaration, visited, pending)
        }
    }

    // Reads each node reachable from the roots once and records the reverse of each parent edge.
    private fun collect() {
        val pending = ArrayDeque<N>()
        pending.addAll(roots)
        while (pending.isNotEmpty()) {
            val current = pending.removeLast()
            if (current in held) continue
            val local = declarations(current)
            held[current] = Held(local, local.mapTo(HashSet(), keyOf))
            counters.nodeRead(local.size)
            for (parent in parents(current)) {
                counters.parentEdgeRead()
                reverse.getOrPut(parent, ::ArrayList).add(current)
                pending.add(parent)
            }
        }
    }

    // Walks the reverse edges from the owner of [declaration] and yields each root reached before a blocking node.
    private suspend fun SequenceScope<Pair<N, D>>.propagate(
        owner: N,
        declaration: D,
        visited: HashMap<N, Any>,
        pending: ArrayDeque<N>,
    ) {
        val key = keyOf(declaration)
        val generation = Any()
        visited[owner] = generation
        pending.add(owner)
        while (pending.isNotEmpty()) {
            val current = pending.removeLast()
            counters.visitedSize(visited.size)
            if (current in roots) {
                counters.resultYielded()
                yield(current to declaration)
            }
            for (child in reverse[current].orEmpty()) {
                counters.reverseEdgeExamined()
                val blocked = key in held.getValue(child).keys
                if (blocked || visited.put(child, generation) === generation) continue
                pending.add(child)
            }
        }
    }
}
