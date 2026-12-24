package edu.jhu.cobra.commons.graph.storage

// Design: docs/design-storage-publication.md#publication-admission

/**
 * The entities of the underlying storage by logical ID: the one presence test of H's reference checks and of the
 * admission of an ordinary commit, and the records the required-content comparison reads.
 */
internal class StoredEntities(
    private val base: ContentStorage,
    private val nodeIds: LogicalIds,
    private val edgeIds: LogicalIds,
) {
    fun hasNode(id: Int): Boolean = nodeIds.baseOf(id)?.let(base::containsNode) == true

    fun hasEdge(id: Int): Boolean = edgeIds.baseOf(id)?.let(base::containsEdge) == true

    /** Whether node [id] is stored and [change] sets one of its properties to a value it does not hold. */
    fun nodeDiffers(
        id: Int,
        change: Map<String, PropertyValue?>,
    ): Boolean {
        val stored = nodeIds.baseOf(id)?.takeIf(base::containsNode) ?: return false
        return change.any { (name, value) -> base.nodeContent(stored, name) != value }
    }

    /** Whether edge [id] is stored and [change] sets one of its properties to a value it does not hold. */
    fun edgeDiffers(
        id: Int,
        change: Map<String, PropertyValue?>,
    ): Boolean {
        val stored = edgeIds.baseOf(id)?.takeIf(base::containsEdge) ?: return false
        return change.any { (name, value) -> base.writeTargetEdgeContent(stored, name) != value }
    }

    /** The logical endpoints of stored edge [id]; empty when it is not stored. */
    fun edgeEnds(id: Int): List<Int> =
        edgeIds.baseOf(id)?.takeIf(base::containsEdge)?.let {
            val structure = base.getEdgeStructure(it)
            listOf(nodeIds.logicalOf(structure.src), nodeIds.logicalOf(structure.dst))
        }.orEmpty()

    /** The whole record of stored node [id]; null when it is not stored. */
    fun nodeRecord(id: Int): NodeRecord? =
        nodeIds.baseOf(id)?.takeIf(base::containsNode)?.let { NodeRecord(id, base.nodeContents(it)) }

    /** The whole record of stored edge [id], with logical endpoints; null when it is not stored. */
    fun edgeRecord(id: Int): EdgeRecord? =
        edgeIds.baseOf(id)?.takeIf(base::containsEdge)?.let {
            val structure = base.getEdgeStructure(it)
            EdgeRecord(
                nodeIds.logicalOf(structure.src),
                nodeIds.logicalOf(structure.dst),
                structure.tag,
                base.edgeContents(it),
            )
        }
}

/**
 * The comparison of admitted effects with the required fixed content of stored entities, run inside the outside-family
 * inspection of an ordinary commit and of a publication. A held buffer relies on the nodes its non-null values and edge
 * types name and on the nodes its own writes attach to, change or delete; a stored record is required content of that
 * family when any writing [ReferenceEnumeration] selects the whole record given all those nodes across the family.
 * An effect invalidates required content when it deletes a required entity or changes its properties to different
 * values. An equal write and a write
 * to a record no outside buffer requires invalidate nothing, and no merge law decides what is required.
 *
 * Fixed-content selection starts only when an effect differs from a stored value.
 *
 * @property storage The stored entities the effects are compared with.
 */
internal class RequiredContent(
    private val storage: StoredEntities,
) {
    /**
     * Whether an effect of [removing] invalidates a dependency or content the outside family [held] requires. Both
     * the dependency checks and whole-family selection read each original segment's named nodes by membership in the
     * original-write index ([RetirementIndex.namedBy]): its payload references, the nodes it changes or deletes and the
     * endpoints of the edges it adds. An admission thus enumerates no payload of the family; the selector set is the
     * union of those memberships and the endpoints of the stored edges the family changes or deletes.
     */
    fun invalidates(
        held: List<Segment>,
        removing: Segment,
    ): Boolean {
        val relied = ArrayList<Set<Int>>()
        val codecs = LinkedHashSet<ReferenceEnumeration>()
        for (segment in held) {
            val named = segment.owner.stack.enableRetirement().namedBy(segment)
            if (segment.invalidatedBy(removing, named)) return true
            relied += named
            segment.owner.enumeration?.let(codecs::add)
        }
        val family = lazy(LazyThreadSafetyMode.NONE) {
            RetainedAllocations(relied + listOf(held.flatMapTo(HashSet(), ::storedEdgeEnds)))
        }
        return codecs.isNotEmpty() && unequalRecords(removing).any { record ->
            codecs.any { it.isRequiredContent(record, family.value) }
        }
    }

    // The endpoints of the stored edges [segment] changes or deletes; its other attached nodes are in its named nodes.
    private fun storedEdgeEnds(segment: Segment): List<Int> =
        (segment.edges.changed.keys.asSequence() + segment.edges.deleted).flatMap { storage.edgeEnds(it) }.toList()

    // The stored records an effect of [effects] removes or sets to a different value, in the segment's listing order.
    private fun unequalRecords(effects: Segment): Sequence<ContentRecord> =
        effects.nodes.changed.asSequence().filter { (id, change) -> storage.nodeDiffers(id, change) }.mapNotNull {
            storage.nodeRecord(it.key)
        } +
            effects.nodes.deleted.asSequence().mapNotNull(storage::nodeRecord) +
            effects.edges.changed.asSequence().filter { (id, change) -> storage.edgeDiffers(id, change) }.mapNotNull {
                storage.edgeRecord(it.key)
            } +
            effects.edges.deleted.asSequence().mapNotNull(storage::edgeRecord)
}

/**
 * The admission of an outermost ordinary commit while buffers are held. It runs before the commit changes anything:
 * every record the chronological replay executes must refer only to entities the storage holds or the family adds,
 * and no effect may remove what a held buffer's writes depend on. It applies neither H's normalization, nor edge
 * coalescing, nor merge laws.
 *
 * @property registry The held buffers whose original writes are the outside records.
 */
internal class FamilyAdmission(
    private val registry: HeldBuffers,
    base: ContentStorage,
    nodeIds: LogicalIds,
    edgeIds: LogicalIds,
) {
    private val storage = StoredEntities(base, nodeIds, edgeIds)
    private val required = RequiredContent(storage)
    private val named = ArrayList<Pair<Int, String>>()

    /**
     * Checks [segments], the family's chronological records.
     *
     * @throws IllegalStateException A record names an entity neither stored nor in the family, or an effect removes
     *   something a held buffer's write depends on.
     */
    fun admit(segments: List<Segment>) {
        if (segments.isEmpty()) return
        val allocations = Allocations(segments, { value, _ -> value }, ::inspect)
        named.forEach { (node, by) ->
            check(node in allocations.nodes || storage.hasNode(node)) {
                "$by refers to node $node, which neither the storage nor the buffer holds"
            }
        }
    }

    // Runs at the replay position of [segment]: its adds and changes took effect, its removals have not.
    private fun inspect(
        segment: Segment,
        nodes: Map<Int, MutableMap<String, PropertyValue>>,
        edges: Map<Int, AliveEdge<PropertyValue>>,
    ) {
        val written = segment.nodes.changed.keys + segment.nodes.deleted
        written.forEach { check(it in nodes || storage.hasNode(it)) { "Node $it is written but is not held" } }
        (segment.edges.changed.keys + segment.edges.deleted).forEach {
            check(it in edges || storage.hasEdge(it)) {
                "Edge $it is written but is not stored"
            }
        }
        segment.edges.added.keys.map { segment.structures.getValue(it) }.forEach { structure ->
            listOf(structure.src, structure.dst).forEach {
                check(it in nodes || storage.hasNode(it)) { "An edge attaches to node $it, which is not held" }
            }
        }
        named += payloadsOf(segment)
        check(registry.entries.values.none { required.invalidates(it.own, segment) }) {
            "A write removes or invalidates an entity, a metadata name or fixed content a held buffer's write needs"
        }
    }

    // The node IDs the non-null values and the edge types of [segment] name, by its writing buffer's codec; none
    // when that buffer has none.
    private fun payloadsOf(segment: Segment): List<Pair<Int, String>> {
        val codec = segment.owner.enumeration ?: return emptyList()
        val written = listOf(segment.nodes.added, segment.nodes.changed, segment.edges.added, segment.edges.changed)
        val properties =
            written.flatMap { it.entries }.flatMap { (id, values) ->
                values.flatMap { (name, value) -> codec.namedBy(name, value, "Entity $id") }
            }
        val tags = segment.structures.values.flatMap { codec.taggedBy(it.tag, "Edge type ${it.tag}") }
        val meta = segment.meta.flatMap { (name, value) -> codec.metaNamedBy(name, value, "Metadata $name") }
        return properties + tags + meta
    }
}

/** Read-only exact adjacency membership admission shared by ordinary and held publication. */
internal class ExactAdmission(
    private val stack: BufferStack,
    private val base: ContentStorage,
    private val nodeIds: LogicalIds,
    private val edgeIds: LogicalIds,
) {
    /** [family] is the submitting family's original chronological publication effects, not its read projection. */
    fun admit(family: List<Segment>) {
        val exact = base as? ExactAdjacencyReads ?: return
        if (exact.adjacencyProjection == null) return
        val ownRoots = family.mapTo(HashSet()) { it.owner.root }
        val touched = LinkedHashMap<ExactRelationKey, MutableMap<WriteBuffer, MutableMap<Int, Int?>>>()
        for (segment in family) {
            for ((id, membership) in segment.relationMembership) {
                val key = membership.exact ?: continue
                val roots = touched.getOrPut(key, ::LinkedHashMap)
                val changes = roots.getOrPut(segment.owner.root, ::LinkedHashMap)
                record(changes, segment, id)
            }
        }
        for ((key, original) in touched) checkBucket(exact, key, ownRoots, original)
    }

    private fun checkBucket(
        exact: ExactAdjacencyReads,
        key: ExactRelationKey,
        ownRoots: Set<WriteBuffer>,
        original: Map<WriteBuffer, MutableMap<Int, Int?>>,
    ) {
        val stored = nodeIds.baseOf(key.source)?.let {
            exact.getExactOutgoingEdges(it, key.kind, key.key)
        }.orEmpty()
        val baseTargets = stored.associate { edge ->
            edgeIds.logicalOf(edge) to nodeIds.logicalOf(base.getEdgeStructure(edge).dst)
        }
        val baseCounts = baseTargets.values.groupingBy { it }.eachCount()
        val roots = LinkedHashMap(original)
        // Outside roots retain supplied visibility; own stored deletions come only from raw publication records.
        for (block in stack.points.relationEffects.suppliedRelations(key)) {
            val segment = block.segment
            if (segment.owner.root in ownRoots) continue
            val changes = roots.getOrPut(segment.owner.root, ::LinkedHashMap)
            for (id in block.records) record(changes, segment, id)
        }
        val additions = roots.values.asSequence().flatMap { changes ->
            changes.asSequence().mapNotNull { (id, target) -> target.takeUnless { id in baseTargets } }
        }
        val target = additions.firstOrNull() ?: return
        check(additions.asIterable().hasOnlyTarget(target) { it }) { "Projected adjacency has conflicting targets at $key" }
        checkStoredTargets(key, target, baseTargets, baseCounts[target] ?: 0, roots.values)
    }

    private fun checkStoredTargets(
        key: ExactRelationKey,
        target: Int,
        baseTargets: Map<Int, Int>,
        targetCount: Int,
        roots: Collection<Map<Int, Int?>>,
    ) {
        for (changes in roots) {
            var removed = 0
            var removedTarget = 0
            for ((id, present) in changes) {
                val destination = if (present == null) baseTargets[id] else null
                if (destination == null) continue
                removed++
                if (destination == target) removedTarget++
            }
            check(baseTargets.size - removed == targetCount - removedTarget) {
                "Projected adjacency conflicts with a stored target at $key"
            }
        }
    }

    private fun record(changes: MutableMap<Int, Int?>, segment: Segment, id: Int) {
        when (segment.edges.presence(id)) {
            true -> changes[id] = segment.relationMembership.getValue(id).incoming.destination
            false -> changes[id] = null
            null -> Unit
        }
    }

}
