package edu.jhu.cobra.commons.graph.algorithm

import edu.jhu.cobra.commons.graph.NodeID

// Design: docs/design-algorithm-control-dependence.md#controldependence

/**
 * The control dependence pairs of the flow graph [successors] that ends at [exit] (Ferrante, Ottenstein and Warren
 * 1987). A node n depends on a decision d when n lies on the dominator-tree path from a target of d up to the
 * immediate dominator of d in the reverse graph, that node excluded, and not on the path of every target of d.
 *
 * Before the dominators are computed, the graph gets an edge into [exit] from each node other than [exit] with no
 * successor, and from the node [exitRepresentative] chooses in each strongly connected component that reaches no
 * exit and that no edge leaves; every node then reaches [exit].
 *
 * The computation stops at the first pair beyond [pairLimit], so it never holds more pairs than that.
 *
 * @param successors The out-neighbours of each node as a list; every node, [exit] included, is a key.
 * @param exit The node every path ends at.
 * @param pairLimit The most distinct pairs the caller accepts.
 * @param project The node a node stands for. Two nodes with one projection are one node when the paths of a decision
 * are compared, and a pair holds projections only.
 * @param exitRepresentative The node of a component without an exit path that gets the edge into [exit]; called once
 * for each such component, with its members. A failure of it reaches the caller unchanged.
 * @return The distinct pairs of the projected decision and the projected dependent in the order they are first found:
 * decisions in the iteration order of [successors], and for one decision the dependents in the order of its target
 * paths. A decision has at least two targets; a decision with fewer gives no pair. Null when there are more than
 * [pairLimit] distinct pairs.
 * @throws IllegalArgumentException when a target does not reach the immediate dominator of its decision.
 */
public fun controlDependence(
    successors: Map<NodeID, List<NodeID>>,
    exit: NodeID,
    pairLimit: Int,
    project: (NodeID) -> NodeID,
    exitRepresentative: (Set<NodeID>) -> NodeID,
): List<Pair<NodeID, NodeID>>? = ControlDependenceWalk(successors, exit, pairLimit, project, exitRepresentative).run()

// One computation over the input graph. The graph with the added edges into the exit is rebuilt for each call.
private class ControlDependenceWalk(
    private val successors: Map<NodeID, List<NodeID>>,
    private val exit: NodeID,
    private val pairLimit: Int,
    private val project: (NodeID) -> NodeID,
    private val exitRepresentative: (Set<NodeID>) -> NodeID,
) {
    // Two copies of one decision can give the same pair.
    private val pairs = LinkedHashSet<Pair<NodeID, NodeID>>()

    fun run(): List<Pair<NodeID, NodeID>>? {
        val postDominators = immediateDominators(exit, reverse(withExitEdges()))
        for ((decision, targets) in successors) {
            if (targets.size < 2) continue
            val source = project(decision)
            for (node in dependents(targets, postDominators.getValue(decision), postDominators)) {
                val pair = source to node
                if (pairs.size == pairLimit && pair !in pairs) return null
                pairs += pair
            }
        }
        return pairs.toList()
    }

    // The projected nodes on the path of some but not every one of [targets].
    private fun dependents(
        targets: List<NodeID>,
        stop: NodeID,
        postDominators: Map<NodeID, NodeID>,
    ): Set<NodeID> {
        val paths = targets.map { pathUp(it, stop, postDominators) }
        val shared = paths.reduce { common, path -> common.intersect(path) }
        return paths.flatMapTo(LinkedHashSet()) { it - shared }
    }

    private fun withExitEdges(): Map<NodeID, List<NodeID>> {
        val rooted = successors.mapValues { it.value.toMutableList() }
        for ((node, next) in successors) if (next.isEmpty() && node != exit) rooted.getValue(node) += exit
        val reaching = reachableFrom(exit, reverse(rooted))
        for (component in tarjanScc(rooted.filterKeys { it !in reaching })) {
            if (component.all { member -> rooted.getValue(member).all(component::contains) }) {
                rooted.getValue(exitRepresentative(component)) += exit
            }
        }
        return rooted
    }

    // The projected nodes from [target] up to [stop], [stop] excluded, in path order.
    private fun pathUp(
        target: NodeID,
        stop: NodeID,
        postDominators: Map<NodeID, NodeID>,
    ): Set<NodeID> {
        val path = LinkedHashSet<NodeID>()
        var node = target
        while (node != stop) {
            path += project(node)
            node = requireNotNull(postDominators[node]) { "$target does not reach $stop in the post-dominator tree" }
        }
        return path
    }

    private fun reverse(graph: Map<NodeID, List<NodeID>>): Map<NodeID, List<NodeID>> {
        val reversed = graph.keys.associateWith { mutableListOf<NodeID>() }
        for ((node, next) in graph) for (target in next) reversed.getValue(target) += node
        return reversed
    }

    private fun reachableFrom(
        start: NodeID,
        graph: Map<NodeID, List<NodeID>>,
    ): Set<NodeID> {
        val seen = mutableSetOf<NodeID>()
        val stack = ArrayDeque(listOf(start))
        while (stack.isNotEmpty()) {
            val node = stack.removeLast()
            if (seen.add(node)) stack.addAll(graph.getValue(node))
        }
        return seen
    }
}
