package edu.jhu.cobra.commons.graph.storage

import edu.jhu.cobra.commons.graph.NodeID
import edu.jhu.cobra.commons.value.IValue

// Design: docs/design-storage-publication.md#reference-enumeration

/**
 * A whole record of the interpretation view that a [ReferenceEnumeration] may select as required content: the node
 * or edge with every property it holds. All IDs are logical IDs.
 */
public sealed interface ContentRecord {
    /** The properties of the record. */
    public val properties: Map<String, IValue>
}

/** A node record: its [id] and [properties]. */
public class NodeRecord internal constructor(
    public val id: Int,
    content: ContentMap,
) : ContentRecord {
    override val properties: Map<String, IValue> = ContentProperties(content)
}

/** An edge record: its endpoints [src] and [dst], its type [tag] and its [properties]. */
public class EdgeRecord internal constructor(
    public val src: Int,
    public val dst: Int,
    public val tag: String,
    content: ContentMap,
) : ContentRecord {
    override val properties: Map<String, IValue> = ContentProperties(content)
}

// The record selector converts a selected property only; complete enumeration is explicit.
private class ContentProperties(private val content: ContentMap) : AbstractMap<String, IValue>() {
    override fun get(key: String): IValue? = content[key]?.snapshot()

    override val entries: Set<Map.Entry<String, IValue>> get() = content.mapValues { it.value.snapshot() }.entries
}

/**
 * Typed direct-reference enumeration of the logical storage IDs named by node properties, edge properties, edge types
 * and metadata values, and a pure domain selector over a whole candidate record and the current retained allocation
 * set. Each graph's codecs implement it and it holds no phase policy; the storage consumes it while it
 * retains, publishes and protects buffer writes. The runtime stores no schema tags; its original-write
 * reference index retains codec-produced logical IDs separately from semantic payloads.
 *
 * The IDs returned by this enumeration are logical node IDs of the interpretation view.
 */
public interface ReferenceEnumeration {
    /** Resolves the named graph node to its logical storage ID when this enumeration has a graph registry. */
    public fun resolveNode(id: NodeID): Int? = null

    /** Enumerates the references of an admitted property. */
    public fun inContent(
        name: String,
        value: PropertyValue,
    ): Collection<Int> = inProperty(name, value.snapshot())

    /** The node IDs the node or edge property [name] with [value] names. */
    public fun inProperty(
        name: String,
        value: IValue,
    ): Collection<Int>

    /** The node IDs the metadata entry [name] with [value] names. */
    public fun inMeta(
        name: String,
        value: IValue,
    ): Collection<Int>

    /** The node IDs the edge type [tag] names. */
    public fun inTag(tag: String): Collection<Int>

    /**
     * Whether [record] is required content given [retained], the logical IDs of the nodes retained so far: creation
     * content that stays with those nodes when its other writes retire, and that no other write may remove or change
     * to a different value. A pure function of the whole record and the whole set.
     */
    public fun isRequiredContent(
        record: ContentRecord,
        retained: Set<Int>,
    ): Boolean
}
