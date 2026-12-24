package edu.jhu.cobra.commons.graph.algorithm

// Design: docs/design-algorithm-reader-paths.md#foreachtrail

/**
 * Hands each trail from the [starts] to an end node to [finishTrail]: a chain of incoming edges that repeats no edge.
 *
 * The search is depth first and iterative. At a node that is not an end it takes the first edge of [incoming], in the
 * caller's order, that is not on the current chain, and moves to the node that edge comes from; an edge already on the
 * chain is skipped, and a node whose edges are used up is left. At an end node the trail is complete, the search
 * hands it over and leaves the node. A node may repeat on a chain, since only edges are tested, and the same trail
 * can be reached from two starts. No trail is built before [finishTrail]; the number of trails can be exponential in
 * the number of edges.
 *
 * Each node reached, a start or the source of an edge taken, is tested by [isEnd] once, and [incoming] is asked once
 * for each such node that is not an end. [finishTrail] is called once per trail.
 *
 * @param N The node type.
 * @param E The edge type; equality and hash code decide whether an edge is already on the chain, so two equal edges
 *   are one edge.
 * @param starts The nodes the trails start at, in the order tried.
 * @param isEnd Whether a node ends a trail.
 * @param incoming The edges of a non-end node, in the order tried.
 * @param sourceOf The node an edge comes from, which the search moves to next.
 * @param finishTrail Receives the chain, the edge taken first from the start to the edge taken last, and the end node.
 *   The chain is the search's own list, valid and unchanged only during the call; a caller that keeps it copies it.
 */
public fun <N, E> forEachTrail(
    starts: Iterable<N>,
    isEnd: (N) -> Boolean,
    incoming: (N) -> Iterable<E>,
    sourceOf: (E) -> N,
    finishTrail: (chain: List<E>, end: N) -> Unit,
) {
    val chain = ArrayList<E>()
    val onChain = HashSet<E>()
    // One iterator per node on the chain that is not an end: the edges of that node not yet tried.
    val untried = ArrayList<Iterator<E>>()

    fun leave() {
        if (chain.isNotEmpty()) onChain -= chain.removeLast()
    }

    fun nextEdge(edges: Iterator<E>): E? {
        while (edges.hasNext()) {
            val edge = edges.next()
            if (edge !in onChain) return edge
        }
        return null
    }

    for (start in starts) {
        var node = start
        var arrived = true
        while (true) {
            if (arrived && isEnd(node)) {
                finishTrail(chain, node)
                leave()
            } else if (arrived) {
                untried += incoming(node).iterator()
            }
            val edges = untried.lastOrNull() ?: break
            val edge = nextEdge(edges)
            arrived = edge != null
            if (edge == null) {
                untried.removeLast()
                leave()
            } else {
                chain += edge
                onChain += edge
                node = sourceOf(edge)
            }
        }
    }
}
