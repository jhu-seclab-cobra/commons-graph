package edu.jhu.cobra.commons.graph.algorithm

// Design: docs/design-algorithm-state-walk.md#walkstates

/**
 * Visits states from [seeds], keeping the first state for each [keyOf] at insertion. Append seeds
 * and then the results of each [expand] in iteration order. Use [take] to remove and return exactly
 * one pending state with removeFirst for a queue or removeLast for a stack. [observe] receives each
 * selected state before [goal] tests it. A match, including a seed, returns true without expansion.
 * Exhaustion returns false. By default no state matches. Callback and iteration exceptions propagate.
 *
 * Use finite inputs and stable keys. With constant-time hashing and equality, expected work apart
 * from callbacks is linear in seed and successor occurrences, with one key computation per occurrence
 * and at most one expansion per key. Space is linear in distinct keys and call stack depth is constant.
 */
public fun <S, K> walkStates(
    seeds: Iterable<S>,
    keyOf: (S) -> K,
    take: ArrayDeque<S>.() -> S,
    goal: (S) -> Boolean = { false },
    observe: (S) -> Unit = {},
    expand: (S) -> Iterable<S>,
): Boolean {
    val seen = HashSet<K>()
    val pending = ArrayDeque<S>()
    fun enqueue(states: Iterable<S>) {
        for (state in states) {
            if (seen.add(keyOf(state))) pending.addLast(state)
        }
    }
    enqueue(seeds)
    while (pending.isNotEmpty()) {
        val state = pending.take()
        observe(state)
        if (goal(state)) return true
        enqueue(expand(state))
    }
    return false
}
