package edu.jhu.cobra.commons.graph

import edu.jhu.cobra.commons.value.IValue

// Design: docs/design-property-merge-operations.md#design-overview

/**
 * The member merge of a set-valued property. Each writer adds the members its after-image holds beyond its
 * before-image and removes the members its before-image held beyond its after-image. The result is the [base]
 * members plus all additions minus all removals; a member no writer changes keeps its base state, and a member
 * one writer adds and another removes fails the whole set. The result does not depend on the order of the writers
 * or on repeated writers.
 *
 * The caller owns the stored form: [read] gives the members of a stored value and [write] gives the stored value
 * of merged members. The operation calls [read] once for the base and once for each image of each change, never
 * for an absent key, and calls [write] only for a result that differs from the base; a caller that caches decoded
 * values keeps its cache in [read]. [options] decides what a created or a deleted key means.
 *
 * @param V The stored value type; an absent key is null.
 * @param M The member type.
 * @param base The current stored value; null when the key is absent.
 * @param changes Each writer's before-image and after-image.
 * @param options The removal and key-presence choices.
 * @param read The members of a stored value.
 * @param write The stored value of the merged members.
 * @return The base object when the members are the base members and the key presence is the base's; null for an
 *   absent key; otherwise the written value.
 * @throws MergeConflictException when a member is added and removed, or, under
 *   [MemberMergeOptions.failOnCreateAndDelete], when the key is created and deleted.
 */
public fun <V : Any, M> mergeMembers(
    base: V?,
    changes: Collection<WriterChange<V?>>,
    options: MemberMergeOptions,
    read: (V) -> Set<M>,
    write: (Set<M>) -> V,
): V? {
    fun membersOf(value: V?): Set<M> = if (value == null) emptySet() else read(value)
    val creates = changes.any { it.before == null && it.after != null }
    val deletes = changes.any { it.before != null && it.after == null }
    if (options.failOnCreateAndDelete && creates && deletes) throw MergeConflictException("key is created and deleted")
    val baseMembers = membersOf(base)
    val merged =
        mergeMemberSets(
            baseMembers,
            changes.map { WriterChange(membersOf(it.before), membersOf(it.after)) },
            options.applyRemovals,
        )
    return when {
        dropsKey(options, deletes, merged) -> null
        merged == baseMembers && keepsBaseKey(options, base != null, creates) -> base
        else -> write(merged)
    }
}

// A deleted key stays absent when no member remains, under the option.
private fun dropsKey(
    options: MemberMergeOptions,
    deletes: Boolean,
    merged: Set<*>,
): Boolean = options.deleteDropsEmptyKey && deletes && merged.isEmpty()

// The base object stands for the result unless a created key must be written, even empty.
private fun keepsBaseKey(
    options: MemberMergeOptions,
    baseExists: Boolean,
    creates: Boolean,
): Boolean = baseExists || !(options.createdEmptyKeyStays && creates)

/**
 * The [PropertyMergeLaw] that merges the members of a set-valued property by [mergeMembers].
 *
 * @param M The member type.
 * @param options The removal and key-presence choices.
 * @param read The members of a stored value.
 * @param write The stored value of the merged members.
 */
public fun <M> memberMergeLaw(
    options: MemberMergeOptions,
    read: (IValue) -> Set<M>,
    write: (Set<M>) -> IValue,
): PropertyMergeLaw = PropertyMergeLaw { base, changes -> mergeMembers(base, changes, options, read, write) }

/**
 * The member rule on plain sets: the [base] plus the additions of [changes] minus their removals, or, with
 * [applyRemovals] false, the base plus the additions.
 *
 * @throws MergeConflictException when a member is added by one writer and removed by another.
 */
internal fun <M> mergeMemberSets(
    base: Set<M>,
    changes: Collection<WriterChange<Set<M>>>,
    applyRemovals: Boolean,
): Set<M> {
    val added = changes.flatMapTo(HashSet()) { it.after - it.before }
    if (!applyRemovals) return base + added
    val removed = changes.flatMapTo(HashSet()) { it.before - it.after }
    val opposed = added intersect removed
    if (opposed.isNotEmpty()) throw MergeConflictException("members $opposed are added and removed")
    return (base + added) - removed
}
