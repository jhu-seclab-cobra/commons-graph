package edu.jhu.cobra.commons.graph.poset

// Design: docs/design-label-history.md#labelownentryfirst-int-latest-int

/**
 * The collapse counts recorded for an own [Label] of a fact: the count of the label at its first record and at its
 * latest own write, if any.
 *
 * @property first The collapse count of the label at the fact's first record under it.
 * @property latest The collapse count of the label at the fact's latest own write, or null when only a removal
 *   promoted the label to own.
 */
public data class LabelOwnEntry(
    public val first: Int,
    public val latest: Int?,
)
