package edu.jhu.cobra.commons.graph

// Design: docs/design-agreed-value.md#iterabletagreedvalueprojection-t---r-r

/**
 * The one value [projection] gives on every element, or null when the collection is empty or two elements give
 * different values (by `equals`). The reading stops at the first element that disagrees with the first one, and
 * [projection] runs once per element read.
 *
 * @param T The element type.
 * @param R The projected type; [projection] gives a non-null value.
 * @param projection The value each element stands for.
 * @return The agreed value; null for no element or for a disagreement.
 */
public inline fun <T, R : Any> Iterable<T>.agreedValue(projection: (T) -> R): R? {
    var agreed: R? = null
    for (element in this) {
        val value = projection(element)
        if (agreed == null) {
            agreed = value
        } else if (agreed != value) {
            return null
        }
    }
    return agreed
}
