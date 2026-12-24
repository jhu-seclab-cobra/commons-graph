package edu.jhu.cobra.commons.graph

// Design: docs/design-node-interning.md#internnodekey-lookup-validate-create

/**
 * Looks up a Node under [key] through [lookup]; on a hit, runs [validate] on the stored Node and returns it, and on a
 * miss, runs [create] with [key] to allocate and initialize a new Node and returns it.
 *
 * Performs one [lookup] call and either one [validate] call (on a hit) or one [create] call (on a miss). When
 * [validate] throws, the error propagates and [create] is not called. Takes no lock; callers that require atomic lookup
 * and creation call this inside their own critical section.
 *
 * @param N The node type.
 * @param key The stable node identifier.
 * @param lookup Returns the existing Node under [key], or null when absent.
 * @param validate Checks a stored Node returned by [lookup]; runs on a hit only.
 * @param create Allocates and initializes the Node under [key]; runs on a miss only.
 * @return The validated existing Node or the newly created Node.
 */
public inline fun <N : Any> internNode(
    key: NodeID,
    lookup: (NodeID) -> N?,
    validate: (N) -> Unit = {},
    create: (NodeID) -> N,
): N {
    val existing = lookup(key)
    if (existing != null) {
        validate(existing)
        return existing
    }
    return create(key)
}
