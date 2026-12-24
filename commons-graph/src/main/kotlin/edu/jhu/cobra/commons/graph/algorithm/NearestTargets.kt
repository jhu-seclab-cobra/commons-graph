package edu.jhu.cobra.commons.graph.algorithm

// Design: docs/design-algorithm-nearest-targets.md#nearesttargetstargets-iterablen-incoming-n---iterablen-nearesttargetsn

/**
 * For each node that reaches a target, its distance to the nearest target and its first successor on a shortest path
 * to it, as [nearestTargets] computed them.
 *
 * A target is its own successor at distance 0. The object holds two maps and nothing else; it is not changed after
 * it is built.
 *
 * @param N The node type; it has stable equality and hash code.
 */
public class NearestTargets<N> internal constructor(
    private val successors: Map<N, N>,
    private val distances: Map<N, Int>,
) {
    /** Whether [node] is a target or reaches one. */
    public operator fun contains(node: N): Boolean = node in successors

    /** The number of edges from [node] to its nearest target, or null when [node] reaches none. */
    public fun distanceOf(node: N): Int? = distances[node]

    /**
     * The steps along the first shortest path from [from] to its target, each node projected through [project]
     * and the target through [terminal].
     *
     * A projection that is null gives no step, and a step equal to the one before it is dropped. [head] comes first.
     * The path is followed once, with one [project] call per node on it and one [terminal] call for the target.
     * A node that reaches no target gives no step at all, [head] included.
     *
     * @param S The step type; its equality decides which neighbouring steps are one.
     * @param from The node the path starts at.
     * @param head The step that precedes the path, or null for none.
     * @param project The step of a node on the path, or null for none; it receives the start node too.
     * @param terminal The step of the target the path ends at, or null for none.
     * @return The steps in path order; empty when [from] reaches no target.
     */
    public fun <S : Any> steps(
        from: N,
        head: S?,
        project: (N) -> S?,
        terminal: (N) -> S?,
    ): List<S> {
        if (from !in successors) return emptyList()
        val steps = ArrayList<S>()

        fun append(step: S?) {
            if (step != null && steps.lastOrNull() != step) steps += step
        }
        append(head)
        var node = from
        while (true) {
            append(project(node))
            val next = successors.getValue(node)
            if (next == node) {
                append(terminal(node))
                return steps
            }
            node = next
        }
    }
}

/**
 * The nearest target of every node that reaches one, by a reverse breadth-first search from all [targets] at once.
 *
 * The targets are queued in the order given at distance 0, each its own successor. A node is expanded when it reaches
 * the front of the queue: each node of `incoming(node)` that has no successor yet gets that node as its first
 * successor and its distance plus one, and is queued. A node is therefore reached once, at its smallest distance,
 * through the first node of the queue that leads to it. [incoming] is called once per reached node.
 *
 * @param N The node type.
 * @param targets The nodes the search starts from; the caller filters out those that are not in its node set.
 * @param incoming The nodes that lead to a node, in the order the search takes them.
 * @return The distances and first shortest successors of every reached node.
 */
public fun <N> nearestTargets(
    targets: Iterable<N>,
    incoming: (N) -> Iterable<N>,
): NearestTargets<N> {
    val successors = HashMap<N, N>()
    val distances = HashMap<N, Int>()
    val pending = ArrayDeque<N>()
    for (target in targets) {
        successors[target] = target
        distances[target] = 0
        pending.addLast(target)
    }
    while (pending.isNotEmpty()) {
        val node = pending.removeFirst()
        val next = distances.getValue(node) + 1
        for (source in incoming(node)) {
            if (successors.putIfAbsent(source, node) == null) {
                distances[source] = next
                pending.addLast(source)
            }
        }
    }
    return NearestTargets(successors, distances)
}
