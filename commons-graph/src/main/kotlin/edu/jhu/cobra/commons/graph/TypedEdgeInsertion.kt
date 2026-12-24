package edu.jhu.cobra.commons.graph

import edu.jhu.cobra.commons.graph.storage.criticalSection

// Design: docs/design-typed-edge-payloads.md#getoraddtypededgefrom-to-type-typeproperty

/**
 * Returns the Edge from [from] to [to] whose tag is the name of [type], added when absent with [typeProperty] set to
 * [type]. The lookup and the addition run in one critical section of [storage], so a repeated call returns the same
 * Edge. No Node type is checked. One lookup, at most one Edge write and one property write.
 *
 * @throws EntityNotExistException if an end is not a Node of this Graph and the Edge is absent.
 */
context(scope: GraphWrite<*>)
public fun <E : AbcEdge, T : IEntity.Type> AbcMultipleGraph<*, E>.getOrAddTypedEdge(
    from: AbcNode,
    to: AbcNode,
    type: T,
    typeProperty: TypeProperty<E, T>,
): E {
    scope.checkWrite()
    return storage.criticalSection {
        getEdge(from.id, to.id, type.name) ?: addEdge(from.id, to.id, type.name).also { typeProperty.set(it, type) }
    }
}

/**
 * Returns the Edge of kind [kind] from [from] to [to], added when absent, with a payload that is written once and
 * required to be the same on reuse. The checks and the order are those of [addTypedEdge]: [from] carries
 * [TypedEdgeKind.fromType], [to] carries [TypedEdgeKind.toType], then [validate] runs, and a failure ends the call
 * before any write. Then, in one critical section of [storage], the Edge is looked up; when absent it is added with
 * [TypedEdgeKind.edgeType] and [initialize] runs on it, and when present [matches] runs on it. One type read per end,
 * one lookup, at most one Edge write and one call of [initialize] or [matches].
 *
 * @param validate Throws when the payload is unacceptable; the default accepts any.
 * @param initialize Writes the payload onto an Edge this call added; never called for an existing Edge.
 * @param matches Throws when the payload of an existing Edge differs from the one wanted; never called for an Edge
 *   this call added. A throw leaves the Graph as it was before the call.
 * @throws IllegalArgumentException if an end carries another type; whatever [validate] and [matches] throw.
 * @throws EntityNotExistException if an end is not a Node of this Graph and the types matched.
 */
context(scope: GraphWrite<*>)
public fun <N : AbcNode, E : AbcEdge, T : IEntity.Type> AbcMultipleGraph<N, E>.addTypedEdgeWithPayload(
    from: AbcNode,
    to: AbcNode,
    kind: TypedEdgeKind<E, T>,
    validate: () -> Unit = {},
    initialize: (E) -> Unit,
    matches: (E) -> Unit,
): E {
    scope.checkWrite()
    requireNodeType(from, kind.fromType, kind.nodeTypeName)
    requireNodeType(to, kind.toType, kind.nodeTypeName)
    validate()
    return storage.criticalSection {
        val tag = kind.edgeType.name
        val existing = getEdge(from.id, to.id, tag)
        if (existing == null) {
            addEdge(from.id, to.id, tag).also {
                kind.edgeTypeProperty.set(it, kind.edgeType)
                initialize(it)
            }
        } else {
            existing.also(matches)
        }
    }
}
