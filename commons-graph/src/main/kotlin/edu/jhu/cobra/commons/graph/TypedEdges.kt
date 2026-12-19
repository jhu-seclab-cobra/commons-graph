package edu.jhu.cobra.commons.graph

import edu.jhu.cobra.commons.graph.poset.Label
import edu.jhu.cobra.commons.graph.storage.criticalSection
import kotlin.reflect.KMutableProperty1

/**
 * The type contract of one kind of edge: the type its source Node must carry, the type its destination Node must
 * carry, its own edge type and how the types are read.
 *
 * @property fromType The type the source Node must carry.
 * @property toType The type the destination Node must carry.
 * @property edgeType The edge type; its name is the tag of every Edge of this kind.
 * @property edgeTypeProperty The property that holds the edge type of an Edge; an added Edge gets [edgeType] in it.
 * @property nodeTypeName Reads the name of the type a Node carries, or null when it carries none; [requireNodeType]
 *   compares it with the name of the expected type.
 */
public class TypedEdgeKind<E : AbcEdge, T : IEntity.Type>(
    public val fromType: IEntity.Type,
    public val toType: IEntity.Type,
    public val edgeType: T,
    public val edgeTypeProperty: KMutableProperty1<E, T>,
    public val nodeTypeName: (AbcNode) -> String?,
)

/**
 * Checks that [node] carries the type [expected], as [typeNameOf] reads it. One read, no write.
 *
 * @throws IllegalArgumentException "Node <id> must be <expected name>" if [typeNameOf] returns another name.
 */
public fun requireNodeType(
    node: AbcNode,
    expected: IEntity.Type,
    typeNameOf: (AbcNode) -> String?,
) {
    require(typeNameOf(node) == expected.name) { "Node ${node.id} must be ${expected.name}" }
}

/**
 * Returns the Edge of kind [kind] from [from] to [to], added when absent, after the checks in this order: [from]
 * carries [TypedEdgeKind.fromType], [to] carries [TypedEdgeKind.toType], then [validate] runs. A failing check or
 * [validate] ends the call before any write. Then, in one critical section of [storage], the lookup of the Edge, its
 * addition with [TypedEdgeKind.edgeType] when absent, and [record] on the Edge, which runs for an existing Edge as
 * well. A repeated call returns the same Edge. One type read per end, one lookup, at most one Edge write.
 *
 * @param validate Throws when the payload that [record] writes is unacceptable; the default accepts any.
 * @param record Writes the payload onto the Edge inside the critical section; the default writes nothing.
 * @throws IllegalArgumentException if an end carries another type; whatever [validate] throws.
 * @throws EntityNotExistException if an end is not a Node of this Graph and the types matched.
 */
public fun <N : AbcNode, E : AbcEdge, T : IEntity.Type> AbcMultipleGraph<N, E>.addTypedEdge(
    from: AbcNode,
    to: AbcNode,
    kind: TypedEdgeKind<E, T>,
    validate: () -> Unit = {},
    record: (E) -> Unit = {},
): E {
    requireNodeType(from, kind.fromType, kind.nodeTypeName)
    requireNodeType(to, kind.toType, kind.nodeTypeName)
    validate()
    return storage.criticalSection {
        val tag = kind.edgeType.name
        val edge = getEdge(from.id, to.id, tag)
            ?: addEdge(from.id, to.id, tag).also { kind.edgeTypeProperty.set(it, kind.edgeType) }
        record(edge)
        edge
    }
}

/**
 * Sets [property] of [entity] to [value] only when [order] ranks the stored value below [value]; a stored value that
 * ranks equal or higher stays. A read and at most one write; the caller that needs the pair to be atomic calls it
 * inside a critical section, as the `record` argument of [addTypedEdge] is.
 *
 * @return whether [property] changed.
 */
public fun <X : IEntity, C> raiseProperty(
    entity: X,
    property: KMutableProperty1<X, C>,
    value: C,
    order: Comparator<in C>,
): Boolean {
    if (order.compare(property.get(entity), value) >= 0) return false
    property.set(entity, value)
    return true
}

/**
 * Returns the children of [of] over the Edges whose edge type is [edgeType], in the order of its outgoing Edges.
 * [of] carries [ofType] (checked first), and an Edge counts when [edgeTypeProperty] holds [edgeType] on it. One type
 * read and one [getChildren] query, with its cost and its snapshot.
 *
 * @throws IllegalArgumentException if [of] carries another type.
 */
public fun <N : AbcNode, E : AbcEdge, T : IEntity.Type> AbcMultipleGraph<N, E>.getTypedChildren(
    of: AbcNode,
    ofType: IEntity.Type,
    nodeTypeName: (AbcNode) -> String?,
    edgeType: T,
    edgeTypeProperty: KMutableProperty1<E, T>,
): Sequence<N> {
    requireNodeType(of, ofType, nodeTypeName)
    return getChildren(of.id) { edgeTypeProperty.get(it) == edgeType }
}

/**
 * Returns the destination Nodes of the Edges that [select] returns for [of] under [label], in the order of that
 * selection and without repeats. [of] carries [ofType] (checked first). One type read and one call of [select]; each
 * destination is read once by its ID and takes the cost of [getNode].
 *
 * @param select The selection of the outgoing Edges of a Node ID under a [Label].
 * @throws IllegalArgumentException if [of] carries another type.
 * @throws IllegalStateException "Dangling edge to <id>" if a selected Edge has no destination Node.
 */
public fun <N : AbcNode, E : AbcEdge> AbcMultipleGraph<N, E>.getSelectedTargets(
    of: AbcNode,
    ofType: IEntity.Type,
    nodeTypeName: (AbcNode) -> String?,
    label: Label,
    select: (NodeID, Label) -> Iterable<E>,
): Set<N> {
    requireNodeType(of, ofType, nodeTypeName)
    return select(of.id, label)
        .mapTo(LinkedHashSet()) { checkNotNull(getNode(it.dstNid)) { "Dangling edge to ${it.dstNid}" } }
}

/**
 * Returns the source Nodes of the incoming Edges of [of] whose edge type is [edgeType]. [of] carries [ofType] (checked
 * first). Under [Label.SUPREMUM] every such Edge counts; under another [label] an Edge counts when [select], called
 * for its source Node under [label], returns that Edge, compared by storage ID. The incoming Edges and every call of
 * [select] share one critical section of [storage], so the answer is one snapshot. One type read, one incoming query
 * and, for another label, one call of [select] per incoming Edge of that type.
 *
 * @param select The selection of the outgoing Edges of a Node ID under a [Label].
 * @throws IllegalArgumentException if [of] carries another type.
 */
public fun <N : AbcNode, E : AbcEdge, T : IEntity.Type> AbcMultipleGraph<N, E>.getSelectedSources(
    of: AbcNode,
    ofType: IEntity.Type,
    nodeTypeName: (AbcNode) -> String?,
    edgeType: T,
    edgeTypeProperty: KMutableProperty1<E, T>,
    label: Label,
    select: (NodeID, Label) -> Iterable<E>,
): Sequence<N> {
    requireNodeType(of, ofType, nodeTypeName)
    val sources = storage.criticalSection {
        val incoming = getIncomingEdges(of.id).filter { edgeTypeProperty.get(it) == edgeType }.toList()
        val selected = if (label == Label.SUPREMUM) {
            incoming
        } else {
            incoming.filter { edge -> select(edge.srcNid, label).any { it.storageId == edge.storageId } }
        }
        selected.mapNotNull { getNode(it.srcNid) }
    }
    return sources.asSequence()
}
