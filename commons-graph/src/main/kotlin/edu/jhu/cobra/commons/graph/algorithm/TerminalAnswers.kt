package edu.jhu.cobra.commons.graph.algorithm

// Design: docs/design-algorithm-terminal-answers.md#collectterminalanswersseeds-iterables-step-s-a---nothing---lists-seta

/**
 * Collects distinct answers from terminal states in first encounter order, starting at [seeds].
 *
 * [step] receives a state and a function `terminal`. Return the predecessors in push order, or return
 * `terminal(answer)` to record an answer and give no predecessor list. An empty list gives no answer.
 * An answer can itself be null. Each state is read at its first pop, last seed or predecessor first.
 *
 * The reachable states and lists must be finite, with stable equality and hash codes for states and answers.
 * Exceptions from [step] propagate unchanged.
 */
public inline fun <S, A> collectTerminalAnswers(
    seeds: Iterable<S>,
    step: (S, (A) -> Nothing?) -> List<S>?,
): Set<A> {
    val answers = LinkedHashSet<A>()
    val terminal: (A) -> Nothing? = { answer ->
        answers.add(answer)
        null
    }
    val seen = HashSet<S>()
    val pending = ArrayDeque<S>()
    pending.addAll(seeds)
    while (pending.isNotEmpty()) {
        val state = pending.removeLast()
        if (!seen.add(state)) continue
        val predecessors = step(state, terminal)
        if (predecessors != null) pending.addAll(predecessors)
    }
    return answers
}
