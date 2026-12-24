package edu.jhu.cobra.commons.graph.poset

// Design: docs/design-label-history.md#labelcollapselog

/**
 * The collapses each [Label] stored: its collapse parent and, for each collapse numbered from zero, the number of
 * collapses the parent had stored when that collapse occurred.
 */
public interface LabelCollapseLog {
    /** The collapse parent of [label], or null for a label that never collapses. */
    public fun parent(label: Label): Label?

    /** The number of collapses [label] stored. */
    public fun count(label: Label): Int

    /** The parent's count at collapse [k] (numbered from 0) of [label], or null when no such collapse exists. */
    public fun link(
        label: Label,
        k: Int,
    ): Int?
}
