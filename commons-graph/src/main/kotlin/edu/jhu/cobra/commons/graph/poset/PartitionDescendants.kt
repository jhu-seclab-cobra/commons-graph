package edu.jhu.cobra.commons.graph.poset

// Design: docs/design-label-partition-descendants.md#partitiondescendantsitems-start-labelof-partitionof-ancestors-listt

/**
 * The items of [items], in input order, whose label is a strict descendant of [start] in the same partition.
 *
 * For each item, the function reads its label with [labelOf] and evaluates three tests in order, short-circuiting on
 * the first failure:
 * 1. The label is not equal to [start].
 * 2. The label's partition under [partitionOf] equals `partitionOf(start)`.
 * 3. [start] appears in [ancestors] of the label.
 *
 * Because of short-circuiting, [ancestors] is called only for items that satisfy the first two tests, and scanning
 * [ancestors] stops as soon as [start] is reached.
 *
 * Cost: one [partitionOf] call for [start], one [labelOf] call per item, at most one [partitionOf] call per item whose
 * label differs from [start], and one [ancestors] call per item that satisfies the first two tests. No result list is
 * allocated when no item matches.
 *
 * @param T The type of an item.
 * @param L The type of a label.
 * @param P The type of a partition identifier.
 * @param items The candidate items, in the order the result preserves.
 * @param start The reference label; excluded from the result.
 * @param labelOf Extracts the label of an item.
 * @param partitionOf Extracts the partition identifier of a label.
 * @param ancestors Supplies the ancestors of a label as a lazy sequence.
 * @return The matching items in input order.
 */
public inline fun <T, L, P> partitionDescendants(
    items: Sequence<T>,
    start: L,
    labelOf: (T) -> L,
    partitionOf: (L) -> P,
    ancestors: (L) -> Sequence<L>,
): List<T> {
    val partition = partitionOf(start)
    var selected: ArrayList<T>? = null
    for (item in items) {
        val label = labelOf(item)
        if (label != start && partitionOf(label) == partition && start in ancestors(label)) {
            (selected ?: ArrayList<T>().also { selected = it }).add(item)
        }
    }
    return selected ?: emptyList()
}
