package edu.jhu.cobra.commons.graph.poset

// Design: docs/design-label-lookups.md#iposetresolvelabelidorboundlabel-label-int

/**
 * Returns the stored ID of [label] without creating a row, or null for an unstored structural bound.
 *
 * @throws IllegalStateException if an ordinary label has no row.
 */
public fun IPoset.resolveLabelIdOrBound(label: Label): Int? {
    val id = resolveLabelId(label)
    check(id != null || label == Label.INFIMUM || label == Label.SUPREMUM) {
        "Missing poset label ${label.core}"
    }
    return id
}
