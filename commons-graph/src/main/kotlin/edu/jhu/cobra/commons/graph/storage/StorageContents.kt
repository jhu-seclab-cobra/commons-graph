package edu.jhu.cobra.commons.graph.storage

import edu.jhu.cobra.commons.graph.EntityNotExistException
import edu.jhu.cobra.commons.graph.GraphWrite
import edu.jhu.cobra.commons.value.IValue

// Design: docs/design-storage-fields.md#function-specifications

/** Graph storage with registered property access and the buffer owner, when interpreting a run. */
public interface ContentStorage : IStorage {
    public val registered: ContentAccess
    public val interpretation: InterpretationStorage?
}

/** A content store that can notify the interpretation view of reversions. */
public interface RevertibleContentStorage :
    ContentStorage,
    IRevertibleStorage

/** Registered storage whose owner can freeze, clear and close the storage layers. */
public interface LayeredContentStorage :
    RevertibleContentStorage,
    LayeredStorage

/** Fixed admitted rows and individual fields. A missing physical layer returns null. */
public interface ContentReads {
    public fun getNodeContents(id: Int): ContentMap

    public fun getNodeContent(
        id: Int,
        name: String,
    ): PropertyValue?

    public fun getEdgeContents(id: Int): ContentMap

    public fun getEdgeContents(
        id: Int,
        layer: StorageLayer,
    ): ContentMap?

    public fun getEdgeContent(
        id: Int,
        name: String,
        layer: StorageLayer = StorageLayer.VISIBLE,
    ): PropertyValue?
}

/** Captures and validates property updates against the schema before mutation. */
public interface ContentAccess : ContentReads {
    public fun captureNode(properties: Map<String, IValue?>): ContentUpdates
    public fun captureEdge(tag: String, properties: Map<String, IValue?>): ContentUpdates
    public fun validateNode(properties: ContentUpdates)
    public fun validateEdge(tag: String, properties: ContentUpdates)
    context(scope: GraphWrite<*>)
    public fun setNodeContents(id: Int, properties: ContentUpdates)
    context(scope: GraphWrite<*>)
    public fun setEdgeContents(id: Int, properties: ContentUpdates)
}

public fun ContentStorage.nodeContents(id: Int): ContentMap = registered.getNodeContents(id)

internal fun ContentStorage.nodeContent(
    id: Int,
    name: String,
): PropertyValue? = registered.getNodeContent(id, name)

public fun ContentStorage.edgeContents(id: Int): ContentMap = registered.getEdgeContents(id)

internal fun ContentStorage.edgeContent(
    id: Int,
    name: String,
): PropertyValue? {
    if (!containsEdge(id)) throw EntityNotExistException(id)
    return registered.getEdgeContent(id, name)
}

/**
 * A reader of the properties of edge [id] for a run of reads that no write separates. An [InterpretationStorage]
 * resolves the edge once for the run ([InterpretationStorage.edgeProperties]); any other storage reads each name
 * through [IStorage.getEdgeProperty]. Each read returns what [IStorage.getEdgeProperty] returns for the name.
 */
internal fun ContentStorage.edgePropertyRun(id: Int): (String) -> IValue? {
    if (this is InterpretationStorage) return edgeProperties(id)
    return { name -> getEdgeProperty(id, name) }
}

context(scope: GraphWrite<*>)
internal fun ContentStorage.setNodeContents(
    id: Int,
    properties: ContentUpdates,
) {
    scope.checkWrite()
    registered.setNodeContents(id, properties)
}

context(scope: GraphWrite<*>)
internal fun ContentStorage.setEdgeContents(
    id: Int,
    properties: ContentUpdates,
) {
    scope.checkWrite()
    registered.setEdgeContents(id, properties)
}

context(scope: GraphWrite<*>)
internal fun ContentStorage.addNodeContents(properties: ContentMap): Int {
    scope.checkWrite()
    if (this is StorageAccess) return addCapturedNode(properties)
    val access = registered
    access.validateNode(properties)
    return addNode().also { id -> access.setNodeContents(id, properties) }
}

context(scope: GraphWrite<*>)
internal fun ContentStorage.addEdgeContents(
    src: Int,
    dst: Int,
    tag: String,
    properties: ContentMap,
): Int {
    scope.checkWrite()
    if (this is StorageAccess) return addCapturedEdge(src, dst, tag, properties)
    val access = registered
    access.validateEdge(tag, properties)
    return addEdge(src, dst, tag).also { id -> access.setEdgeContents(id, properties) }
}
