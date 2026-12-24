package edu.jhu.cobra.commons.graph

// Design: docs/design-property-merge-operations.md#membermergeoptions

/**
 * The choices of a [member merge][mergeMembers] about removals and about whether the property key is present.
 * A caller states all four at one place; the operation has no default for any of them.
 *
 * @property applyRemovals Whether the members a writer's before-image held beyond its after-image are removed.
 *   False gives the additions-only union: no member is removed and no member can oppose another.
 * @property failOnCreateAndDelete Whether one writer creating the key against another deleting it fails the set.
 * @property deleteDropsEmptyKey Whether a merge that has a deleting writer and no member left is an absent key.
 * @property createdEmptyKeyStays Whether a key a writer created with no member stays present, as an empty
 *   value, when the base is absent and no member was added.
 */
public data class MemberMergeOptions(
    val applyRemovals: Boolean,
    val failOnCreateAndDelete: Boolean,
    val deleteDropsEmptyKey: Boolean,
    val createdEmptyKeyStays: Boolean,
)
