package edu.jhu.cobra.commons.graph

// Design: docs/design-property-merge-operations.md#design-overview

/**
 * The equal-result merge of a property whose writers must agree on a result, not on its encoding. The caller
 * supplies [same], the equality of two results (null, the absent key, equals only null), and [order], the total
 * order that picks one encoding of equal results.
 *
 * The checks run in this order, each on the pairs named:
 * 1. A writer whose before-image [same] calls equal to its after-image changes nothing and is dropped; with no
 *    writer left the result is [base].
 * 2. The first remaining after-value against each remaining after-value; a pair [same] calls different fails.
 * 3. The first after-value against [base]; equal results keep the base object.
 * 4. Each remaining before-image against [base]; a before-image [same] calls different from the base means the
 *    base moved away from the writer's read, and fails.
 * 5. Otherwise the result is the after-value, or the least of the after-values under [order] when several writers
 *    remain; null when the writers delete the key.
 *
 * The result does not depend on the order of the writers. [same] and [order] are the only reads of a value, so a
 * caller that decodes a value for them keeps its decode cache in them.
 *
 * @param V The value type; an absent key is null.
 * @param base The current value; null when the key is absent.
 * @param changes Each writer's before-image and after-image.
 * @param same The equality of two results.
 * @param order The order that selects one of several equal after-values.
 * @return The merged value; null when the merged key is absent.
 * @throws MergeConflictException when the writers write different results, or write against a moved base.
 */
public fun <V : Any> mergeEqualResults(
    base: V?,
    changes: Collection<WriterChange<V?>>,
    same: (V?, V?) -> Boolean,
    order: Comparator<in V>,
): V? {
    val changed = changes.filterNot { same(it.before, it.after) }
    if (changed.isEmpty()) return base
    val candidate = changed.first().after
    if (changed.any { !same(candidate, it.after) }) throw MergeConflictException("writers write different results")
    if (same(candidate, base)) return base
    if (changed.any { !same(it.before, base) }) throw MergeConflictException("write against a moved before-image")
    return if (candidate == null || changed.size == 1) candidate else changed.mapNotNull { it.after }.minWith(order)
}
