package edu.jhu.cobra.commons.graph

// Design: docs/design-wrapped-graph-reads.md#wrappedgraphreads

/**
 * The structural reads of [graph] that return wrapped entities. Each Node of an answer passes through [wrapNode] and
 * each Edge through [wrapEdge], once per returned entity, and a predicate of the caller runs on the wrapped entity, so
 * the caller sees nothing of the graph that the wrapper does not expose. The reads add no copy of their own, and the
 * class holds no state beyond the three constructor arguments.
 *
 * @param N The Node type of [graph].
 * @param E The Edge type of [graph].
 * @param WN The wrapped Node type that the reads return.
 * @param WE The wrapped Edge type that the reads return and the predicates take.
 * @param graph The graph to read.
 * @param wrapNode The wrapper of one Node.
 * @param wrapEdge The wrapper of one Edge.
 */
public class WrappedGraphReads<N : AbcNode, E : AbcEdge, WN, WE>(
    private val graph: IGraph<N, E>,
    private val wrapNode: (N) -> WN,
    private val wrapEdge: (E) -> WE,
) {
    /** The IDs of the Nodes of the graph. */
    public val nodeIDs: Set<NodeID>
        get() = graph.nodeIDs

    /** The wrapped Node with ID [whoseID], or null when the graph has none. */
    public fun node(whoseID: NodeID): WN? = graph.getNode(whoseID)?.let(wrapNode)

    /** Every Node of the graph, wrapped before [doSatisfy] runs on it; the wrapped Nodes it accepts. */
    public fun nodes(doSatisfy: (WN) -> Boolean = { true }): Sequence<WN> {
        val wrapped = graph.getAllNodes().map(wrapNode)
        return wrapped.filter(doSatisfy)
    }

    /** Every Edge of the graph, wrapped before [doSatisfy] runs on it; the wrapped Edges it accepts. */
    public fun edges(doSatisfy: (WE) -> Boolean = { true }): Sequence<WE> {
        val wrapped = graph.getAllEdges().map(wrapEdge)
        return wrapped.filter(doSatisfy)
    }

    /** The wrapped outgoing Edges of [of]. */
    public fun outgoing(of: NodeID): Sequence<WE> = graph.getOutgoingEdges(of).map(wrapEdge)

    /** The wrapped incoming Edges of [of]. */
    public fun incoming(of: NodeID): Sequence<WE> = graph.getIncomingEdges(of).map(wrapEdge)

    /** The wrapped children of [of] over the Edges that [edgeCond] accepts, which sees each Edge wrapped. */
    public fun children(
        of: NodeID,
        edgeCond: (WE) -> Boolean = { true },
    ): Sequence<WN> = graph.getChildren(of) { edgeCond(wrapEdge(it)) }.map(wrapNode)

    /** The wrapped parents of [of] over the Edges that [edgeCond] accepts, which sees each Edge wrapped. */
    public fun parents(
        of: NodeID,
        edgeCond: (WE) -> Boolean = { true },
    ): Sequence<WN> = graph.getParents(of) { edgeCond(wrapEdge(it)) }.map(wrapNode)

    /** The wrapped descendants of [of] over the Edges that [edgeCond] accepts, which sees each Edge wrapped. */
    public fun descendants(
        of: NodeID,
        edgeCond: (WE) -> Boolean = { true },
    ): Sequence<WN> = graph.getDescendants(of) { edgeCond(wrapEdge(it)) }.map(wrapNode)

    /** The wrapped ancestors of [of] over the Edges that [edgeCond] accepts, which sees each Edge wrapped. */
    public fun ancestors(
        of: NodeID,
        edgeCond: (WE) -> Boolean = { true },
    ): Sequence<WN> = graph.getAncestors(of) { edgeCond(wrapEdge(it)) }.map(wrapNode)
}
