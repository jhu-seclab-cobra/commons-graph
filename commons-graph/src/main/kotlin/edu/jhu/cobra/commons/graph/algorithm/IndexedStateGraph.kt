package edu.jhu.cobra.commons.graph.algorithm

// Design: docs/design-algorithm-state-interning.md#indexedstategraphs-p

/**
 * The states an [indexStates] call reached and the transitions between them.
 *
 * States are numbered in the order they were first reached, so a state's index is its position in [states] and in
 * [out]. A transition is a [RankedEdge] of the same kind a [LooplessPathSearch] reads.
 *
 * @param S The state type.
 * @param P The payload type of a transition.
 * @property states The first state reached for each distinct key, by index.
 * @property out The transitions leaving each state, in the order its expansion gave them, a repeated transition kept;
 *   the rank of a transition is its place in that order.
 */
public class IndexedStateGraph<S, P>(
    public val states: List<S>,
    public val out: List<List<RankedEdge<P>>>,
)
