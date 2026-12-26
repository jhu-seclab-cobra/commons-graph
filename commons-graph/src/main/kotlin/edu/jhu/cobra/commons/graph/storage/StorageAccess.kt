package edu.jhu.cobra.commons.graph.storage

import edu.jhu.cobra.commons.graph.EntityNotExistException
import edu.jhu.cobra.commons.graph.GraphWrite
import edu.jhu.cobra.commons.value.IValue
import java.util.concurrent.locks.Lock

// Design: docs/design-storage-capabilities.md#storageaccess

/** Supplies a read capability whose borrowed scope expires when [read] returns or throws. */
public interface GraphReader {
    /** Calls [action] under one storage guard; mutation on this thread is rejected until exit. */
    public fun <R> read(action: (StorageReadScope) -> R): R
}

/** Supplies compound writes and physical-layer lifecycle, independently of the read capability. */
public interface GraphWriter {
    /** Calls [action] under one guard; excludes other threads without promising callback rollback. */
    context(scope: GraphWrite<*>)
    public fun <R> write(action: (StorageWriteScope) -> R): R

    /** Merges visible content into the Frozen layer. */
    public fun freeze()

    /** Drops the Active layer's changes. */
    context(scope: GraphWrite<*>)
    public fun clearActiveLayer()

    /** Removes data and ends the current stored entity lifetime. */
    public fun clear()
}

/**
 * Owns read/write capabilities and fixed compatibility snapshots over one existing layered implementation.
 *
 * The caller transfers exclusive ownership of [storage] and closes this owner after releasing its graphs.
 * @throws IllegalArgumentException If the supplied storage has no compound guard.
 */
@Suppress("TooManyFunctions") // One storage owner enforces the same guard for the complete LayeredStorage contract.
public class StorageAccess(
    private val storage: LayeredStorage,
) : LayeredContentStorage, ContentAccess {
    override val origin: StorageOrigin = storage.origin

    private val guard = StorageAccessGuard(requireNotNull(storage.criticalSectionLock) { "Storage requires a guard" })
    private val typed = (storage as? LayeredStorageImpl)?.takeIf { it.hasRegisteredSchema }

    /** The same storage through the combined [LayeredStorage] interface. */
    public val compatibility: LayeredStorage get() = this

    /** Read-only access whose borrowed results remain confined to a callback. */
    public val reader: GraphReader = object : GraphReader {
        override fun <R> read(action: (StorageReadScope) -> R): R = guard.readScoped {
            val lifetime = StorageScope(guard)
            try {
                action(StorageReadScope(storage, lifetime, typed))
            } finally {
                lifetime.expire()
            }
        }
    }

    // A fixed result borrows nothing. Use the same registered selections as a scoped reader.
    private fun registered(): LayeredStorageImpl = checkNotNull(typed) { "Storage has no registered field capability" }

    /** Returns the admitted node field, or null if the field is absent. */
    override fun getNodeContent(
        id: Int,
        name: String,
    ): PropertyValue? = guard.read { registered().nodeContent(id, name) }

    /** Ordinary rows use the same fixed map order for admitted fields and their value snapshots. */
    override fun getNodeContents(id: Int): ContentMap = guard.read { registered().ordinaryNodeRow(id) }

    private fun LayeredStorageImpl.ordinaryNodeRow(id: Int): ContentMap = java.util.Map.copyOf(nodeContents(id))

    private fun LayeredStorageImpl.ordinaryEdgeRow(id: Int): ContentMap =
        java.util.Map.copyOf(edgeContents(id, StorageLayer.VISIBLE) ?: throw EntityNotExistException(id))

    /** Returns the admitted field in the selected edge image, or null if absent. */
    override fun getEdgeContent(
        id: Int,
        name: String,
        layer: StorageLayer,
    ): PropertyValue? = guard.read { registered().edgeContent(id, name, layer) }

    /** Returns a fixed row of admitted edge fields, or null if the selected layer has no row. */
    override fun getEdgeContents(
        id: Int,
        layer: StorageLayer,
    ): Map<String, PropertyValue>? = guard.read { registered().edgeContents(id, layer) }

    override val interpretation: InterpretationStorage? get() = null
    override val registered: ContentAccess get() = this

    override fun getEdgeContents(id: Int): ContentMap = guard.read { registered().ordinaryEdgeRow(id) }

    override fun captureNode(properties: Map<String, IValue?>): ContentUpdates =
        guard.write { registered().captureContents(properties, null) }

    override fun captureEdge(tag: String, properties: Map<String, IValue?>): ContentUpdates =
        guard.write { registered().captureContents(properties, tag) }

    override fun validateNode(properties: ContentUpdates): Unit =
        guard.write { registered().validateContents(properties, null) }

    override fun validateEdge(tag: String, properties: ContentUpdates): Unit =
        guard.write { registered().validateContents(properties, tag) }

    context(scope: GraphWrite<*>)
    override fun setNodeContents(id: Int, properties: ContentUpdates): Unit {
        scope.checkWrite()
        guard.write { registered().setNodeContents(id, properties) }
    }

    context(scope: GraphWrite<*>)
    override fun setEdgeContents(id: Int, properties: ContentUpdates): Unit {
        scope.checkWrite()
        guard.write { registered().setEdgeContents(id, properties) }
    }

    context(scope: GraphWrite<*>)
    internal fun addCapturedNode(properties: ContentMap): Int {
        scope.checkWrite()
        return writer.write { write ->
            if (properties.isEmpty()) return@write write.addNode()
            write.validateNodeContents(properties)
            val id = write.addNode()
            write.setNodeContents(id, properties)
            id
        }
    }

    context(scope: GraphWrite<*>)
    internal fun addCapturedEdge(
        src: Int,
        dst: Int,
        tag: String,
        properties: ContentMap,
    ): Int {
        scope.checkWrite()
        return writer.write { write ->
            if (properties.isEmpty()) return@write write.addEdge(src, dst, tag)
            write.validateEdgeContents(tag, properties)
            val id = write.addEdge(src, dst, tag)
            write.setEdgeContents(id, properties)
            id
        }
    }

    /** Write-only access with compound exclusion and physical-layer lifecycle. */
    public val writer: GraphWriter = object : GraphWriter {
        context(scope: GraphWrite<*>)
        override fun <R> write(action: (StorageWriteScope) -> R): R {
            scope.checkWrite()
            return guard.write {
                val lifetime = StorageScope(guard)
                try {
                    action(StorageWriteScope(this@StorageAccess, lifetime, typed))
                } finally {
                    lifetime.expire()
                }
            }
        }

        override fun freeze(): Unit = this@StorageAccess.freeze()

        context(scope: GraphWrite<*>)
        override fun clearActiveLayer(): Unit {
            scope.checkWrite()
            this@StorageAccess.clearActiveLayer()
        }

        override fun clear(): Unit = this@StorageAccess.clear()
    }

    override val criticalSectionLock: Lock get() = guard.mutationLock
    override val nodeIDs: Set<Int> get() = guard.read { storage.nodeIDs.toSet() }
    override val edgeIDs: Set<Int> get() = guard.read { storage.edgeIDs.toSet() }
    override val metaNames: Set<String> get() = guard.read { storage.metaNames.toSet() }
    override val tagGroup: (String) -> String get() = guard.read { storage.tagGroup }
    override val propertyFamilies: EdgePropertyFamilies? get() = guard.read { storage.propertyFamilies }
    override val adjacencyProjection: AdjacencyProjection? get() = guard.read { storage.adjacencyProjection }
    override val attachmentProjection: AdjacencyProjection? get() = guard.read { storage.attachmentProjection }
    override val layerCount: Int get() = guard.read { storage.layerCount }

    override fun containsNode(id: Int): Boolean = guard.read { storage.containsNode(id) }

    override fun containsEdge(id: Int): Boolean = guard.read { storage.containsEdge(id) }

    override fun getNodeProperties(id: Int): Map<String, IValue> =
        guard.read {
            if (typed == null) {
                capture(storage.getNodeProperties(id))
            } else {
                typed.ordinaryNodeRow(id).mapValues { (_, field) -> field.snapshot() }
            }
        }

    override fun getNodeProperty(
        id: Int,
        name: String,
    ): IValue? =
        guard.read {
            if (typed == null) {
                storage.getNodeProperty(id, name)?.deepCopy()
            } else {
                typed.nodeContent(id, name)?.snapshot()
            }
        }

    override fun hasNodeProperty(
        id: Int,
        name: String,
    ): Boolean =
        guard.read {
            if (typed == null) storage.hasNodeProperty(id, name) else typed.nodeContent(id, name) != null
        }

    override fun getEdgeStructure(id: Int): IStorage.EdgeStructure = guard.read { storage.getEdgeStructure(id) }

    override fun getEdgeProperties(id: Int): Map<String, IValue> =
        guard.read {
            if (typed == null) {
                capture(storage.getEdgeProperties(id))
            } else {
                typed.ordinaryEdgeRow(id).mapValues { (_, field) -> field.snapshot() }
            }
        }

    override fun getEdgeProperties(
        id: Int,
        layer: StorageLayer,
    ): Map<String, IValue>? =
        guard.read {
            if (typed == null) {
                storage.getEdgeProperties(id, layer)?.let(::capture)
            } else {
                typed.edgeContents(id, layer)?.mapValues { (_, field) -> field.snapshot() }
            }
        }

    override fun getEdgeProperty(
        id: Int,
        name: String,
    ): IValue? =
        guard.read {
            if (typed == null) {
                storage.getEdgeProperty(id, name)?.deepCopy()
            } else {
                typed.visibleContent(id, name)?.snapshot()
            }
        }

    override fun hasEdgeProperty(
        id: Int,
        name: String,
    ): Boolean =
        guard.read {
            if (typed == null) storage.hasEdgeProperty(id, name) else typed.visibleContent(id, name) != null
        }

    private fun LayeredStorageImpl.visibleContent(
        id: Int,
        name: String,
    ): PropertyValue? {
        if (!containsEdge(id)) throw EntityNotExistException(id)
        return edgeContent(id, name, StorageLayer.VISIBLE)
    }

    override fun getEdgeProperty(
        id: Int,
        name: String,
        layer: StorageLayer,
    ): IValue? =
        guard.read {
            if (typed == null) {
                storage.getEdgeProperty(id, name, layer)?.deepCopy()
            } else {
                typed.edgeContent(id, name, layer)?.snapshot()
            }
        }

    override fun hasActiveEdgeProperty(
        id: Int,
        name: String,
    ): Boolean = guard.read { storage.hasActiveEdgeProperty(id, name) }

    override fun getMeta(name: String): IValue? = guard.read { storage.getMeta(name)?.deepCopy() }

    internal fun visitGroup(id: Int, group: String, direction: EdgeDirection, visit: (Int) -> Boolean): Boolean =
        guard.read { storage.visitGroup(id, group, direction, visit) }

    override fun getIncomingEdges(id: Int): Set<Int> = guard.read { storage.getIncomingEdges(id) }

    override fun getOutgoingEdges(id: Int): Set<Int> = guard.read { storage.getOutgoingEdges(id) }

    override fun getIncomingEdges(
        id: Int,
        group: String,
    ): Set<Int> = guard.read { storage.getIncomingEdges(id, group) }

    override fun getOutgoingEdges(
        id: Int,
        group: String,
    ): Set<Int> = guard.read { storage.getOutgoingEdges(id, group) }

    override fun getIncomingEdges(
        id: Int,
        groups: Set<String>,
    ): Set<Int> = guard.read { storage.getIncomingEdges(id, groups) }

    override fun getOutgoingEdges(
        id: Int,
        groups: Set<String>,
    ): Set<Int> = guard.read { storage.getOutgoingEdges(id, groups) }

    override fun getEdges(
        src: Int,
        dst: Int,
        tag: String?,
    ): Set<Int> = guard.read { storage.getEdges(src, dst, tag) }

    override fun findEdge(
        src: Int,
        dst: Int,
    ): Int? = guard.read { storage.findEdge(src, dst) }

    override fun findEdge(
        src: Int,
        dst: Int,
        tag: String,
    ): Int? = guard.read { storage.findEdge(src, dst, tag) }

    override fun getExactOutgoingEdges(
        source: Int,
        kind: IValue,
        key: IValue,
    ): Set<Int> = guard.read { storage.getExactOutgoingEdges(source, kind, key) }

    override fun getExactOutgoingEdges(
        source: Int,
        kinds: Set<IValue>,
        key: IValue,
    ): Set<Int> = guard.read { storage.getExactOutgoingEdges(source, kinds, key) }

    override fun addNode(properties: Map<String, IValue>): Int = guard.write { storage.addNode(capture(properties)) }

    override fun addEdge(
        src: Int,
        dst: Int,
        tag: String,
        properties: Map<String, IValue>,
    ): Int = guard.write { storage.addEdge(src, dst, tag, capture(properties)) }

    context(scope: GraphWrite<*>)
    override fun setNodeProperties(
        id: Int,
        properties: Map<String, IValue?>,
    ): Unit {
        scope.checkWrite()
        guard.write { storage.setNodeProperties(id, captureUpdates(properties)) }
    }

    context(scope: GraphWrite<*>)
    override fun setEdgeProperties(
        id: Int,
        properties: Map<String, IValue?>,
    ): Unit {
        scope.checkWrite()
        guard.write { storage.setEdgeProperties(id, captureUpdates(properties)) }
    }

    context(scope: GraphWrite<*>)
    override fun deleteNode(id: Int): Unit {
        scope.checkWrite()
        guard.write { storage.deleteNode(id) }
    }

    context(scope: GraphWrite<*>)
    override fun deleteEdge(id: Int): Unit {
        scope.checkWrite()
        guard.write { storage.deleteEdge(id) }
    }

    override fun setMeta(
        name: String,
        value: IValue?,
    ): Unit = guard.write { storage.setMeta(name, value?.deepCopy()) }

    override fun bindPropertyFamilies(families: EdgePropertyFamilies): Unit = guard.write { storage.bindPropertyFamilies(families) }

    override fun addRevertListener(listener: RevertListener): Unit = guard.write { storage.addRevertListener(listener) }

    override fun attachExact(
        source: Int,
        target: Int,
        properties: Map<String, IValue>,
    ): Int = guard.write { storage.attachExact(source, target, capture(properties)) }

    override fun freeze(): Unit = guard.write { storage.freeze() }

    context(scope: GraphWrite<*>)
    override fun clearActiveLayer(): Unit {
        scope.checkWrite()
        guard.write { storage.clearActiveLayer() }
    }

    override fun clear(): Unit = guard.write { storage.clear() }

    override fun flush(): Unit = guard.write { storage.flush() }

    override fun transferTo(target: IStorage): Map<Int, Int> {
        require(target !== this && target !== storage) { "Cannot transfer a storage into itself" }
        return guard.read { storage.transferTo(StorageTransfer(target)) }
    }

    /** Clears and closes the owned storage once; every capability is invalid after this call. */
    override fun close(): Unit = guard.close(storage::close)
}

// Complete capture precedes publication of a multi-property update.
private fun captureUpdates(properties: Map<String, IValue?>): Map<String, IValue?> =
    properties.mapValues { (_, value) -> value?.deepCopy() }
