package edu.jhu.cobra.commons.graph.poset

// Design: docs/design-inheritance-order.md#iposetinheritanceorderlabel-label-listlabel

/**
 * The labels a read under [label] inherits from, nearest first: [label] itself, its proper ancestors other than
 * [Label.INFIMUM] in the order [IPoset.getAncestors] gives (breadth-first over the named parents), and last
 * [Label.INFIMUM], the baseline every label inherits. Each label occurs once, so a label reached by two parent paths
 * keeps its first position, and a named parent that is [Label.INFIMUM] never outranks an ordinary ancestor.
 *
 * The function reads [IPoset.getAncestors] once and adds no member to [IPoset]. A position in the list is the
 * distance of a label from [label].
 *
 * @param label The label of the read.
 * @return The list, with [label] first and [Label.INFIMUM] last; `[Label.INFIMUM]` alone for [Label.INFIMUM].
 */
public fun IPoset.inheritanceOrder(label: Label): List<Label> {
    val ordinary = getAncestors(label).filter { it != Label.INFIMUM }
    return (sequenceOf(label) + ordinary + Label.INFIMUM).distinct().toList()
}
