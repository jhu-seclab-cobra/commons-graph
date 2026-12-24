package edu.jhu.cobra.commons.graph.algorithm

// Design: docs/design-algorithm-backward-proof.md#provesbackwardtogoal

/**
 * Whether every backward path from [start] holds at each point and a goal point was reached, within a budget that
 * [spend] meters.
 *
 * The search keeps a stack that starts with [start] and takes the newest point first. A point seen before is skipped.
 * For each new point, in this order: [spend] runs and `false` fails the proof; [admit] runs and `false` fails the
 * proof; a point for which [isGoal] holds ends its path and expands nothing; any other point gets its [predecessors],
 * where null fails the proof (an open end) and a list is pushed in order, so the last of it is taken first. A failed
 * proof stops at once. When the stack is empty the proof holds only if some goal point was reached.
 *
 * [spend] runs once per distinct point reached and [predecessors] once per admitted point that is not a goal.
 *
 * @param P The point type; it has stable equality and hash code.
 * @param start The point the search starts from.
 * @param isGoal Whether an admitted point is a goal, which ends its path.
 * @param admit Whether the point holds; `false` fails the proof.
 * @param predecessors The points that lead to a point, or null when they are open; an empty list fails nothing and
 *   ends the path without a goal.
 * @param spend Takes one unit of the caller's budget; `false` means the budget is exhausted and fails the proof.
 * @return Whether every path from [start] backward held and a goal point was reached.
 */
public inline fun <P> provesBackwardToGoal(
    start: P,
    isGoal: (P) -> Boolean,
    admit: (P) -> Boolean,
    predecessors: (P) -> List<P>?,
    spend: () -> Boolean,
): Boolean {
    val pending = ArrayDeque<P>()
    pending.addLast(start)
    val seen = HashSet<P>()
    var reached = false
    while (pending.isNotEmpty()) {
        val point = pending.removeLast()
        if (!seen.add(point)) continue
        if (!spend() || !admit(point)) return false
        if (isGoal(point)) {
            reached = true
        } else {
            val prior = predecessors(point) ?: return false
            for (earlier in prior) pending.addLast(earlier)
        }
    }
    return reached
}
