package edu.jhu.cobra.commons.graph.algorithm

// Design: docs/design-algorithm-distinct-links.md#function-specifications

/**
 * Calls [link] once per new key in first-occurrence order, on its first source in [sources].
 * Calls [idOf] once per source and links before requesting the next source.
 *
 * Fills [seen] with linked keys, leaving the target key [skip] out of every insertion.
 * Pass the same set across targets to link each key only to its first eligible target.
 * Keys must have stable equality and hash codes. Neither callback may modify [sources] or [seen].
 */
public inline fun <T, K> linkDistinct(
    sources: Iterable<T>,
    idOf: (T) -> K,
    skip: K,
    seen: MutableSet<K> = HashSet(),
    link: (T) -> Unit,
): Unit {
    for (source in sources) {
        val key = idOf(source)
        if (key == skip || !seen.add(key)) continue
        link(source)
    }
}
