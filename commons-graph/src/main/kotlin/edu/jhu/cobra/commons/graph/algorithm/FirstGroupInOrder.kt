package edu.jhu.cobra.commons.graph.algorithm

// Design: docs/design-label-lookups.md#firstgroupinorderrecords-iterablet-keyof-t---k-order-iterablek-listt

/**
 * Groups finite [records] once by [keyOf] and returns the group of the first key in [order] with records.
 * The group retains encounter order. An empty list means no key matched.
 */
public inline fun <T, K> firstGroupInOrder(
    records: Iterable<T>,
    keyOf: (T) -> K,
    order: Iterable<K>,
): List<T> {
    val groups = records.groupBy(keyOf)
    return order.firstNotNullOfOrNull { groups[it] }.orEmpty()
}
