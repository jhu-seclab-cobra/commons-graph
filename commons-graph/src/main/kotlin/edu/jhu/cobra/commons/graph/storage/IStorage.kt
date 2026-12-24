package edu.jhu.cobra.commons.graph.storage

import edu.jhu.cobra.commons.graph.EntityNotExistException
import edu.jhu.cobra.commons.graph.GraphWrite
import edu.jhu.cobra.commons.value.IValue
import java.io.Flushable
import java.util.concurrent.locks.Lock

// Design: docs/design-storage.md#istorage

/**
 * Core interface for graph storage with auto-generated Int IDs.
 *
 * Manages nodes and edges identified by auto-generated `Int` IDs. Callers
 * provide properties and structural info (src, dst, tag for edges); the
 * storage assigns monotonically increasing Int identifiers. This eliminates
 * String hashing overhead on all internal lookups and adjacency operations.
 *
 * @see NativeStorageImpl
 * @see NativeConcurStorageImpl
 */
@Suppress("TooManyFunctions")
public interface IStorage : Flushable {
    /** Binds a physical-layer schema; flat stores have no inherited family and need no binding. */
    public fun bindPropertyFamilies(families: EdgePropertyFamilies): Unit {}

    // ============================================================================
    // NODE OPERATIONS
    // ============================================================================

    /**
     * All node IDs currently in storage.
     *
     */
    public val nodeIDs: Set<Int>

    /**
     * Checks if a node exists.
     *
     * @param id The node ID.
     * @return True if the node exists.
     */
    public fun containsNode(id: Int): Boolean

    /**
     * Adds a node with the given properties.
     *
     * @param properties Initial property map.
     * @return The auto-generated node ID.
     */
    public fun addNode(properties: Map<String, IValue> = emptyMap()): Int

    /**
     * Returns all properties of a node.
     *
     * @param id The node ID.
     * @return Property map.
     * @throws EntityNotExistException If node does not exist.
     */
    public fun getNodeProperties(id: Int): Map<String, IValue>

    /**
     * Returns a single property value of a node.
     *
     * Default delegates to [getNodeProperties]; implementations may override
     * for O(1) direct access.
     *
     * @param id The node ID.
     * @param name The property name.
     * @return The property value, or null if absent.
     * @throws EntityNotExistException If node does not exist.
     */
    public fun getNodeProperty(
        id: Int,
        name: String,
    ): IValue? = getNodeProperties(id)[name]

    /** Whether the visible node holds [name], including a stored NullVal. */
    public fun hasNodeProperty(
        id: Int,
        name: String,
    ): Boolean = getNodeProperty(id, name) != null

    /**
     * Updates properties of a node. Null values delete the corresponding property.
     *
     * @param id The node ID.
     * @param properties Property updates.
     * @throws EntityNotExistException If node does not exist.
     */
    context(scope: GraphWrite<*>)
    public fun setNodeProperties(
        id: Int,
        properties: Map<String, IValue?>,
    )

    /**
     * Deletes a node and all its incident edges.
     *
     * @param id The node ID.
     * @throws EntityNotExistException If node does not exist.
     */
    context(scope: GraphWrite<*>)
    public fun deleteNode(id: Int)

    // ============================================================================
    // EDGE OPERATIONS
    // ============================================================================

    /**
     * All edge IDs currently in storage.
     *
     */
    public val edgeIDs: Set<Int>

    /**
     * Checks if an edge exists.
     *
     * @param id The edge ID.
     * @return True if the edge exists.
     */
    public fun containsEdge(id: Int): Boolean

    /**
     * Adds an edge between two existing nodes.
     *
     * @param src The source node ID.
     * @param dst The destination node ID.
     * @param tag The edge tag name.
     * @param properties Initial property map.
     * @return The auto-generated edge ID.
     * @throws EntityNotExistException If source or destination node does not exist.
     */
    public fun addEdge(
        src: Int,
        dst: Int,
        tag: String,
        properties: Map<String, IValue> = emptyMap(),
    ): Int

    /**
     * Structural info of an edge: source node, destination node, and tag.
     *
     * @property src The source node ID.
     * @property dst The destination node ID.
     * @property tag The edge tag name.
     */
    public data class EdgeStructure(
        val src: Int,
        val dst: Int,
        val tag: String,
    )

    /**
     * Returns the structural info (source, destination, tag) of an edge in a single lookup.
     *
     * @param id The edge ID.
     * @return The edge structure containing src, dst, and tag.
     * @throws EntityNotExistException If edge does not exist.
     */
    public fun getEdgeStructure(id: Int): EdgeStructure

    /**
     * Returns all properties of an edge.
     *
     * @param id The edge ID.
     * @return Property map.
     * @throws EntityNotExistException If edge does not exist.
     */
    public fun getEdgeProperties(id: Int): Map<String, IValue>

    /**
     * Returns a single property value of an edge.
     *
     * Default delegates to [getEdgeProperties]; implementations may override
     * for O(1) direct access.
     *
     * @param id The edge ID.
     * @param name The property name.
     * @return The property value, or null if absent.
     * @throws EntityNotExistException If edge does not exist.
     */
    public fun getEdgeProperty(
        id: Int,
        name: String,
    ): IValue? = getEdgeProperties(id)[name]

    /** Whether the visible edge holds [name], including a stored NullVal. */
    public fun hasEdgeProperty(
        id: Int,
        name: String,
    ): Boolean = getEdgeProperty(id, name) != null

    /**
     * Updates properties of an edge. Null values delete the corresponding property.
     *
     * @param id The edge ID.
     * @param properties Property updates.
     * @throws EntityNotExistException If edge does not exist.
     */
    context(scope: GraphWrite<*>)
    public fun setEdgeProperties(
        id: Int,
        properties: Map<String, IValue?>,
    )

    /**
     * Deletes an edge from storage.
     *
     * @param id The edge ID.
     * @throws EntityNotExistException If edge does not exist.
     */
    context(scope: GraphWrite<*>)
    public fun deleteEdge(id: Int)

    // ============================================================================
    // ADJACENCY QUERIES
    // ============================================================================

    /**
     * Returns all incoming edge IDs to a node.
     *
     * @param id The node ID.
     * @return Set of incoming edge IDs.
     * @throws EntityNotExistException If node does not exist.
     */
    public fun getIncomingEdges(id: Int): Set<Int>

    /**
     * Returns all outgoing edge IDs from a node.
     *
     * @param id The node ID.
     * @return Set of outgoing edge IDs.
     * @throws EntityNotExistException If node does not exist.
     */
    public fun getOutgoingEdges(id: Int): Set<Int>

    /** The fixed pure grouping of complete tags; the default keeps the complete tag. */
    public val tagGroup: (String) -> String get() = IDENTITY_TAG_GROUP

    /** A copy of incoming IDs whose immutable tag belongs to [group], in full-adjacency order. */
    public fun getIncomingEdges(id: Int, group: String): Set<Int> = criticalSection {
        getIncomingEdges(id).filterTo(LinkedHashSet()) { tagGroup(getEdgeStructure(it).tag) == group }
    }

    /** A copy of outgoing IDs whose immutable tag belongs to [group], in full-adjacency order. */
    public fun getOutgoingEdges(id: Int, group: String): Set<Int> = criticalSection {
        getOutgoingEdges(id).filterTo(LinkedHashSet()) { tagGroup(getEdgeStructure(it).tag) == group }
    }

    /** Copies incoming IDs selected by any group, in full-adjacency order. */
    public fun getIncomingEdges(id: Int, groups: Set<String>): Set<Int> = criticalSection {
        getIncomingEdges(id).filterTo(LinkedHashSet()) { tagGroup(getEdgeStructure(it).tag) in groups }
    }

    /** Copies outgoing IDs selected by any group, in full-adjacency order. */
    public fun getOutgoingEdges(id: Int, groups: Set<String>): Set<Int> = criticalSection {
        getOutgoingEdges(id).filterTo(LinkedHashSet()) { tagGroup(getEdgeStructure(it).tag) in groups }
    }

    /** Copies the matching pair's IDs in adjacency order; null [tag] selects every complete tag. */
    public fun getEdges(src: Int, dst: Int, tag: String? = null): Set<Int> = criticalSection {
        if (!containsNode(src) || !containsNode(dst)) emptySet() else getOutgoingEdges(src).filterTo(LinkedHashSet()) {
            val edge = getEdgeStructure(it)
            edge.dst == dst && (tag == null || edge.tag == tag)
        }
    }

    /** An edge between two endpoints, or null when absent. */
    public fun findEdge(src: Int, dst: Int): Int? = criticalSection {
        if (!containsNode(src) || !containsNode(dst)) null else getOutgoingEdges(src).firstOrNull {
            getEdgeStructure(it).dst == dst
        }
    }

    /** The first edge with the complete triple, or null when either endpoint or the edge is absent. */
    public fun findEdge(src: Int, dst: Int, tag: String): Int? = criticalSection {
        if (!containsNode(src) || !containsNode(dst)) null else getOutgoingEdges(src).firstOrNull {
            getEdgeStructure(it).let { edge -> edge.dst == dst && edge.tag == tag }
        }
    }

    // ============================================================================
    // METADATA OPERATIONS
    // ============================================================================

    /**
     * All metadata property names currently in storage.
     *
     */
    public val metaNames: Set<String>

    /**
     * Returns a metadata value by name.
     *
     * @param name The metadata property name.
     * @return The value, or null if not found.
     */
    public fun getMeta(name: String): IValue?

    /**
     * Sets a metadata value. Passing null deletes the property.
     *
     * @param name The metadata property name.
     * @param value The value, or null to delete.
     */
    public fun setMeta(
        name: String,
        value: IValue?,
    )

    // ============================================================================
    // LIFECYCLE
    // ============================================================================

    /**
     * Removes all nodes, edges, and metadata from storage.
     *
     */
    public fun clear()

    /**
     * Transfers all data (nodes, edges, metadata) into [target].
     *
     * Nodes are transferred before edges to satisfy existence constraints.
     * Returns the node ID mapping (source ID → target ID) for caller use.
     *
     * @param target The destination storage.
     * @return Node ID mapping from this storage's IDs to target storage's IDs.
     */
    public fun transferTo(target: IStorage): Map<Int, Int>

    /**
     * The lock [criticalSection] holds: the write lock of a thread-safe
     * implementation's own read-write lock, so a compound operation excludes
     * every other call on this storage. `null` for an implementation that is
     * not thread-safe; [criticalSection] then runs its action unguarded.
     */
    public val criticalSectionLock: Lock? get() = null
}

// Unconfigured storages preserve complete-tag equality.
internal val IDENTITY_TAG_GROUP: (String) -> String = { it }
