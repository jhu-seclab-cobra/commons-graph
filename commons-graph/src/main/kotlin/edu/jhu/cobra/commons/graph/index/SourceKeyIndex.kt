package edu.jhu.cobra.commons.graph.index

// Design: docs/design-source-key-index.md#indexsourcesbykeysources-outgoing-keyifeligible

/**
 * Indexes [sources] by the non-null keys extracted from their [outgoing] records.
 *
 * Iterates [sources] once in encounter order, calls [outgoing] once per source, and calls [keyIfEligible] once per
 * record in sequence order. Each eligible record adds its source to a [LinkedHashSet] under that key, keeping the
 * order in which sources first produce the key. Sources with no eligible record produce no entry. Both the returned
 * map and its sets are mutable and owned by the caller.
 *
 * @param S The source element type.
 * @param R The outgoing record type.
 * @param K The non-null index key type, compared by `equals` and `hashCode`.
 * @param sources The sources to index in order.
 * @param outgoing Supplies the outgoing records of one source.
 * @param keyIfEligible Returns the key of an eligible record, or null to skip it.
 * @return A mutable map from each key to the mutable insertion-ordered set of sources with an eligible record.
 */
public fun <S, R, K : Any> indexSourcesByKey(
    sources: Iterable<S>,
    outgoing: (S) -> Sequence<R>,
    keyIfEligible: (R) -> K?,
): MutableMap<K, MutableSet<S>> {
    val index = HashMap<K, MutableSet<S>>()
    for (source in sources) {
        for (record in outgoing(source)) {
            val key = keyIfEligible(record) ?: continue
            index.getOrPut(key, ::LinkedHashSet).add(source)
        }
    }
    return index
}
