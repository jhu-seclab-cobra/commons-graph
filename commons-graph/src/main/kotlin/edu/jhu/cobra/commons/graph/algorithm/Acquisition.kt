package edu.jhu.cobra.commons.graph.algorithm

// Design: docs/design-algorithm-acquisition-and-checks.md#acquireall

/**
 * Looks up each of [keys] in order and immediately calls [validate] on each value found.
 * Only after all checks pass, calls [create] in order for each missing position.
 * Keep [keys] stable during both passes. The returned values follow the same order.
 */
public inline fun <K, V : Any> acquireAll(
    keys: List<K>,
    lookup: (K) -> V?,
    validate: (V) -> Unit,
    create: (K) -> V,
): List<V> {
    val values = keys.mapTo(ArrayList(keys.size)) { key -> lookup(key)?.also(validate) }
    keys.forEachIndexed { index, key ->
        if (values[index] == null) values[index] = create(key)
    }
    return values.requireNoNulls()
}
