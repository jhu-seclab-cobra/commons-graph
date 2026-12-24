package edu.jhu.cobra.commons.graph.algorithm

// Design: docs/design-algorithm-ambiguous-groups.md#iterabletambiguousgroupmemberseligible-keyof-accepts-sett

/**
 * The members of the ambiguous groups of these items. The eligible items are grouped by their key; a group is
 * ambiguous when it holds two or more items and [accepts] holds for every one of them. An item with no key belongs to
 * no group.
 *
 * The tests run in this order: [eligible] once per item, [keyOf] once per eligible item, and then, per group of two
 * or more items in the order of its first item, [accepts] on its items in order until the first it rejects. A group of
 * one item and a group after its first rejection call [accepts] no more.
 *
 * @param T The item type; equality and hash code determine the members of the result.
 * @param K The key type; equality and hash code determine the groups.
 * @param eligible Whether an item takes part.
 * @param keyOf The key of an eligible item, or null when it has none.
 * @param accepts Whether an item of a group of two or more allows the group to be ambiguous; every item is accepted
 *   by default.
 * @return The items of every ambiguous group, as one set.
 */
public fun <T, K : Any> Iterable<T>.ambiguousGroupMembers(
    eligible: (T) -> Boolean,
    keyOf: (T) -> K?,
    accepts: (T) -> Boolean = { true },
): Set<T> {
    val groups = filter(eligible).groupBy(keyOf)
    val members = HashSet<T>()
    for ((key, group) in groups) {
        if (key != null && group.size > 1 && group.all(accepts)) members.addAll(group)
    }
    return members
}
