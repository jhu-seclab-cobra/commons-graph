package edu.jhu.cobra.commons.graph.algorithm

// Design: docs/design-algorithm-relation-classes.md#relationclasseselements-liste-related-e-e---boolean-setsete

/**
 * Groups [elements] into the classes that [related] joins and returns the classes of two or more elements. Each
 * element starts in a class of its own. The unordered pairs are visited once, in list order (by [visitPairs] with
 * every element eligible). A pair whose elements are already in one class is skipped without calling [related]; for
 * another pair [related] is called with the earlier element first, and when it answers true the two classes merge.
 * Two elements share a class when a chain of pairs on which [related] answered true joins them, so [related] needs no
 * transitivity.
 *
 * [related] is called at most once for each unordered pair, in the order of the list. With `n` elements that is at
 * most `n * (n - 1) / 2` calls; each visited pair also scans the classes to find its two, which is O(n). A class
 * keeps no order.
 *
 * @param elements The elements to group; distinct elements, since a class is a set.
 * @param related Whether two elements belong to one class.
 * @return The classes of two or more elements; empty for fewer than two elements or when no pair is related.
 */
public inline fun <E> relationClasses(
    elements: List<E>,
    related: (E, E) -> Boolean,
): Set<Set<E>> {
    val classes = elements.mapTo(ArrayList()) { mutableSetOf(it) }
    visitPairs(elements, { true }) { first, second ->
        val firstClass = classes.first { first in it }
        val secondClass = classes.first { second in it }
        if (firstClass !== secondClass && related(first, second)) {
            firstClass += secondClass
            classes.remove(secondClass)
        }
        true
    }
    return classes.filterTo(HashSet()) { it.size > 1 }
}
