package edu.jhu.cobra.commons.graph.algorithm

// Design: docs/design-transparent-joins.md#design-overview

/**
 * The members of [of], with each transparent member replaced by its own members, one level deep.
 *
 * [members] is read once for [of] and once for each transparent member, in the order of the first read. A member that
 * [transparent] rejects keeps its place; a transparent member is replaced by the keys of its own members, which are
 * not tested again, so a transparent member among them stays in the result. When a member was replaced, the result
 * lists each key once, at its first position; when no member is transparent, the keys of the first read are returned
 * as they are, repeats included. [transparent] is called once per member of [of].
 *
 * @param of The key whose members are read.
 * @param members The members of a key, each as its key and a payload, which this function ignores.
 * @param transparent Whether a member is replaced by its own members.
 * @return The keys of the members of [of] after the replacement.
 */
public inline fun <K, P> expandTransparentMembers(
    of: K,
    members: (K) -> List<Pair<K, P>>,
    transparent: (K) -> Boolean,
): List<K> {
    val keys = members(of).map { it.first }
    var expanded: MutableSet<K>? = null
    for ((index, key) in keys.withIndex()) {
        if (transparent(key)) {
            val result = expanded ?: LinkedHashSet(keys.subList(0, index)).also { expanded = it }
            for ((member, _) in members(key)) result += member
        } else {
            expanded?.add(key)
        }
    }
    return expanded?.toList() ?: keys
}

/**
 * The edge from [of] to [source] among its members, found directly or through one transparent member.
 *
 * The members of [of] are read once. An edge to [source] among them is returned first, under the ID that [edgeId]
 * builds from [of] and [source]. Otherwise each transparent member is tried in order, reading its own members once, and
 * the first that holds [source] gives its edge, under the ID that [edgeId] builds from that transparent member and
 * [source]. [transparent] is called once per member of [of] reached before the edge is found.
 *
 * @param of The key whose members are read.
 * @param source The key of the member whose edge is wanted.
 * @param members The members of a key, each as its key and the payload of its edge.
 * @param transparent Whether a member of [of] is read through for [source].
 * @param edgeId The identity of an edge from a key to a member, built from the key that holds the edge and the member.
 * @return The identity and the payload of the edge; null when [source] is no member of [of] or of a transparent
 *   member of [of].
 */
public inline fun <K, P, I> memberEdgeTo(
    of: K,
    source: K,
    members: (K) -> List<Pair<K, P>>,
    transparent: (K) -> Boolean,
    edgeId: (K, K) -> I,
): Pair<I, P>? {
    val own = members(of)
    own.firstOrNull { it.first == source }?.let { return edgeId(of, source) to it.second }
    for ((through, _) in own) {
        if (!transparent(through)) continue
        members(through).firstOrNull { it.first == source }?.let { return edgeId(through, source) to it.second }
    }
    return null
}
