package edu.jhu.cobra.commons.graph.storage

// Design: docs/design-storage-cell-grouping.md#contentmapgroupcellskey-accept-keysof-mapk-setstring

/**
 * Groups the second address component of accepted cells in this content row under each key returned by [keysOf].
 *
 * Visits each property in the row once in row order. For each name, asks the codec of [key] for its address pair; a
 * name outside the family (`null` address) is skipped, and an address failure inside the family propagates unchanged.
 * Calls [accept] with the address components and skips the cell without reading its payload when false. Otherwise reads
 * the cell payload once via [PropertyValue.get] and adds the second address component to the set of each group key
 * returned by [keysOf]. Group keys keep the order of their first appearance, and each group's members keep encounter
 * order without duplicates.
 *
 * @param T The immutable payload type of the indexed family.
 * @param K The group key type.
 * @param key The registered indexed family key whose cells are grouped.
 * @param accept Predicate on the first and second address components; returning false skips reading the cell payload.
 * @param keysOf Derives the group keys for an accepted cell from its first address component and decoded payload.
 * @return Each group key mapped to its set of second address components in encounter order.
 */
public fun <T : Any, K> ContentMap.groupCells(
    key: IndexedPropertyKey<T>,
    accept: (first: String, second: String) -> Boolean,
    keysOf: (first: String, cell: T) -> Iterable<K>,
): Map<K, Set<String>> {
    val grouped = LinkedHashMap<K, MutableSet<String>>()
    for ((name, value) in this) {
        val (first, second) = key.indexedCodec.cellAddress(name) ?: continue
        if (accept(first, second)) {
            val cell = value.get(key)
            for (groupKey in keysOf(first, cell)) {
                grouped.getOrPut(groupKey, ::LinkedHashSet).add(second)
            }
        }
    }
    return grouped
}
