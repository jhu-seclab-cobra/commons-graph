package edu.jhu.cobra.commons.graph.algorithm

// Design: docs/design-algorithm-three-valued-reach.md#reachesorunknown

/**
 * Whether a goal is reached from [start] by a path of at least one step, with `null` when the search found no goal
 * but met a state it could not fully explore.
 *
 * The search is [hasPositivePathTo]: breadth first, each neighbor tested once, [start] expanded once and tested only
 * when a path returns to it. Each tested neighbor that is not a goal is also asked [isIncomplete]; [start] is asked
 * before the search. A goal neighbor is not asked. The answer is `true` when a goal is reached, even through an
 * incomplete state; otherwise `null` when [start] or a reached state is incomplete; otherwise `false`.
 *
 * @param start The state the search starts from.
 * @param neighbors The states one state leads to, called once per expanded state.
 * @param isGoal Whether a neighbor is the state searched for.
 * @param isIncomplete Whether the neighbors of a state are not fully known, so a miss through it proves nothing.
 * @return `true` on a reached goal, `null` for an open miss, `false` for a miss with every reached state complete.
 */
public inline fun <N> reachesOrUnknown(
    start: N,
    neighbors: (N) -> Iterable<N>,
    isGoal: (N) -> Boolean,
    isIncomplete: (N) -> Boolean,
): Boolean? {
    var open = isIncomplete(start)
    val found =
        hasPositivePathTo(start, neighbors) { next ->
            val goal = isGoal(next)
            if (!goal && isIncomplete(next)) open = true
            goal
        }
    return when {
        found -> true
        open -> null
        else -> false
    }
}
