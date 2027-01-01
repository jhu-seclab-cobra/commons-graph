package edu.jhu.cobra.commons.graph

import edu.jhu.cobra.commons.graph.AbcMultipleGraph.Companion.RESERVED_NODE_PROPS
import edu.jhu.cobra.commons.graph.storage.IStorage
import edu.jhu.cobra.commons.graph.storage.StorageOrigin
import edu.jhu.cobra.commons.graph.storage.isOutsideCriticalSection
import edu.jhu.cobra.commons.graph.storage.readPoint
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

    /** The logical row origin captured by [bind]. */
    final override lateinit var origin: StorageOrigin
        private set

    /** The storage-internal Int ID, injected by the graph layer via [bind]. */
    override var storageId: Int = -1
        internal set

    /** The user-provided node ID, injected by the graph layer via [bind]. */
    public lateinit var nodeId: NodeID
        internal set

    // The type the last read found, and how often the kept types had ended at that read. Both change only in a critical
    // section of the storage; a reader without the lock reads the type again after the count (`keptType`).
    @Volatile
    private var kept: KeptType<*>? = null

    @Volatile
    private var keptAt: Int = 0

    /** Binds storage and identity; only the graph layer calls it, right after construction. */
    internal fun bind(
        storage: IStorage,
        storageId: Int,
        nodeId: NodeID,
    ) {
        this.storage = storage
        this.origin = storage.origin
        this.storageId = storageId
        this.nodeId = nodeId
    }

    /** The constant of [property] this object keeps, or null when it keeps none that is still current. */
    internal fun keptType(property: TypeProperty<*, *>): IEntity.Type? {
        val current = kept ?: return null
        if (current.property !== property || keptAt != origin.keptTypes?.ended) return null
        return if (kept === current) current.type else null
    }

    /**
     * Reads the type stored at [key] and keeps the constant that [constantOf] finds for it.
     *
     * A read inside a critical section keeps nothing: a reader without the lock would get the type a section stored
     * before that section ends.
     */
    internal fun readType(
        key: String,
        constantOf: (IValue?) -> KeptType<*>?,
    ): IValue? {
        val types = origin.keptTypes
        if (types == null || kept === KeptType.NEVER || !storage.isOutsideCriticalSection()) return this[key]
        return storage.readPoint {
            types.watch(key)
            this[key].also { stored -> constantOf(stored)?.let { keep(it, types.ended) } }
        }
    }

    private fun keep(
        type: KeptType<*>,
        ended: Int,
    ) {
        if (kept === KeptType.NEVER) return
        kept = null
        keptAt = ended
        kept = type
    }

    /** Drops the kept type; the graph calls it when a revert notice names this node. */
    internal fun forgetType() {
        if (kept !== KeptType.NEVER) kept = null
    }

    /** Keeps no type from now on; the graph calls it for an object that it does not hold. */
    internal fun keepNoType() {
        kept = KeptType.NEVER
    }

    override val id: NodeID
        get() = nodeId

    abstract override val type: Type

    /** Returns whether [target] shares the logical rows of the storage bound to this node. */
    public fun doUseStorage(target: IStorage): Boolean = origin === target.origin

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
