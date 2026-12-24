package edu.jhu.cobra.commons.graph.algorithm

// Design: docs/design-parent-chain.md#memoizedparentsearchstart-n-cache-mutablemapk-a-keyof-n---k-decide-n---a-parent-n---n-atend-n---a-a

/**
 * The answer of the first decisive item on the parent chain that starts at [start], stored in [cache] under the key
 * of every item the search walked.
 *
 * The search looks at one item at a time, beginning with [start]: a key already in [cache] ends the search with the
 * cached answer; otherwise [decide] runs, and an answer ends the search; otherwise [parent] gives the next item. An
 * item with no parent is the chain end and [atEnd] gives its answer. Every key the search reached without a cached
 * answer, the key of the deciding item included, is then stored under the answer, a negative answer too, so a later
 * search that reaches one of them stops there. A key found in [cache] is not written again.
 *
 * For each key the search reaches without a cached answer, [decide] runs once and then, when it gave no answer,
 * [parent] runs once; neither runs for a cached key. A caller whose decision and parent step read the same data
 * reads it in [decide] and keeps it in a local the [parent] lambda reads. The key list is allocated at the first
 * uncached key, so a search that ends at the start key from [cache] allocates nothing.
 *
 * The chain must be finite: a chain that returns to an item it walked does not end and is the caller's fault.
 *
 * @param start The item the search starts from.
 * @param cache The answers by key; the caller owns it and may share it among searches of one query.
 * @param keyOf The key of an item; two items with equal keys are one item.
 * @param decide The answer at an item, or null when the item does not decide.
 * @param parent The next item up the chain, or null at the chain end.
 * @param atEnd The answer at the chain end, given the last item.
 * @return The answer for [start].
 */
public inline fun <N, K, A : Any> memoizedParentSearch(
    start: N,
    cache: MutableMap<K, A>,
    keyOf: (N) -> K,
    decide: (N) -> A?,
    parent: (N) -> N?,
    atEnd: (N) -> A,
): A {
    var walked: ArrayList<K>? = null
    var answer: A? = null
    var current = start
    while (answer == null) {
        val key = keyOf(current)
        answer =
            cache[key] ?: run {
                (walked ?: ArrayList<K>().also { walked = it }).add(key)
                decide(current)
            }
        if (answer == null) {
            val next = parent(current)
            if (next == null) answer = atEnd(current) else current = next
        }
    }
    walked?.forEach { cache[it] = answer }
    return answer
}

/**
 * [memoizedParentSearch] for items that are their own keys.
 *
 * @param start The item the search starts from.
 * @param cache The answers by item.
 * @param decide The answer at an item, or null when the item does not decide.
 * @param parent The next item up the chain, or null at the chain end.
 * @param atEnd The answer at the chain end, given the last item.
 * @return The answer for [start].
 */
public inline fun <K, A : Any> memoizedParentSearch(
    start: K,
    cache: MutableMap<K, A>,
    decide: (K) -> A?,
    parent: (K) -> K?,
    atEnd: (K) -> A,
): A = memoizedParentSearch(start, cache, { it }, decide, parent, atEnd)
