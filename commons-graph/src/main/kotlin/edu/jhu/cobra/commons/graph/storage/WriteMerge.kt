package edu.jhu.cobra.commons.graph.storage

import edu.jhu.cobra.commons.graph.GraphMergeLaws
import edu.jhu.cobra.commons.graph.PropertyChange
import edu.jhu.cobra.commons.graph.PropertyMergeLaw
import edu.jhu.cobra.commons.graph.WriterChange
import edu.jhu.cobra.commons.graph.storage.IStorage.EdgeStructure
import edu.jhu.cobra.commons.value.IValue
import java.util.IdentityHashMap

// Design: docs/design-storage-publication.md#publication-planning

/**
 * The laws a publication merges its writes under: the graphs' laws for node and edge properties and for metadata
 * names. A property or name without a declared law must be equal to the stored value or leave a stored value that
 * still equals the before-image of the writer.
 *
 * @property laws The merge laws the graphs declare for node and edge properties.
 * @property metaLaw Selects the law for a complete metadata name.
 */
public class WriteMerge(
    public val laws: GraphMergeLaws,
    public val metaLaw: (String) -> PropertyMergeLaw = { PropertyMergeLaw.EQUAL_OR_FAIL },
)

/**
 * The checked writes of a publication group, ready to apply.
 *
 * @property group The held buffers that publish.
 * @property segment The normalized writes of the group, in the order [BufferStack.publish] applies them.
 * @property nodes The nodes the group adds, changes or deletes.
 * @property edges The edges the group adds, changes, deletes or merges into an existing edge.
 */
internal class PublicationPlan(
    val group: List<HoldableBuffer>,
    val segment: Segment,
    val nodes: Set<Int>,
    val edges: Set<Int>,
)

/**
 * The checks and the merge of a publication group. Everything it reads is current when it runs under the storage's
 * lock, and it changes nothing: a check that fails leaves the view, the buffers, the bindings and the underlying
 * storage as they were.
 *
 * @property stack The buffer stack whose held buffers publish.
 * @property base The underlying storage the group publishes to.
 * @property nodeIds Logical node IDs.
 * @property edgeIds Logical edge IDs.
 * @property merge The laws the writes merge under.
 */
internal class PublicationPlanner(
    private val stack: BufferStack,
    private val base: ContentStorage,
    private val nodeIds: LogicalIds,
    private val edgeIds: LogicalIds,
    private val merge: WriteMerge,
) {
    private val storage = StoredEntities(base, nodeIds, edgeIds)
    private val required = RequiredContent(storage)

    /** Checks and merges the writes of [group]. */
    fun plan(group: Collection<WriteBuffer>): PublicationPlan {
        val registry = checkNotNull(stack.held) { "No buffer is held" }
        val roots =
            group.distinct().map {
                check(it is HoldableBuffer && registry.isHeld(it)) { "Buffer in state ${it.state} is not held" }
                it
            }
        val family = roots.flatMapTo(HashSet()) { stack.subtreeSegments(it) }
        val segments = registry.allSegments()
        val original = segments.filter { it in family }
        val image = GroupImage(original, registry::beforeOf)
        checkReferences(image)
        ExactAdmission(stack, base, nodeIds, edgeIds).admit(original)
        val plan = normalize(roots, image)
        val open = stack.segments.subList(registry.entries.size, stack.segments.size)
        check(
            registry.entries.values.none { it.buffer !in roots && required.invalidates(it.own, plan.segment) } &&
                !required.invalidates(open, plan.segment),
        ) {
            "A write the publication makes removes or invalidates what a buffer outside the group wrote or requires"
        }
        return plan
    }

    private fun resolves(
        image: GroupImage,
        node: Int,
    ): Boolean = node in image.nodes || (node !in image.nodeDeletions && storage.hasNode(node))

    // Every node a written record names belongs to the underlying storage or to the group, and so does every entity
    // the group changes or deletes.
    private fun checkReferences(image: GroupImage) {
        image.references().forEach { (node, by) ->
            check(resolves(image, node)) { "$by refers to node $node, which neither the storage nor the group holds" }
        }
        image.nodeEdits.keys.forEach { check(resolves(image, it)) { "Node $it is changed but is not held" } }
        (image.edgeEdits.keys + image.edgeDeletions).forEach {
            check(storage.hasEdge(it)) { "Edge $it is changed but is not stored" }
        }
    }

    // The writes of the group as one segment: the merged value of every changed key, the added edges coalesced by
    // triple and merged into the stored edge of the same triple, and the removals.
    private fun normalize(
        roots: List<HoldableBuffer>,
        image: GroupImage,
    ): PublicationPlan {
        val out = Segment(roots.first())
        image.nodes.forEach { (id, properties) ->
            out.nodes.added[id] = properties.mapValuesTo(LinkedHashMap()) { it.value.value }
        }
        out.nodes.deleted += image.nodeDeletions
        out.edges.deleted += image.edgeDeletions
        val touchedEdges = LinkedHashSet<Int>(image.edgeEdits.keys + image.edgeDeletions)
        mergeNodeEdits(image, out)
        mergeEdgeEdits(image, out)
        coalesceAddedEdges(image, out, touchedEdges)
        mergeMetadata(image, out)
        val nodes = LinkedHashSet<Int>(image.nodes.keys + image.nodeEdits.keys + image.nodeDeletions)
        return PublicationPlan(roots, out, nodes, touchedEdges)
    }

    private fun mergeNodeEdits(image: GroupImage, out: Segment) {
        for ((id, keys) in image.nodeEdits) {
            val stored = nodeIds.baseOrThrow(id)
            mergedChange(
                keys = keys.toChanges(),
                lawOf = merge.laws::nodePropertyLaw,
                stored = { base.nodeContent(stored, it) },
            ) { name, value ->
                checkNotNull(base.registered.captureNode(mapOf(name to value))[name])
            }
                .takeIf { it.isNotEmpty() }
                ?.let { out.nodes.changed[id] = it }
        }
    }

    private fun mergeEdgeEdits(image: GroupImage, out: Segment) {
        for ((id, keys) in image.edgeEdits) {
            val stored = edgeIds.baseOrThrow(id)
            mergedChange(
                keys = keys.toChanges(),
                lawOf = merge.laws::edgePropertyLaw,
                stored = { base.writeTargetEdgeContent(stored, it) },
            ) { name, value ->
                captureEdge(base.getEdgeStructure(stored).tag, name, value)
            }
                .takeIf { it.isNotEmpty() }
                ?.let { out.edges.changed[id] = it }
        }
    }

    private fun mergeMetadata(image: GroupImage, out: Segment) {
        for ((name, writers) in image.metaEdits) {
            val stored = base.getMeta(name)
            val merged = merge.metaLaw(name).merge(stored, writers.values.changes())
            if (merged != stored) out.meta[name] = merged
        }
    }

    private fun mergedChange(
        keys: Map<String, Collection<ContentChange>>,
        lawOf: (String) -> PropertyMergeLaw,
        stored: (String) -> PropertyValue?,
        capture: (String, IValue) -> PropertyValue,
    ): MutableMap<String, PropertyValue?> {
        val result = LinkedHashMap<String, PropertyValue?>()
        for ((name, changes) in keys) {
            val current = stored(name)
            val law = lawOf(name)
            val merged =
                if (law is ContentMergeLaw) {
                    law.mergeContent(current, changes)
                } else {
                    // The external property law operates on snapshots. Preserve the admitted value it selects.
                    val values = IdentityHashMap<PropertyValue, IValue>()

                    fun read(value: PropertyValue?) = value?.let { values.getOrPut(it) { it.snapshot() } }
                    val written = changes.map { WriterChange(read(it.before), read(it.after)) }
                    law.merge(read(current), written)?.let { result ->
                        values.entries.firstOrNull { it.value === result }?.key ?: capture(name, result)
                    }
                }
            if (merged != current) result[name] = merged
        }
        return result
    }

    private fun captureEdge(
        tag: String,
        name: String,
        value: IValue,
    ): PropertyValue = checkNotNull(base.registered.captureEdge(tag, mapOf(name to value))[name])

    // The added edges of one triple become one write: into the stored edge of that triple when there is one, else
    // into the first added edge. The IDs of the others are retired: they are touched but never bound. Each added edge
    // is a writer that read every key it sets as absent.
    private fun coalesceAddedEdges(
        image: GroupImage,
        out: Segment,
        touched: MutableSet<Int>,
    ) {
        val byTriple = LinkedHashMap<EdgeStructure, MutableList<Int>>()
        image.edges.forEach { (id, edge) -> byTriple.getOrPut(edge.structure, ::ArrayList) += id }
        for ((structure, ids) in byTriple) {
            touched += ids
            val stored = storedEdge(structure)?.takeIf { edgeIds.logicalOf(it) !in image.edgeDeletions }
            val first = ids.first()
            if (stored == null && ids.size == 1) {
                out.edges.added[first] =
                    image.edges.getValue(first).properties.mapValuesTo(LinkedHashMap()) { it.value.value }
                out.structures[first] = structure
                continue
            }
            val merged = mergeAddedEdgeProperties(image, ids, stored, structure.tag)
            if (stored != null) {
                val existing = edgeIds.logicalOf(stored)
                touched += existing
                if (merged.isNotEmpty()) out.edges.changed[existing] = merged
            } else {
                out.edges.added[first] = merged.filterValues { it != null }.mapValuesTo(LinkedHashMap()) { it.value!! }
                out.structures[first] = structure
            }
        }
    }

    private fun mergeAddedEdgeProperties(
        image: GroupImage,
        ids: List<Int>,
        stored: Int?,
        tag: String,
    ): MutableMap<String, PropertyValue?> {
        val keys = LinkedHashMap<String, MutableList<ContentChange>>()
        ids.forEach { id ->
            image.edges.getValue(id).properties.forEach { (name, write) ->
                keys.getOrPut(name, ::ArrayList) += WriterChange(null, write.value)
            }
        }
        return mergedChange(
            keys = keys,
            lawOf = merge.laws::edgePropertyLaw,
            stored = { name -> stored?.let { base.writeTargetEdgeContent(it, name) } },
        ) { name, value -> captureEdge(tag, name, value) }
    }

    // The stored edge of [structure]'s triple, as a storage ID, when both endpoints are stored.
    private fun storedEdge(structure: EdgeStructure): Int? {
        val src = nodeIds.baseOf(structure.src)
        val dst = nodeIds.baseOf(structure.dst)
        return if (src == null || dst == null) null else base.findEdge(src, dst, structure.tag)
    }
}

private fun Map<String, ContentWriterChanges>.toChanges(): Map<String, Collection<ContentChange>> =
    mapValues { it.value.values.map { write -> write.value } }

internal fun Collection<WrittenValue<PropertyChange>>.changes(): List<PropertyChange> = map { it.value }
