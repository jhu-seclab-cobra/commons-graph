package edu.jhu.cobra.commons.graph.algorithm

// Design: docs/design-algorithm-pair-visits.md#visitpairsitems-lista-eligible-a---boolean-visit-a-a---boolean-boolean

/**
 * Hands each unordered pair of [items] to [visit] once, with the eligible items first. Each eligible item, in list
 * order, is paired with every later eligible item and then with every item that is not eligible; two items that are
 * not eligible are never paired. A visit that returns false ends the enumeration.
 *
 * [eligible] is called once for each item. With every item eligible the pairs are `(i, j)` with `i < j` in row order.
 * [visit] receives the earlier item first when both are eligible and the eligible item first otherwise. At most
 * `n * (n - 1) / 2` visits happen for `n` items. The only copies are the two lists the items split into.
 *
 * @param items The items to pair; a list of fewer than two items has no pair.
 * @param eligible Whether an item is paired with every other item; the other items are paired only with eligible ones.
 * @param visit Receives a pair; its answer false ends the enumeration.
 * @return True when every visit returned true, including when there was no pair; false when a visit returned false.
 */
public inline fun <A> visitPairs(
    items: List<A>,
    eligible: (A) -> Boolean,
    visit: (A, A) -> Boolean,
): Boolean {
    val (chosen, others) = items.partition(eligible)
    for ((index, first) in chosen.withIndex()) {
        for (next in index + 1 until chosen.size) if (!visit(first, chosen[next])) return false
        for (other in others) if (!visit(first, other)) return false
    }
    return true
}
