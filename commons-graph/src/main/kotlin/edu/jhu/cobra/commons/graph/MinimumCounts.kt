package edu.jhu.cobra.commons.graph

// Design: docs/design-minimum-counts.md#minimumcountskeys-collectionk-sources-listmapk-int-comparator-comparatorin-k-mapk-int

/**
 * Returns the least count recorded for each of [keys] in the [sources] that contain it.
 * The result iterates in [comparator] order, preserving input order among ties.
 *
 * @throws NoSuchElementException if no source holds a requested key.
 */
public fun <K> minimumCounts(
    keys: Collection<K>,
    sources: List<Map<K, Int>>,
    comparator: Comparator<in K>,
): Map<K, Int> =
    keys.sortedWith(comparator).associateWith { key ->
        var minimum: Int? = null
        for (source in sources) {
            val count = source[key] ?: continue
            if (minimum == null || count < minimum) minimum = count
        }
        minimum ?: throw NoSuchElementException("No count recorded for key $key")
    }
