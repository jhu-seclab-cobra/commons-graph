package edu.jhu.cobra.commons.graph.algorithm

// Design: docs/design-algorithm-transparent-elements.md#expandtransparentby

/**
 * Replaces each occurrence selected by [transparent] with its [expand] sequence, one level deep.
 *
 * Returns this list unchanged, including repeats, when nothing is selected. Otherwise keeps the first
 * element of each [keyOf] result in expanded order. Each input occurrence is tested once and each selected
 * occurrence expanded once. The caller can expand recursively inside [expand] on an acyclic structure.
 *
 * Expansions must be finite and keys must have stable equality and hash codes.
 * Exceptions from the supplied functions propagate unchanged.
 */
public inline fun <T, K> List<T>.expandTransparentBy(
    transparent: (T) -> Boolean,
    keyOf: (T) -> K,
    expand: (T) -> Sequence<T>,
): List<T> {
    if (isEmpty()) return this
    var expanded: ArrayList<T>? = null
    for ((index, element) in withIndex()) {
        if (transparent(element)) {
            val result = expanded ?: ArrayList(subList(0, index)).also { expanded = it }
            result.addAll(expand(element))
        } else {
            expanded?.add(element)
        }
    }
    return expanded?.distinctBy(keyOf) ?: this
}
