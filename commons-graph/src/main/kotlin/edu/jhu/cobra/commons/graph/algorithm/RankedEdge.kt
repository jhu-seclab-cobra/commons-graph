package edu.jhu.cobra.commons.graph.algorithm

// Design: docs/design-algorithm-loopless-paths.md#rankededgeprank-int-payload-p-target-int

/** A loopless path from the start node of a [LooplessPathSearch]: its edges in order. */
public typealias RankedPath<P> = List<RankedEdge<P>>

/**
 * A directed edge of an indexed graph with its place among the edges leaving the same node.
 *
 * A plain class, so equality is identity: two parallel edges between the same nodes are two edges.
 *
 * @param P The payload type; the search never reads a payload.
 * @property rank The place of the edge among the edges leaving its source in tie order; a lower rank wins a tie.
 * @property payload The value the caller attaches to the edge.
 * @property target The index of the node the edge enters.
 */
public class RankedEdge<out P>(
    public val rank: Int,
    public val payload: P,
    public val target: Int,
)
