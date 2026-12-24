package edu.jhu.cobra.commons.graph.storage

import edu.jhu.cobra.commons.graph.storage.IStorage.EdgeStructure

// Design: docs/design-storage-interpretation.md#segments

// A final value or change stays paired with the buffer whose enumeration reads it, even after an equal overwrite.
internal class WrittenValue<out T>(val value: T, val owner: WriteBuffer)

/** Retirement-local post-images, readable only for [ids] while the retirement notice is delivered. */
internal class RetiredEdgeImages(
    val ids: Set<Int>,
    val images: MutableMap<Int, AliveEdge<WrittenValue<PropertyValue>>>,
)

internal class AliveEdge<T>(
    val structure: EdgeStructure,
    val properties: MutableMap<String, T>,
    val owner: WriteBuffer,
)

// The allocations of some segments that still exist when the segments end, with their final images.
// A segment's own removals take effect after [visit] sees its adds and changes: the allocations alive at that point
// and the alive edges.
internal open class Allocations<T>(
    segments: List<Segment>,
    private val write: (PropertyValue, WriteBuffer) -> T,
    visit: (Segment, Map<Int, MutableMap<String, T>>, Map<Int, AliveEdge<T>>) -> Unit = { _, _, _ -> },
) {
    val nodes = LinkedHashMap<Int, MutableMap<String, T>>()
    val allocator = HashMap<Int, WriteBuffer>()
    val edges = LinkedHashMap<Int, AliveEdge<T>>()

    init {
        for (segment in segments) {
            segment.nodes.added.forEach { (id, properties) ->
                nodes[id] = image(properties, segment.owner)
                allocator[id] = segment.owner
            }
            segment.nodes.changed.forEach { (id, change) -> nodes[id]?.applyChange(change, segment.owner) }
            segment.edges.added.forEach { (id, properties) ->
                edges[id] = AliveEdge(segment.structures.getValue(id), image(properties, segment.owner), segment.owner)
            }
            segment.edges.changed.forEach { (id, change) -> edges[id]?.properties?.applyChange(change, segment.owner) }
            visit(segment, nodes, edges)
            nodes.keys.removeAll(segment.nodes.deleted)
            edges.keys.removeAll(segment.edges.deleted)
        }
    }

    private fun image(
        properties: Map<String, PropertyValue>,
        owner: WriteBuffer,
    ): MutableMap<String, T> = properties.mapValuesTo(LinkedHashMap()) { write(it.value, owner) }

    private fun MutableMap<String, T>.applyChange(
        change: Map<String, PropertyValue?>,
        owner: WriteBuffer,
    ) = change.forEach { (name, value) -> if (value == null) remove(name) else put(name, write(value, owner)) }
}
