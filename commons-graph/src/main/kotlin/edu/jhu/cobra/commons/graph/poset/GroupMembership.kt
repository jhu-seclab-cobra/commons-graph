package edu.jhu.cobra.commons.graph.poset

// Design: docs/design-label-group-membership.md#groupmembershipgroup-g-groupof-label---g-label---boolean

/**
 * A memoized predicate over labels that holds when [groupOf] projects a label to [group].
 *
 * The projection [groupOf] runs at most once per distinct label for the lifetime of the returned predicate, and both
 * `true` and `false` answers are cached in one `HashMap`.
 *
 * Cost: one [groupOf] call and one map insertion per previously unseen label, and one map lookup per repeated label.
 *
 * @param G The type of a group value.
 * @param group The target group value to match by equality.
 * @param groupOf Projects each [Label] to its group value.
 * @return A predicate that returns `true` when a label projects to [group].
 */
public fun <G> groupMembership(
    group: G,
    groupOf: (Label) -> G,
): (Label) -> Boolean {
    val membership = HashMap<Label, Boolean>()
    return { label -> membership.getOrPut(label) { groupOf(label) == group } }
}
