package edu.jhu.cobra.commons.graph

import edu.jhu.cobra.commons.graph.storage.StorageOrigin
import edu.jhu.cobra.commons.value.IValue

// Design: docs/design-graph.md#igraph

/**
 * Core directed graph interface.
 *
 * Edges are identified by their `(src, dst, tag)` triple.
 * Label-aware operations (visibility filtering, label assignment) are provided
 * by [PosetTrait][edu.jhu.cobra.commons.graph.poset.PosetTrait].
 *
 * @param N The node type.
 * @param E The edge type.
 */
@Suppress("TooManyFunctions")
public interface IGraph<N : AbcNode, E : AbcEdge> {
    public val nodeIDs: Set<NodeID>

    // region Node CRUD

    public fun addNode(withID: NodeID): N

    /**
     * Registers the existing row of [from] and marks ownership without reading or setting its type.
     *
     * @throws IllegalArgumentException for a foreign origin, wrong registered row or wrong stored ID.
     * @throws EntityNotExistException if the requested row is absent on first claim.
     */
    context(scope: GraphWrite<*>)
    public fun claimNode(from: NodeIdentity): N

    public fun getNode(whoseID: NodeID): N?

    /**
     * Reads the existing row of [from] without claiming it or changing graph membership.
     *
     * @throws IllegalArgumentException for a foreign origin, wrong registered row, missing row or wrong stored ID.
     */
    public fun readNode(from: NodeIdentity): N

    /** The ID registered for this logical row in this graph, without reading node content. */
    public fun resolveNodeId(storageId: Int): NodeID?

    public fun containNode(whoseID: NodeID): Boolean

    context(scope: GraphWrite<*>)
    public fun delNode(whoseID: NodeID)

    public fun getAllNodes(doSatisfy: (N) -> Boolean = { true }): Sequence<N>

    // endregion

    // region Edge CRUD

    public fun addEdge(
        src: NodeID,
        dst: NodeID,
        tag: String,
    ): E

    public fun getEdge(
        src: NodeID,
        dst: NodeID,
        tag: String,
    ): E?

    public fun containEdge(
        src: NodeID,
        dst: NodeID,
        tag: String,
    ): Boolean

    context(scope: GraphWrite<*>)
    public fun delEdge(
        src: NodeID,
        dst: NodeID,
        tag: String,
    )

    public fun getAllEdges(doSatisfy: (E) -> Boolean = { true }): Sequence<E>

    // endregion

    // region Graph structure queries

    public fun getIncomingEdges(of: NodeID): Sequence<E>

    /** Outgoing edges selected by any of the fixed tag groups, in full-adjacency order. */
    public fun getOutgoingEdges(of: NodeID, groups: Set<String>): Sequence<E>

    /** Incoming edges selected by any of the fixed tag groups, in full-adjacency order. */
    public fun getIncomingEdges(of: NodeID, groups: Set<String>): Sequence<E>

    /** Outgoing edges of a tag group, in full-adjacency order with the full query's graph endpoint isolation. */
    public fun getOutgoingEdges(of: NodeID, group: String): Sequence<E>

    /** Incoming edges of a tag group, with the same graph endpoint isolation as the full query. */
    public fun getIncomingEdges(of: NodeID, group: String): Sequence<E>

    public fun getOutgoingEdges(of: NodeID): Sequence<E>

    public fun getChildren(
        of: NodeID,
        edgeCond: (E) -> Boolean = { true },
    ): Sequence<N>

    public fun getParents(
        of: NodeID,
        edgeCond: (E) -> Boolean = { true },
    ): Sequence<N>

    public fun getDescendants(
        of: NodeID,
        edgeCond: (E) -> Boolean = { true },
    ): Sequence<N>

    public fun getAncestors(
        of: NodeID,
        edgeCond: (E) -> Boolean = { true },
    ): Sequence<N>

    // endregion
}

/** A stored node's identity. Copy all three fields from the same node to retain its logical row. */
public interface NodeIdentity {
    /** The application identifier stored at [storageId]. */
    public val id: NodeID

    /** The logical row number within [origin]. */
    public val storageId: Int

    /** The origin of the storage or interpretation view that supplied this row. */
    public val origin: StorageOrigin
}

/** Fixed node content as data; setters and the backing storage belong to the owner. */
public interface ReadableNode : NodeIdentity {
    public val type: IEntity.Type
    public operator fun get(name: String): IValue?
    public operator fun contains(name: String): Boolean
    public fun asMap(): Map<String, IValue>
}
