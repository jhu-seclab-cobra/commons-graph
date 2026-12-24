package edu.jhu.cobra.commons.graph.algorithm

// Design: docs/design-algorithm-state-replay.md#replayinputsstarting-sets-inputs-listi-step-s-i---iterables-sets

/**
 * Applies [inputs] in order to [starting], returning [starting] when there are no inputs.
 * For each input, consume each state's [step] result in full before visiting the next state in
 * iteration order. Only distinct results in order of first appearance advance to the next input.
 */
public inline fun <S, I> replayInputs(
    starting: Set<S>,
    inputs: List<I>,
    step: (state: S, input: I) -> Iterable<S>,
): Set<S> = inputs.fold(starting) { current, input ->
    current.flatMapTo(LinkedHashSet()) { state -> step(state, input) }
}
