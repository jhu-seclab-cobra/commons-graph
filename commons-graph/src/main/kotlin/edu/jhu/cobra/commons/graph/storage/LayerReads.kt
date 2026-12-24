package edu.jhu.cobra.commons.graph.storage

import edu.jhu.cobra.commons.graph.AbcEdge
import edu.jhu.cobra.commons.graph.poset.Label
import edu.jhu.cobra.commons.value.IValue
import edu.jhu.cobra.commons.value.ListVal

// Design: docs/design-storage-families.md#layerededgereads

/** A storage view that reads one edge's row in one layer of the layered storage beneath it. */
public interface LayerReads : LayeredEdgeReads {
    /** The properties of edge [id] as [layer] holds them; null when [layer] holds no row of it. */
    public fun getEdgeProperties(id: Int, layer: StorageLayer): Map<String, IValue>?
}

/**
 * The properties of edge [id] as [layer] holds them; null when [layer] holds no row of it. A storage without layers
 * holds every edge in its active layer, and its frozen layer holds none.
 */
public fun IStorage.edgeRow(id: Int, layer: StorageLayer): Map<String, IValue>? =
    when (this) {
        is LayerReads -> getEdgeProperties(id, layer)
        else -> if (layer != StorageLayer.FROZEN && containsEdge(id)) getEdgeProperties(id) else null
    }

/** The property of an edge row that holds its labels. */
public const val LABELS_KEY: String = AbcEdge.LABELS_PROP

/** The labels an edge's [properties] hold. */
public fun labelsOf(properties: Map<String, IValue>): Set<Label> =
    (properties[LABELS_KEY] as? ListVal)?.let { AbcEdge.readLabels(it, LinkedHashSet()) }.orEmpty()

/** One edge property in the selected layer; a plain storage has no frozen values. */
public fun IStorage.edgeProperty(id: Int, name: String, layer: StorageLayer): IValue? =
    when (this) {
        is LayeredEdgeReads -> getEdgeProperty(id, name, layer)
        else -> if (layer != StorageLayer.FROZEN && containsEdge(id)) getEdgeProperty(id, name) else null
    }

/** The schema is supplied by the storage owner; a plain unconfigured storage declares no families. */
public val IStorage.propertyFamilies: EdgePropertyFamilies?
    get() = (this as? LayeredEdgeReads)?.propertyFamilies ?: EdgePropertyFamilies.NONE

/** Explicit ACTIVE ownership, preserving null-edit presence through layered wrappers. */
public fun IStorage.hasActiveEdgeProperty(id: Int, name: String): Boolean =
    if (this is LayeredEdgeReads) hasActiveEdgeProperty(id, name)
    else containsEdge(id) && getEdgeProperty(id, name) != null

/** Whole content in exactly the selected physical layer; an absent row remains absent. */
public fun ContentStorage.edgeContents(
    id: Int,
    layer: StorageLayer,
): ContentMap? = registered.getEdgeContents(id, layer)

internal fun ContentStorage.edgeContent(
    id: Int,
    name: String,
    layer: StorageLayer,
): PropertyValue? = registered.getEdgeContent(id, name, layer)

/** The baseline of an already resolved edge: family values use ACTIVE, other values keep ordinary sparse visibility. */
internal fun ContentStorage.writeTargetEdgeContent(
    id: Int,
    name: String,
): PropertyValue? = edgeContent(id, name, writeTargetEdgeLayer(id, name))

private fun IStorage.writeTargetEdgeLayer(id: Int, name: String): StorageLayer {
    val family = propertyFamilies
    return if (family != null && family.anchor(getEdgeStructure(id).tag, name) != null)
        StorageLayer.ACTIVE else StorageLayer.VISIBLE
}
