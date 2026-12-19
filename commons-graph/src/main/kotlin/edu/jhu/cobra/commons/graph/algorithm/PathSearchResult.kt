package edu.jhu.cobra.commons.graph.algorithm

/**
 * What [LooplessPathSearch.search] keeps and drops for one target.
 *
 * @param P The payload type of the edges.
 * @property kept The kept paths, shortest first and, among equal lengths, in tie order.
 * @property dropped The sets of loopless paths still open after the kept paths; together they hold every loopless
 *   path to the target that is not kept.
 */
public class PathSearchResult<out P>(
    public val kept: List<RankedPath<P>>,
    public val dropped: List<PathSet<P>>,
)
