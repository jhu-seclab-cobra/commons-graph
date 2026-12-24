package edu.jhu.cobra.commons.graph.poset

// Design: docs/design-parent-claim.md#parentclaimposetbase-iposet--iposet

/**
 * A view of [base] in which the parents of a label are written once. Reads forward to [base]; [setParents] records
 * the parents of a label that has none, accepts a repeat of exactly the recorded parents without a write, and
 * refuses any other parents.
 *
 * The view keeps no state of its own: every recorded parent is in [base].
 *
 * @param base The poset that holds the labels and their parents.
 */
public class ParentClaimPoset(
    private val base: IPoset,
) : IPoset by base {
    /**
     * Records [parents] for [label] when it has no parents; does nothing when [label] already has exactly [parents].
     *
     * @throws IllegalStateException if [label] has recorded parents that differ from [parents].
     */
    override fun setParents(
        label: Label,
        parents: Map<String, Label>,
    ) {
        val recorded = base.getParents(label)
        check(recorded.isEmpty() || recorded == parents) { "Parents of ${label.core} are recorded and differ" }
        if (recorded.isEmpty()) base.setParents(label, parents)
    }
}
