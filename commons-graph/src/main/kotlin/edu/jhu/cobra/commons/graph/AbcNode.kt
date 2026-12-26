package edu.jhu.cobra.commons.graph

import edu.jhu.cobra.commons.graph.AbcMultipleGraph.Companion.RESERVED_NODE_PROPS
import edu.jhu.cobra.commons.graph.storage.ContentStorage
import edu.jhu.cobra.commons.graph.storage.IStorage
import edu.jhu.cobra.commons.graph.storage.StorageDelegate
import edu.jhu.cobra.commons.value.IValue

// Design: docs/design-entity.md#abcnode

/**
 * User-provided node identifier.
 */
public typealias NodeID = String

/**
 * Abstract base class for graph nodes with storage-backed properties.
 *
 * The [id] is the user-provided [NodeID]. The names in [AbcMultipleGraph.RESERVED_NODE_PROPS] are hidden from
 * [get], [contains] and [asMap] and rejected by [set] and [update]. A subclass has a no-arg constructor: the graph
 * layer binds storage and identity after creating it.
 *
 * @see AbcEntity
 * @see IEntity
 */
public abstract class AbcNode : AbcEntity(), ReadableNode {
    /**
     * Represents the type information for a node.
     */
    public interface Type : IEntity.Type

    /** Backing storage, injected by the graph layer via [bind]. */
    protected lateinit var storage: IStorage
        private set

    /** The storage-internal Int ID, injected by the graph layer via [bind]. */
    override var storageId: Int = -1
        internal set

    /** The user-provided node ID, injected by the graph layer via [bind]. */
    public lateinit var nodeId: NodeID
        internal set

    /** Binds storage and identity; only the graph layer calls it, right after construction. */
    internal fun bind(
        storage: IStorage,
        storageId: Int,
        nodeId: NodeID,
    ) {
        this.storage = storage
        this.storageId = storageId
        this.nodeId = nodeId
    }

    override val id: NodeID
        get() = nodeId

    abstract override val type: Type

    /**
     * Checks whether the storage or its decorated content view owns this node's row.
     *
     * @param target The storage to compare.
     * @return True if storage matches, false otherwise.
     */
    public fun doUseStorage(target: IStorage): Boolean {
        if (target === storage) return true
        val bound = storage.resolveRowOwner()
        val other = target.resolveRowOwner()
        if (bound === other) return true
        if (bound !is ContentStorage || other !is ContentStorage) return false
        return (bound.interpretation ?: bound.registered) === (other.interpretation ?: other.registered)
    }

    private fun IStorage.resolveRowOwner(): IStorage {
        var current = this
        while (current is StorageDelegate) {
            // Logical rows belong to the interpretation, even when its base is shared.
            (current as? ContentStorage)?.interpretation?.let { return it }
            current = current.delegate
        }
        return current
    }

    override fun get(name: String): IValue? {
        if (name in RESERVED_NODE_PROPS) return null
        return storage.getNodeProperty(storageId, name)
    }

    context(scope: GraphWrite<*>)
    override fun set(
        name: String,
        value: IValue?,
    ) {
        scope.checkWrite()
        require(name !in RESERVED_NODE_PROPS) { "Cannot set reserved property: $name" }
        storage.setNodeProperties(storageId, mapOf(name to value))
    }

    override fun contains(name: String): Boolean {
        if (name in RESERVED_NODE_PROPS) return false
        return storage.hasNodeProperty(storageId, name)
    }

    override fun asMap(): Map<String, IValue> = storage.getNodeProperties(storageId) - RESERVED_NODE_PROPS

    context(scope: GraphWrite<*>)
    override fun update(props: Map<String, IValue?>) {
        scope.checkWrite()
        val reserved = props.keys.intersect(RESERVED_NODE_PROPS)
        require(reserved.isEmpty()) { "Cannot set reserved property: ${reserved.joinToString()}" }
        storage.setNodeProperties(storageId, props)
    }

    override fun toString(): String = "{id=$id, type=${this.type}}"

    override fun hashCode(): Int = id.hashCode()

    override fun equals(other: Any?): Boolean = if (other is AbcNode) this.id == other.id else super.equals(other)
}
