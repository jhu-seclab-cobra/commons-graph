package edu.jhu.cobra.commons.graph.poset

// Design: docs/design-label-history.md#labeloriginreadso-out-w

/**
 * Reads the [Label] and writer identity of a caller origin [O], and produces the same writer under another [Label].
 *
 * @param O The caller's origin type.
 * @param W The caller's writer identifier type.
 */
public interface LabelOriginReads<O, out W> {
    /** The label at which [origin] was recorded. */
    public fun labelOf(origin: O): Label

    /** The writer carried by [origin]. */
    public fun writerOf(origin: O): W

    /** The origin carrying the same writer as [origin] under [label]. */
    public fun atLabel(
        origin: O,
        label: Label,
    ): O
}
