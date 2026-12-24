package edu.jhu.cobra.commons.graph.algorithm

// Design: docs/design-label-lookups.md#firstpresentuptostart-k-parent-k---k-stop-k-includestart-boolean--true-read-k---r-r

/**
 * Returns the first non-null [read] from [start] through [stop] on a finite [parent] chain, or null on a miss.
 * When [includeStart] is false the initial read is skipped. Neither a hit nor [stop] requests a parent.
 */
public inline fun <K : Any, R : Any> firstPresentUpTo(
    start: K,
    parent: (K) -> K?,
    stop: K,
    includeStart: Boolean = true,
    read: (K) -> R?,
): R? {
    var include = includeStart
    forEachOnChain(start, next = { if (it == stop) null else parent(it) }) { current ->
        if (include) read(current)?.let { return it }
        include = true
    }
    return null
}
