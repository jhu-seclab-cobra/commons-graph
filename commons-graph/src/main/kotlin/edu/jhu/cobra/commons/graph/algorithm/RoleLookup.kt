package edu.jhu.cobra.commons.graph.algorithm

// Design: docs/design-role-lookup.md#rolelookuproles-listr-owner-p---p-position-r-p---p-exists-p---boolean

/**
 * Finds the owner and the role of a position: the position is the one a role names for its owner. [lookup] reads the
 * owner of the position with [owner], then tries the [roles] in order and takes the first role whose [position] for
 * that owner is the position looked up.
 *
 * A null answer is remembered for a position only when [exists] holds for it at the time of the answer, because the
 * owner and the role of an existing position never change while an absent position can still appear later. A
 * remembered position answers null with one set probe and calls no function of the caller. A non-null answer is never
 * remembered; an absent position is looked up again at each call.
 *
 * Calls of one lookup: one [owner] call; when it gives an owner, one [position] call for each role until one matches;
 * one [exists] call for a null answer. The remembered positions are one hash set that grows with the existing
 * positions that matched no role. The lookup is not thread-safe: it keeps that set without a lock, so one thread uses
 * one lookup.
 *
 * @param P The type of positions and owners; equality and hash code decide which positions are remembered.
 * @param R The type of roles.
 * @param roles The roles to try, in order.
 * @param owner The owner of a position, or null when it has none.
 * @param position The position that a role has for an owner, or null when the owner has none for it.
 * @param exists Whether a position exists now.
 */
public class RoleLookup<P, R>(
    private val roles: List<R>,
    private val owner: (P) -> P?,
    private val position: (R, P) -> P?,
    private val exists: (P) -> Boolean,
) {
    private val noRole = HashSet<P>()

    /**
     * The owner of [position] and the first role whose position for that owner is [position], or null when the
     * position has no owner or no role matches.
     */
    public fun lookup(position: P): RoleMatch<P, R>? {
        if (position in noRole) return null
        val ownerOfPosition = owner(position)
        val role = ownerOfPosition?.let { id -> roles.firstOrNull { this.position(it, id) == position } }
        if (ownerOfPosition != null && role != null) return RoleMatch(ownerOfPosition, role)
        if (exists(position)) noRole += position
        return null
    }
}
