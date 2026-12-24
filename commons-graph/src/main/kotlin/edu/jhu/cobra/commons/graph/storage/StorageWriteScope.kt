package edu.jhu.cobra.commons.graph.storage

import edu.jhu.cobra.commons.graph.GraphWrite
import edu.jhu.cobra.commons.value.IValue

// Design: docs/design-storage-capabilities.md#write-scope

/** Write operations valid on the entering thread during one [GraphWriter.write] callback. */
public class StorageWriteScope internal constructor(
    private val storage: LayeredStorage,
    private val lifetime: StorageScope,
    private val typed: LayeredStorageImpl? = null,
) {
    /** Checks buffered node content against this schema before the caller publishes a logical effect. */
    public fun validateNodeContents(properties: Map<String, PropertyValue?>): Unit = access {
        registered().validateContents(properties, null)
    }

    /** Checks buffered edge content and cell coordinates before the caller publishes a logical effect. */
    public fun validateEdgeContents(tag: String, properties: Map<String, PropertyValue?>): Unit = access {
        registered().validateContents(properties, tag)
    }

    /** Validates and captures legacy node updates for a caller-owned buffer, without publishing them. */
    public fun captureNodeContents(properties: Map<String, IValue?>): Map<String, PropertyValue?> = access {
        registered().captureContents(properties, null)
    }

    /** Validates and captures legacy edge updates for a caller-owned buffer, without publishing them. */
    public fun captureEdgeContents(tag: String, properties: Map<String, IValue?>): Map<String, PropertyValue?> = access {
        registered().captureContents(properties, tag)
    }

    /** Validates and admits captured node content without recapturing registered payloads. */
    context(scope: GraphWrite<*>)
    public fun setNodeContents(id: Int, properties: Map<String, PropertyValue?>): Unit {
        scope.checkWrite()
        access {
            registered().setNodeContents(id, properties)
        }
    }

    /** Publishes complete captured field/cell/membership updates under one guard. */
    context(scope: GraphWrite<*>)
    public fun setEdgeContents(id: Int, properties: Map<String, PropertyValue?>): Unit {
        scope.checkWrite()
        access {
            registered().setEdgeContents(id, properties)
        }
    }

    /** Captures a complete node field once; null deletes the field. */
    context(scope: GraphWrite<*>)
    public fun <T : Any> setNodeProperty(id: Int, key: PropertyKey<T>, value: T?): Unit {
        scope.checkWrite()
        access {
            registered().setNodeField(id, key, value)
        }
    }

    /** Captures a complete edge field once; null deletes the field. */
    context(scope: GraphWrite<*>)
    public fun <T : Any> setEdgeProperty(id: Int, key: PropertyKey<T>, value: T?): Unit {
        scope.checkWrite()
        access {
            registered().setEdgeField(id, key, value)
        }
    }

    /** Publishes one captured cell and its family membership under the current write guard. */
    context(scope: GraphWrite<*>)
    public fun <T : Any> setEdgeCell(
        id: Int,
        key: IndexedPropertyKey<T>,
        first: String,
        second: String,
        value: T?,
    ): Unit {
        scope.checkWrite()
        access { registered().setEdgeCell(id, key, first to second, value) }
    }

    private fun registered(): LayeredStorageImpl = checkNotNull(typed) { "Storage has no registered field capability" }

    /** Creates a node with captured property content and returns its stable storage ID. */
    public fun addNode(properties: Map<String, IValue> = emptyMap()): Int = access { storage.addNode(properties) }

    /** Creates an edge between existing endpoints, preserving its complete opaque tag. */
    public fun addEdge(src: Int, dst: Int, tag: String, properties: Map<String, IValue> = emptyMap()): Int =
        access { storage.addEdge(src, dst, tag, properties) }

    /** Applies captured updates; null deletes a property, unlike stored NullVal. */
    context(scope: GraphWrite<*>)
    public fun setNodeProperties(id: Int, properties: Map<String, IValue?>): Unit {
        scope.checkWrite()
        access { storage.setNodeProperties(id, properties) }
    }

    /** Applies captured edge updates under the current property-family rules. */
    context(scope: GraphWrite<*>)
    public fun setEdgeProperties(id: Int, properties: Map<String, IValue?>): Unit {
        scope.checkWrite()
        access { storage.setEdgeProperties(id, properties) }
    }

    /** Deletes an existing active node and its incident edges; frozen nodes retain their error. */
    context(scope: GraphWrite<*>)
    public fun deleteNode(id: Int): Unit {
        scope.checkWrite()
        access { storage.deleteNode(id) }
    }

    /** Deletes an existing edge, including supported frozen-edge deletion. */
    context(scope: GraphWrite<*>)
    public fun deleteEdge(id: Int): Unit {
        scope.checkWrite()
        access { storage.deleteEdge(id) }
    }

    /** Captures metadata content; null deletes the name. */
    public fun setMeta(name: String, value: IValue?): Unit = access { storage.setMeta(name, value) }

    /** Binds one storage-owned family declaration, rejecting a conflicting declaration. */
    public fun bindPropertyFamilies(families: EdgePropertyFamilies): Unit = access { storage.bindPropertyFamilies(families) }

    private fun <R> access(action: () -> R): R {
        lifetime.checkActive()
        return action()
    }
}
