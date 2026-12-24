package edu.jhu.cobra.commons.graph.index

// Design: docs/design-keyed-index.md#keyedindexk-v--any-s

/**
 * One derived entry per key, reused while it follows the stored value and decoded again otherwise.
 *
 * [of] returns the entry held under a key when [follows] accepts the stored value for it. For any other stored value
 * it calls [decode] once, holds the result under the key in place of the old entry, and returns it. An accepted
 * follow may change the entry, for example [FollowedSteps.follow] undoes steps; this class never reads an entry.
 *
 * Not thread-safe: one owner calls every operation.
 *
 * @param K The key type, compared by `equals` and `hashCode`.
 * @param V The entry type.
 * @param S The stored value type; it may admit null for an absent value.
 * @param decode Builds the entry of a stored value that no held entry follows.
 * @param follows Whether [V] accepts a stored value as one it follows, possibly updating itself.
 */
public class KeyedIndex<K, V : Any, S>(
    private val decode: (S) -> V,
    private val follows: (V, S) -> Boolean,
) {
    private val entries = HashMap<K, V>()

    /**
     * The entry of [key] for [stored]: the held entry when it follows [stored], otherwise the entry decoded from
     * [stored], which replaces it.
     */
    public fun of(
        key: K,
        stored: S,
    ): V {
        val known = entries[key]
        if (known != null && follows(known, stored)) return known
        return decode(stored).also { entries[key] = it }
    }
}
