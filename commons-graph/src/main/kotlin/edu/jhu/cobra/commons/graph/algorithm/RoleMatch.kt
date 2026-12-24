package edu.jhu.cobra.commons.graph.algorithm

// Design: docs/design-role-lookup.md#rolematchowner-p-role-r

/**
 * The answer of a [RoleLookup]: the [owner] of a position and the first [role] whose position for that owner is the
 * position looked up.
 *
 * @param P The type of positions and owners.
 * @param R The type of roles.
 */
public data class RoleMatch<P, R>(
    val owner: P,
    val role: R,
)
