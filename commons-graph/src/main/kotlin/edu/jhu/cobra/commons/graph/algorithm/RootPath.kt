package edu.jhu.cobra.commons.graph.algorithm

// Design: docs/design-algorithm-root-paths.md#design-overview

/**
 * A root and the steps taken to reach it.
 *
 * @param R The root type.
 * @param T The step type.
 * @property root The root the path ends at.
 * @property steps The steps of the path from the root toward the start value: the steps the root brings first, then
 *   the step of each predecessor, the one nearest the root first.
 */
public data class RootPath<R, T>(
    val root: R,
    val steps: List<T>,
)

/**
 * The finite paths from [start] to the roots [root] selects, walking predecessors, each path in full.
 *
 * The walk is depth first over a stack: the predecessors of a value are pushed in order and the last pushed is taken
 * first, so a path found later in the predecessor order is found earlier. A path ends without a result at a value
 * [eligible] rejects and at a value whose key already occurs earlier on the same path; it ends with a result at a value
 * [root] selects. A value reached by several paths is walked once per path, so the result can be exponentially large.
 * Each path carries the steps the root brings followed by the step each predecessor adds, the predecessor nearest the
 * root first and the one nearest [start] last.
 *
 * @param start The value the walk starts from.
 * @param keyOf The key of a value; called once for each value taken that [eligible] accepts.
 * @param eligible Whether a value may lie on a path; called once for each value taken.
 * @param root The root a value is, with the steps the root brings, or null when the value is no root; called once for
 *   each eligible value whose key is new on its path.
 * @param predecessors The values that lead to a value, each with the step it adds; called for each value that is no
 *   root, in the order the paths are to be extended.
 * @return The distinct root paths in the order they were found.
 */
public inline fun <V, K, R, T> rootPaths(
    start: V,
    keyOf: (V) -> K,
    eligible: (V) -> Boolean,
    root: (V) -> RootPath<R, T>?,
    predecessors: (V) -> Sequence<Pair<V, T>>,
): Set<RootPath<R, T>> {
    val pending = ArrayDeque<RootVisit<V, K, T>>()
    val found = LinkedHashSet<RootPath<R, T>>()
    pending.add(RootVisit(start, emptyList(), emptySet()))
    while (pending.isNotEmpty()) {
        val visit = pending.removeLast()
        val current = visit.value
        if (!eligible(current)) continue
        val key = keyOf(current)
        val repeated = key in visit.ancestors
        val entry = if (repeated) null else root(current)
        when {
            entry != null -> found += RootPath(entry.root, entry.steps + visit.steps)

            !repeated -> for ((predecessor, step) in predecessors(current)) {
                pending.add(RootVisit(predecessor, listOf(step) + visit.steps, visit.ancestors + key))
            }
        }
    }
    return found
}
