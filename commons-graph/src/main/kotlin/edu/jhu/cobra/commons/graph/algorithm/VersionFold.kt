package edu.jhu.cobra.commons.graph.algorithm

// Design: docs/design-algorithm-version-fold.md#foldversions

/**
 * Folds from [initial] with [combine] in first-pop order, starting at [start].
 *
 * [visit] runs once per distinct present version. For a join return `expand(arrivals)`, last arrival first.
 * Otherwise return the next value to combine on the right and optionally invoke `follow(previous)` once.
 * Use these functions only during the visit. Omitting `follow` stops that path. A null start, null arrival
 * or `follow(null)` includes [prior] once, after all visits.
 *
 * Returns the combined result. For V reachable versions with stable equality and hash codes and E arrival
 * occurrences, expected time and space are O(1 + V + E) apart from caller work. Both inputs must be finite.
 * Exceptions from the supplied functions propagate unchanged.
 */
public inline fun <V : Any, R : Any> foldVersions(
    start: V?,
    initial: R,
    combine: (R, R) -> R,
    prior: () -> R,
    visit: (V, expand: (List<V?>) -> Nothing?, follow: (V?) -> Unit) -> R?,
): R {
    val pending = ArrayDeque<V?>()
    val seen = HashSet<V?>()
    val expand: (List<V?>) -> Nothing? = { arrivals ->
        pending.addAll(arrivals)
        null
    }
    val follow: (V?) -> Unit = pending::addLast
    var result = initial
    pending.addLast(start)
    while (pending.isNotEmpty()) {
        val version = pending.removeLast()
        if (!seen.add(version) || version == null) continue
        val value = visit(version, expand, follow)
        if (value != null) result = combine(result, value)
    }
    return if (null in seen) combine(result, prior()) else result
}
