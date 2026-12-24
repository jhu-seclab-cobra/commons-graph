package edu.jhu.cobra.commons.graph.algorithm

// Design: docs/design-algorithm-parallel-targets.md#sourcepositionpath-string-offset-int

/**
 * A source coordinate formed by a file [path] and an [offset] within that file.
 *
 * Positions compare by [path] first in lexicographic order, then by [offset] in ascending numeric order.
 *
 * @property path The file path of the coordinate.
 * @property offset The offset within the file.
 */
public data class SourcePosition(
    public val path: String,
    public val offset: Int,
) : Comparable<SourcePosition> {
    override fun compareTo(other: SourcePosition): Int = compareValuesBy(this, other, { it.path }, { it.offset })
}

/**
 * Returns the elements of this sequence ordered by [position] and then [tie], preserving encounter order among equal
 * keys.
 *
 * [position] and [tie] are each called once per element before sorting rather than on each comparison.
 *
 * @param V The element type.
 * @param position The source coordinate of an element.
 * @param tie The tie-breaker identifier of an element when positions compare equal.
 * @return The elements in ascending order of position, then tie identifier.
 */
public fun <V> Sequence<V>.sortedByPosition(
    position: (V) -> SourcePosition,
    tie: (V) -> String,
): List<V> {
    val keyed = mapTo(ArrayList()) { Triple(it, position(it), tie(it)) }
    keyed.sortWith(compareBy({ it.second }, { it.third }))
    return keyed.map { it.first }
}
