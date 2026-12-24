package edu.jhu.cobra.commons.graph.algorithm

// Design: docs/design-algorithm-keyed-lookup.md#keyedlookuppointread-k---e-scan----sequencee-keyof-e---k-k---e

/**
 * Returns a lookup function `(K) -> E?` backed either by [pointRead] or by a single index built from [scan].
 *
 * When [pointRead] is non-null, it is returned directly and [scan] is never called. When [pointRead] is null, [scan]
 * is called once at creation and its elements are indexed by [keyOf], with later elements overriding earlier ones on
 * equal keys; each lookup then reads that index and returns null for any absent key.
 *
 * @param K The lookup key type; equality and hash code determine key matches in the index.
 * @param E The non-null element type returned by the lookup.
 * @param pointRead Direct per-key lookup, or null to build an index from [scan].
 * @param scan Supplies all candidate elements in encounter order when [pointRead] is null.
 * @param keyOf Extracts the lookup key of an element.
 * @return A function mapping each key to its element or null.
 */
public fun <K, E : Any> keyedLookup(
    pointRead: ((K) -> E?)?,
    scan: () -> Sequence<E>,
    keyOf: (E) -> K,
): (K) -> E? {
    if (pointRead != null) return pointRead
    val index = scan().associateBy(keyOf)
    return index::get
}
