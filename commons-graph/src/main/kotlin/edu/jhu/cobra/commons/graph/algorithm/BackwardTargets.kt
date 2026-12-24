package edu.jhu.cobra.commons.graph.algorithm

// Design: docs/design-algorithm-backward-targets.md#backwardtargets

/**
 * Tells each target of one body whether a jump with the same key starts after it, so a target a later jump returns to
 * is a backward target. A target is marked when the largest [offset] among the jumps whose [jumpKey] equals its
 * [targetKey] is strictly greater than the [offset] of the target; a jump that starts where the target starts does not
 * mark it, and a target whose key no jump has is not marked.
 *
 * The jumps are read once to find the largest start of each key, and each target is read once; keys compare by
 * `equals` and `hashCode`, and no jump or target compares with another. Cost: one [jumpKey] and one [offset] call per
 * jump, one [targetKey] and one [offset] call per target, and one map entry per distinct jump key.
 *
 * @param S The element type of jumps and targets.
 * @param K The key type; equality and hash code decide which jumps belong to a target.
 * @param jumps The jumps of the body.
 * @param targets The targets of the body, in the order of the result.
 * @param jumpKey The key a jump names.
 * @param targetKey The key a target answers to.
 * @param offset The start of a jump or a target; a larger start lies later.
 * @return One Boolean for each target, in the order of [targets]: true when a jump of its key starts after it.
 */
public fun <S, K> backwardTargets(
    jumps: Iterable<S>,
    targets: Iterable<S>,
    jumpKey: (S) -> K,
    targetKey: (S) -> K,
    offset: (S) -> Long,
): List<Boolean> {
    val lastStart = HashMap<K, Long>()
    for (jump in jumps) lastStart.merge(jumpKey(jump), offset(jump), ::maxOf)
    return targets.map { target -> lastStart[targetKey(target)]?.let { it > offset(target) } ?: false }
}
