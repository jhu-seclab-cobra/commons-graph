package edu.jhu.cobra.commons.graph.storage

import edu.jhu.cobra.commons.graph.storage.IStorage.EdgeStructure
import edu.jhu.cobra.commons.value.IValue

// Design: docs/design-storage-interpretation.md#segments

// Writes of one entity kind in one segment. A property change of an entity the same segment adds folds into its
// added map, so one segment never both adds and changes an entity.
internal class EntityWrites {
    val added = LinkedHashMap<Int, MutableMap<String, PropertyValue>>()
    val changed = LinkedHashMap<Int, MutableMap<String, PropertyValue?>>()
    val deleted = LinkedHashSet<Int>()

    // Whether this segment last made [id] exist (true) or not (false); null when it neither adds nor deletes it.
    fun presence(id: Int): Boolean? =
        when (id) {
            in deleted -> false
            in added -> true
            else -> null
        }

    fun isEmpty(): Boolean = added.isEmpty() && changed.isEmpty() && deleted.isEmpty()
}

// The reads a segment shows in: both (OPEN), plain reads only (PLAIN) or supplied reads only (SUPPLIED).
internal enum class SegmentView { OPEN, PLAIN, SUPPLIED }

internal sealed interface RelationKey

internal data class ExactRelationKey(val source: Int, val kind: IValue, val key: IValue) : RelationKey

internal data class IncomingRelationKey(val destination: Int, val group: String? = null) : RelationKey

internal data class OutgoingRelationKey(val source: Int, val group: String? = null) : RelationKey

internal data class EdgeRelationKey(val source: Int, val destination: Int, val tag: String? = null) : RelationKey

internal data class RelationMembership(
    val incoming: IncomingRelationKey,
    val outgoing: OutgoingRelationKey,
    val exact: ExactRelationKey?,
    val group: String,
    val tag: String,
    val ordinal: Long = -1L,
)

internal data class RelationBlock(val segment: Segment, val records: LinkedHashSet<Int>)

// A run of consecutive writes by one buffer. Segments of all open and committed buffers form one chronological list,
// so a parent's write after a committed child's write stays after it.
internal class Segment(
    val owner: WriteBuffer,
    val view: SegmentView = SegmentView.OPEN,
    original: Segment? = null,
) {
    internal val relationIdentity: Segment = original?.relationIdentity ?: this
    internal val plainRelations = LinkedHashSet<RelationKey>()
    internal val suppliedRelations = LinkedHashSet<RelationKey>()
    internal var suppliedOrder = -1L
    internal val rowKeys = HashSet<EntityKey>()
    internal val relationMembership = LinkedHashMap<Int, RelationMembership>()
    internal var nextRelationOrdinal = 0L
    internal var pointOrder = -1L
    internal val pointKeys = HashSet<PointKey>()
    val nodes = EntityWrites()
    val edges = EntityWrites()
    val structures = HashMap<Int, EdgeStructure>()
    val meta = LinkedHashMap<String, IValue?>()

    fun isEmpty(): Boolean = nodes.isEmpty() && edges.isEmpty() && meta.isEmpty()

    // Whether this segment changes or deletes one of [nodes] or [edges], or has an edge with an endpoint in [nodes].
    fun references(
        nodes: Set<Int>,
        edges: Set<Int>,
    ): Boolean =
        this.nodes.changed.keys.any { it in nodes } ||
            this.nodes.deleted.any { it in nodes } ||
            this.edges.changed.keys.any { it in edges } ||
            this.edges.deleted.any { it in edges } ||
            structures.values.any { it.src in nodes || it.dst in nodes }

    // The node IDs the non-null values this segment writes name, in the order the codecs of the buffer that wrote them
    // are asked: property values, then edge types, then metadata values. A segment of a plain buffer names none.
    fun payloadReferences(): Sequence<Int> {
        if (owner.enumeration == null) return emptySequence()
        val properties = listOf(false to nodes, true to edges).asSequence().flatMap { (edge, writes) ->
            (writes.added.asSequence() + writes.changed.asSequence()).flatMap { (id, values) ->
                values.asSequence().filter { it.value != null }.flatMap { (name, _) ->
                    capturedReferences(ReferenceSlot(EntityKey(edge, id), name)).also {
                        owner.stack.work.payloadReferenceDecodes += it.size
                    }.asSequence()
                }
            }
        }
        val tags = structures.keys.asSequence().flatMap {
            capturedReferences(ReferenceSlot(EntityKey(true, it), null)).also { ids ->
                owner.stack.work.payloadReferenceDecodes += ids.size
            }.asSequence()
        }
        val metadata = meta.asSequence().filter { it.value != null }.flatMap { (name, _) ->
            capturedReferences(ReferenceSlot(null, name)).also {
                owner.stack.work.payloadReferenceDecodes += it.size
            }.asSequence()
        }
        return properties + tags + metadata
    }

    fun capturedReferences(slot: ReferenceSlot): List<Int> {
        val index = owner.stack.enableRetirement()
        index.lookupReferences(this, slot)?.let { return it }
        index.flush()
        return checkNotNull(index.lookupReferences(this, slot)) { "Original reference slot is not registered" }
    }

    // Directory inspection uses the original writing codec, after the slot's writes are complete.
    fun decodeReference(slot: ReferenceSlot): List<Int> {
        val codec = owner.enumeration
        val entity = slot.entity
        val name = slot.name
        return if (codec == null) emptyList() else when {
            entity == null -> meta[name]?.let { codec.inMeta(checkNotNull(name), it) }.orEmpty().toList()
            name == null -> structures[entity.id]?.let { codec.inTag(it.tag) }.orEmpty().toList()
            else -> {
                val writes = if (entity.edge) edges else nodes
                (writes.added[entity.id]?.get(name) ?: writes.changed[entity.id]?.get(name))
                    ?.let { codec.inContent(name, it) }.orEmpty().toList()
            }
        }
    }

    fun hasReferenceSlot(slot: ReferenceSlot): Boolean {
        val entity = slot.entity
        val name = slot.name
        return when {
            entity == null -> name in meta
            name == null -> entity.id in structures
            else -> {
                val writes = if (entity.edge) edges else nodes
                name in writes.added[entity.id].orEmpty() || name in writes.changed[entity.id].orEmpty()
            }
        }
    }

    fun structuralReferences(key: EntityKey): Set<Int> =
        if (key.edge) structures[key.id]?.let { setOf(it.src, it.dst) }.orEmpty()
        else if (key.id in nodes.changed || key.id in nodes.deleted) setOf(key.id) else emptySet()

    // Whether a value this segment writes names one of [nodes]: a property or metadata value, or an edge type, as read
    // by the codecs of the buffer that wrote it.
    fun payloadNames(nodes: Set<Int>): Boolean = payloadReferences().any(nodes::contains)

    // Whether a write of this segment depends on something [removing] removes: an entity it changes, deletes or
    // attaches an edge to, a node a value it writes names, or a metadata name it writes. [named] holds the nodes the
    // original-write index records for this segment, which the family inspection reuses for required-content selection.
    fun invalidatedBy(
        removing: Segment,
        named: Set<Int>,
    ): Boolean =
        references(removing.nodes.deleted, removing.edges.deleted) ||
            removing.nodes.deleted.any(named::contains) ||
            meta.keys.any { it in removing.meta && removing.meta[it] == null }
}
