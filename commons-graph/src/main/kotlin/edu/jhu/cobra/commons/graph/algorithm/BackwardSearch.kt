package edu.jhu.cobra.commons.graph.algorithm

// Design: docs/design-closures.md#memoizedbackwardsearch

/**
 * Whether [start] has a predecessor, direct or indirect, for which [matches] holds, with the answers of the keys the
 * search reached stored in [cache].
 *
 * A key already in [cache] ends the call with its answer. Otherwise the search walks the predecessors of [start]
 * breadth first, each key once, and tests each predecessor that [cache] has no answer for: a cached `true` is a match
 * without a test, a cached `false` is skipped, and any other predecessor goes to [matches] once and is queued when
 * the test fails. The search stops at the first match. The start itself is not tested.
 *
 * With a match, every key on the path from the match back to [start], the match and the start included, is stored
 * under `true`. Without one, every key the search reached, the start included, is stored under `false`. A key is
 * therefore expanded by the searches that find no match once across calls, and a search that finds a match expands
 * at most the keys behind [start].
 *
 * @param start The key the search starts from.
 * @param cache The answers by key; the caller owns it and may share it among searches of one query.
 * @param predecessors The keys one key follows, called once per expanded key.
 * @param matches Whether a key without a cached answer is a match.
 * @return Whether a match is reachable backward from [start].
 */
public inline fun <K : Any> memoizedBackwardSearch(
    start: K,
    cache: MutableMap<K, Boolean>,
    predecessors: (K) -> Iterable<K>,
    matches: (K) -> Boolean,
): Boolean {
    cache[start]?.let { return it }
    val parent = HashMap<K, K?>()
    val pending = ArrayDeque<K>()
    parent[start] = null
    pending.addLast(start)
    var match: K? = null
    while (match == null && pending.isNotEmpty()) {
        val current = pending.removeFirst()
        for (source in predecessors(current)) {
            if (match != null || source in parent) continue
            parent[source] = current
            val known = cache[source]
            if (known == null && !matches(source)) {
                pending.addLast(source)
            } else if (known != false) {
                match = source
            }
        }
    }
    storeSearchAnswer(cache, parent, match)
    return match != null
}

/** Stores the outcome of one [memoizedBackwardSearch] in [cache]: `true` along the path to [match], else `false`. */
@PublishedApi
internal fun <K : Any> storeSearchAnswer(
    cache: MutableMap<K, Boolean>,
    parent: Map<K, K?>,
    match: K?,
) {
    if (match == null) {
        for (key in parent.keys) cache[key] = false
        return
    }
    var key: K? = match
    while (key != null) {
        cache[key] = true
        key = parent[key]
    }
}
