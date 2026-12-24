package edu.jhu.cobra.commons.graph.index

// Design: docs/design-last-pair-cache.md#lastpaircachea-b-v

/**
 * Two-key memoization cache with a one-entry last-pair fast path in front of a nested [HashMap].
 *
 * [get] compares the requested key pair against this instance's last asked pair using `==` and returns the cached
 * value with no map lookup or allocation on a hit. On a miss, it consults the nested map and invokes `load` at most
 * once per distinct pair, then records the pair and value as the last pair. If `load` throws, nothing is cached and
 * the previous last pair stays unchanged.
 *
 * [sibling] creates another [LastPairCache] that shares the same nested map while starting with an empty last pair,
 * allowing views derived from a shared query to maintain independent last-pair state.
 *
 * Not thread-safe: one owner calls every operation on a cache and its siblings.
 *
 * @param A The first key type, compared by `equals` and `hashCode`.
 * @param B The second key type, compared by `equals` and `hashCode`.
 * @param V The cached value type.
 */
public class LastPairCache<A, B, V> private constructor(
    private val rows: HashMap<A, HashMap<B, V>>,
) {
    private var hasLast: Boolean = false
    private var lastFirst: A? = null
    private var lastSecond: B? = null
    private var lastValue: V? = null

    /** Creates an empty [LastPairCache]. */
    public constructor() : this(HashMap())

    /** Returns a cache that shares the nested map with this instance and starts with no last pair. */
    public fun sibling(): LastPairCache<A, B, V> = LastPairCache(rows)

    /**
     * Returns the cached value for ([first], [second]), loading it once with [load] when absent.
     *
     * Tests the last pair by `==` first, then consults the nested map, and records the pair as the last pair after
     * a lookup or load. When [load] throws, neither the nested map nor the last pair is modified.
     *
     * @param first The first key.
     * @param second The second key.
     * @param load Computes the value when ([first], [second]) is not yet cached.
     * @return The cached or loaded value.
     */
    public fun get(
        first: A,
        second: B,
        load: (A, B) -> V,
    ): V {
        if (hasLast && first == lastFirst && second == lastSecond) {
            @Suppress("UNCHECKED_CAST")
            return lastValue as V
        }
        val value = lookupOrLoad(first, second, load)
        lastFirst = first
        lastSecond = second
        lastValue = value
        hasLast = true
        return value
    }

    private fun lookupOrLoad(
        first: A,
        second: B,
        load: (A, B) -> V,
    ): V {
        val row =
            rows[first] ?: return load(first, second).also { loaded ->
                rows[first] = HashMap<B, V>().apply { put(second, loaded) }
            }
        val cached = row[second]
        if (cached != null || second in row) {
            @Suppress("UNCHECKED_CAST")
            return cached as V
        }
        return load(first, second).also { row[second] = it }
    }
}
