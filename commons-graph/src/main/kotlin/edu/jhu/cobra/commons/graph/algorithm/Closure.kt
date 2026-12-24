package edu.jhu.cobra.commons.graph.algorithm

// Design: docs/design-closures.md#foreachclosure

/**
 * Hands each item of the breadth-first closure of [seeds] to [visit], expanding each new item once, in the order the
 * items were first reached.
 *
 * Every seed is tried first, in order; the closure then pops the oldest queued item, calls [cancel], reads its
 * [neighbors] and tries each of them. To try an item is to add its key to [seen]: an item whose key is new is handed
 * to [visit] and queued, and an item whose key is already in [seen] is skipped, so the seed that repeats and the
 * neighbor reached twice are handed over once. Because [seen] belongs to the caller, a later call with the same set
 * expands only the items the earlier calls did not reach. This differs from [forEachBreadthFirst], which holds one
 * start and its own marks and hands the start over never.
 *
 * [visit] runs when the item is first reached, before its own expansion, so the items it receives are in queue
 * order. [cancel] and [neighbors] run once per new item, [cancel] first, so a caller whose [neighbors] fills a side
 * table sees each expanded item once.
 *
 * @param seeds The items the closure starts from, in the order they are tried.
 * @param seen The keys already reached; the caller owns it, and this call adds the key of every new item to it.
 * @param keyOf The key of an item; two items with equal keys are one item.
 * @param cancel Called once before each expansion; it throws to stop the closure.
 * @param neighbors The items one item leads to, in the order they are tried; it is called once per new item.
 * @param visit Receives each new item once, in the order it was first reached.
 */
public inline fun <N, K> forEachClosure(
    seeds: Iterable<N>,
    seen: MutableSet<K>,
    keyOf: (N) -> K,
    cancel: () -> Unit = {},
    neighbors: (N) -> Iterable<N>,
    visit: (N) -> Unit = {},
) {
    val queue = ArrayDeque<N>()
    for (seed in seeds) {
        if (seen.add(keyOf(seed))) {
            visit(seed)
            queue.addLast(seed)
        }
    }
    while (queue.isNotEmpty()) {
        cancel()
        for (item in neighbors(queue.removeFirst())) {
            if (seen.add(keyOf(item))) {
                visit(item)
                queue.addLast(item)
            }
        }
    }
}

/**
 * [forEachClosure] for items that are their own keys.
 *
 * @param seeds The items the closure starts from, in the order they are tried.
 * @param seen The items already reached; the caller owns it.
 * @param cancel Called once before each expansion.
 * @param neighbors The items one item leads to.
 * @param visit Receives each new item once, in the order it was first reached.
 */
public inline fun <K> forEachClosure(
    seeds: Iterable<K>,
    seen: MutableSet<K>,
    cancel: () -> Unit = {},
    neighbors: (K) -> Iterable<K>,
    visit: (K) -> Unit = {},
): Unit = forEachClosure(seeds, seen, { it }, cancel, neighbors, visit)
