package edu.jhu.cobra.commons.graph.algorithm

// Design: docs/design-algorithm-parallel-targets.md#sequencersharedsearchtargetof-r---t-search-t---s-listpairr-s

/**
 * Evaluates [search] at most once per distinct target named by [targetOf] across this sequence of requests, returning
 * each request paired with its target's search result in request order.
 *
 * [targetOf] runs once per request; [search] runs once per distinct target at the first request that names it.
 *
 * @param R The request type.
 * @param T The target key type; equality and hash code decide whether two requests share a search.
 * @param S The search result type.
 * @param targetOf The target key of a request.
 * @param search Computes the result for a distinct target.
 * @return Each request with its target's result, in request order.
 */
public fun <R, T, S> Sequence<R>.sharedSearch(
    targetOf: (R) -> T,
    search: (T) -> S,
): List<Pair<R, S>> {
    val cache = HashMap<T, S>()
    return mapTo(ArrayList()) { request ->
        val target = targetOf(request)
        val result = if (target in cache) cache.getValue(target) else search(target).also { cache[target] = it }
        request to result
    }
}
