package edu.jhu.cobra.commons.graph.storage

import edu.jhu.cobra.commons.graph.PropertyChange
import edu.jhu.cobra.commons.graph.WriterChange
import edu.jhu.cobra.commons.value.IValue

// Design: docs/design-storage-publication.md#group-image

// Each outer root's merge change, paired with the buffer that wrote its final payload.
internal typealias WriterChanges = LinkedHashMap<WriteBuffer, WrittenValue<PropertyChange>>
internal typealias ContentWriterChanges = LinkedHashMap<WriteBuffer, WrittenValue<ContentChange>>

// The changes of entities the group did not add: entity, property name, then the change of each writer.
private typealias Edits = LinkedHashMap<Int, LinkedHashMap<String, ContentWriterChanges>>

// The writes of a group folded to what publishes: the allocations that stay alive with their final images, and, per
// writer (the held outermost buffer), the change from the value its first write read, the before-image frozen when
// it was held, to the value its last write left.
internal class GroupImage(
    segments: List<Segment>,
    beforeOf: (WriteBuffer) -> BeforeImages,
) : Allocations<WrittenValue<PropertyValue>>(segments, ::WrittenValue) {
    val nodeEdits = Edits()
    val edgeEdits = Edits()
    val nodeDeletions = LinkedHashSet<Int>()
    val edgeDeletions = LinkedHashSet<Int>()
    val metaEdits = LinkedHashMap<String, WriterChanges>()

    init {
        val addedNodes = segments.flatMapTo(HashSet()) { it.nodes.added.keys }
        val addedEdges = segments.flatMapTo(HashSet()) { it.edges.added.keys }
        for (segment in segments) {
            val owner = segment.owner
            val writer = owner.root
            val images = beforeOf(writer)
            fun fold(
                changed: Map<Int, Map<String, PropertyValue?>>,
                added: Set<Int>,
                edits: Edits,
                before: Map<Int, Map<String, PropertyValue?>>,
            ) {
                for ((id, change) in changed.filterKeys { it !in added }) {
                    val keys = edits.getOrPut(id, ::LinkedHashMap)
                    for ((name, after) in change) {
                        val written = WriterChange(before.getValue(id)[name], after)
                        keys.getOrPut(name, ::LinkedHashMap)[writer] = WrittenValue(written, owner)
                    }
                }
            }
            fold(segment.nodes.changed, addedNodes, nodeEdits, images.nodes)
            fold(segment.edges.changed, addedEdges, edgeEdits, images.edges)
            delete(segment.nodes.deleted, addedNodes, nodeDeletions, nodeEdits)
            delete(segment.edges.deleted, addedEdges, edgeDeletions, edgeEdits)
            for ((name, after) in segment.meta) {
                val change = WriterChange(images.meta[name], after)
                metaEdits.getOrPut(name, ::LinkedHashMap)[writer] = WrittenValue(change, owner)
            }
        }
    }

    /** The node IDs the alive allocations, the changes and the metadata name, each with the record that names them. */
    fun references(): List<Pair<Int, String>> = addedReferences() + editReferences(nodeEdits, "Node") +
        editReferences(edgeEdits, "Edge") + metaReferences()

    private fun addedReferences(): List<Pair<Int, String>> {
        val named = ArrayList<Pair<Int, String>>()
        for ((id, properties) in nodes) {
            properties.forEach { (name, write) -> named += write.owner.namedBy(name, write.value, "Node $id") }
        }
        for ((id, edge) in edges) {
            val by = "Edge $id"
            named += listOf(edge.structure.src to by, edge.structure.dst to by)
            named += checkNotNull(edge.owner.enumeration).taggedBy(edge.structure.tag, by)
            edge.properties.forEach { (name, write) -> named += write.owner.namedBy(name, write.value, by) }
        }
        return named
    }

    private fun editReferences(
        edits: Edits,
        kind: String,
    ): List<Pair<Int, String>> =
        edits.flatMap { (id, keys) ->
            keys.flatMap { (name, writers) ->
                writers.values.flatMap { write -> write.owner.namedBy(name, write.value.after, "$kind $id") }
            }
        }

    private fun metaReferences(): List<Pair<Int, String>> =
        metaEdits.flatMap { (name, writers) ->
            writers.values.flatMap { write ->
                checkNotNull(write.owner.enumeration).metaNamedBy(name, write.value.after, "Metadata $name")
            }
        }

    private fun delete(
        deleted: Set<Int>,
        added: Set<Int>,
        deletions: MutableSet<Int>,
        edits: Edits,
    ) {
        for (id in deleted.filterNot(added::contains)) {
            deletions += id
            edits.remove(id)
        }
    }
}

// The node IDs the property [name] with [value] names, as read by the codecs of the buffer that wrote it.
internal fun WriteBuffer.namedBy(
    name: String,
    value: PropertyValue?,
    by: String,
): List<Pair<Int, String>> = checkNotNull(enumeration).namedBy(name, value, by)

// The shared typed enumeration of the records a written value, an edge type or a metadata value name; a null value
// names nothing and asks no question.
internal fun ReferenceEnumeration.namedBy(
    name: String,
    value: PropertyValue?,
    by: String,
): List<Pair<Int, String>> = value?.let { inContent(name, it) }.orEmpty().map { it to by }

internal fun ReferenceEnumeration.taggedBy(
    tag: String,
    by: String,
): List<Pair<Int, String>> = inTag(tag).map { it to by }

internal fun ReferenceEnumeration.metaNamedBy(
    name: String,
    value: IValue?,
    by: String,
): List<Pair<Int, String>> = value?.let { inMeta(name, it) }.orEmpty().map { it to by }
