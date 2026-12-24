package edu.jhu.cobra.commons.graph.algorithm

// Design: docs/design-algorithm-loopless-paths.md#pathsetpprefix-rankedpathp-excluded-listrankededgep-shortest-rankedpathp

/**
 * A set of loopless paths to the target of a [LooplessPathSearch], fixed by a prefix, the edges excluded right after
 * it, and looplessness over the prefix; [shortest] is the member that is shortest and comes first in tie order.
 *
 * @param P The payload type of the edges.
 * @property prefix The edges every member starts with; empty for a set that spans the paths of every first edge.
 * @property excluded The edges no member takes right after [prefix].
 * @property shortest The shortest member, which starts with [prefix].
 */
public class PathSet<out P>(
    public val prefix: RankedPath<P>,
    public val excluded: List<RankedEdge<P>>,
    public val shortest: RankedPath<P>,
)
