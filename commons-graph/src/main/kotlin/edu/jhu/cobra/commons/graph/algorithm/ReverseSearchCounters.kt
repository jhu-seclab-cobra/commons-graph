package edu.jhu.cobra.commons.graph.algorithm

// Design: docs/design-algorithm-reverse-propagation.md#reversesearchcounters-public

/**
 * Receives the work of one [propagateToRoots] search. Every method does nothing by default, so a caller overrides
 * only the counts it reads.
 */
public interface ReverseSearchCounters {

    /** A node was read for the first time; [declarations] is the number of declarations it holds. */
    public fun nodeRead(declarations: Int) {}

    /** One parent edge was read while the nodes reachable from the roots were collected. */
    public fun parentEdgeRead() {}

    /** One reverse edge was examined while a declaration was propagated. */
    public fun reverseEdgeExamined() {}

    /** One pair of a root and a declaration was handed to the caller. */
    public fun resultYielded() {}

    /** A node was taken from the pending stack of a search; [size] is the number of nodes marked by that search. */
    public fun visitedSize(size: Int) {}
}
