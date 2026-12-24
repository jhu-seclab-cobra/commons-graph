package edu.jhu.cobra.commons.graph

// Design: docs/design-nullable-get-or-put.md#mutablemapk-vgetorputnullablekey-k-compute----v-v

/**
 * The value stored for [key], or, when the map holds no entry for it, [compute]'s result stored and returned. Unlike
 * `getOrPut`, an entry whose value is null counts as present, so a null result is computed once per key.
 *
 * @param K The key type.
 * @param V The value type; a stored null stands for a computed absence.
 * @param key The key to read.
 * @param compute The value to store when [key] has no entry; it runs at most once per key unless it removes the entry.
 * @return The stored or computed value, null included.
 */
public inline fun <K, V : Any> MutableMap<K, V?>.getOrPutNullable(
    key: K,
    compute: () -> V?,
): V? {
    if (containsKey(key)) return get(key)
    val value = compute()
    put(key, value)
    return value
}
