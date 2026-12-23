/**
 * Buffered relation order and index maintenance.
 * - `middle held incoming cancellation retires in place with original suppliers and callback image` restores order.
 * - `relation maintenance is per fresh edge and parent tail reuse leaves no dead handles` checks index cleanup.
 * - `a one-group read equals the read of its singleton group set through buffered additions and deletions` compares
 *   the two group overloads of the view on stored, buffered, deleted and discarded edges.
 */
package edu.jhu.cobra.commons.graph.storage

import edu.jhu.cobra.commons.graph.EntityNotExistException
import edu.jhu.cobra.commons.graph.GraphWrite.Companion.atomic
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith

internal class BufferedRelationTest {
    @Test
    fun `middle held incoming cancellation retires in place with original suppliers and callback image`() {
        val view = InterpretationStorage(createGraphStorage(), ::graphWriteMerge)
        val destination = view.addNode()
        fun family(): Pair<HoldableBuffer, Int> {
            val root = view.openBuffer(ReferenceEnumerationFixture())
            val source = view.addNode()
            val edge = view.addEdge(source, destination, "scope", emptyMap())
            return root to edge
        }
        val (first, firstEdge) = family()
        first.hold()
        val (middle, middleEdge) = family()
        val child = view.openBuffer()
        view.atomic { view.deleteEdge(middleEdge) }
        child.commit()
        middle.hold()
        val (last, lastEdge) = family()
        last.hold()
        val visits = RelationVisits(first.stack)
        val before = view.supplied.incomingEdges(destination)
        val beforeCounts = visits.counts()
        assertEquals(4, beforeCounts[2], "four actual selected add/delete records, including the canceled pair")
        assertEquals(listOf(firstEdge, lastEdge), before.value.toList())
        assertEquals(setOf(first, middle, child, last), before.suppliers)
        assertEquals(emptySet(), view.getIncomingEdges(destination))
        val reader = view.openBuffer()
        assertFailsWith<IllegalStateException> {
            check(before.suppliers.all { it.root === reader })
        }
        reader.discard()
        var notices = 0
        view.addRevertListener {
            notices++
            assertEquals(
                listOf(firstEdge, middleEdge, lastEdge), view.supplied.incomingEdges(destination).value.toList(),
            )
            assertEquals(emptySet(), view.getIncomingEdges(destination))
            view.withRestoredEdges(setOf(middleEdge)) {
                assertEquals(destination, view.getEdgeStructure(middleEdge).dst)
            }
        }
        view.retire(listOf(child), emptyList())
        val after = view.supplied.incomingEdges(destination)
        assertEquals(1, notices)
        assertEquals(listOf(firstEdge, middleEdge, lastEdge), after.value.toList())
        assertEquals(setOf(first, middle, last), after.suppliers)
        assertEquals(emptySet(), view.getIncomingEdges(destination))
        assertFailsWith<EntityNotExistException> { view.getEdgeStructure(middleEdge) }
    }

    @Test
    fun `relation maintenance is per fresh edge and parent tail reuse leaves no dead handles`() {
        verifyFreshRelationSiblings()
        val view = InterpretationStorage(createGraphStorage(), ::graphWriteMerge)
        val source = view.addNode()
        val destination = view.addNode()
        val parent = view.openBuffer()
        val stack = parent.stack
        val first = view.addEdge(source, destination, "scope", emptyMap())
        val tail = stack.segments.single()
        val child = view.openBuffer()
        view.addEdge(source, destination, "scope", emptyMap())
        child.discard()
        val beforeReuse = relationSnapshot(stack)
        val second = view.addEdge(source, destination, "scope", emptyMap())
        assertEquals(tail, stack.segments.single())
        assertEquals(listOf(0, 0, 0, RELATION_INCIDENCES, 0), relationDelta(beforeReuse, relationSnapshot(stack)))
        assertEquals(listOf(first, second), view.getIncomingEdges(destination).toList())
        assertEquals(listOf(0L, 1L), tail.relationMembership.values.map { it.ordinal })
        assertEquals(2L, tail.nextRelationOrdinal)
        parent.discard()
        assertEquals(emptyMap(), relationSnapshot(stack))
        repeat(4) {
            val held = view.openBuffer(ReferenceEnumerationFixture())
            val live = view.addNode()
            val allocated = view.openBuffer()
            view.addEdge(live, destination, "scope", emptyMap())
            allocated.commit()
            held.hold()
            val later = view.openBuffer(ReferenceEnumerationFixture())
            view.addNode()
            later.hold()
            val beforePrune = relationSnapshot(stack)
            view.retire(listOf(allocated), emptyList())
            assertEquals(listOf(0, 0, SUPPLIED_RELATION_KEYS, 0, SUPPLIED_RELATION_KEYS),
                relationDelta(beforePrune, relationSnapshot(stack)))
            assertEquals(emptyMap(), relationSnapshot(stack))
            assertEquals(0, held.segments.sumOf { it.relationMembership.size })
            assertEquals(0, allocated.segments.sumOf { it.relationMembership.size })
            assertEquals(true, view.containsNode(live))
            later.discard()
            held.discard()
            assertEquals(emptyMap(), relationSnapshot(stack))
            assertEquals(emptyList(), stack.segments)
        }
    }

    @Test
    fun `a one-group read equals the read of its singleton group set through buffered additions and deletions`() {
        val grouping: (String) -> String = { it.substringBefore('@') }
        val base = StorageAccess(LayeredStorageImpl(StorageSchema(emptyList()), tagGroup = grouping))
        val view = InterpretationStorage(base, ::graphWriteMerge)
        val source = view.addNode()
        val target = view.addNode()
        fun groupReads(group: String): List<List<Int>> {
            val outgoing = view.getOutgoingEdges(source, group).toList()
            val incoming = view.getIncomingEdges(target, group).toList()
            assertEquals(view.getOutgoingEdges(source, setOf(group)).toList(), outgoing)
            assertEquals(view.getIncomingEdges(target, setOf(group)).toList(), incoming)
            return listOf(outgoing, incoming)
        }
        val stored = view.addEdge(source, target, "bind@1", emptyMap())
        val other = view.addEdge(source, target, "other", emptyMap())
        assertEquals(listOf(listOf(stored), listOf(stored)), groupReads("bind"))

        val buffer = view.openBuffer()
        val second = view.addEdge(source, target, "bind@2", emptyMap())
        val third = view.addEdge(source, target, "bind@3", emptyMap())
        val fresh = view.addNode()
        val fromFresh = view.addEdge(fresh, target, "bind@4", emptyMap())
        view.atomic { view.deleteEdge(second) }
        assertEquals(listOf(listOf(stored, third), listOf(stored, third, fromFresh)), groupReads("bind"))
        assertEquals(listOf(fromFresh), view.getOutgoingEdges(fresh, "bind").toList())
        view.atomic { view.deleteEdge(stored) }
        assertEquals(listOf(listOf(third), listOf(third, fromFresh)), groupReads("bind"))
        assertEquals(listOf(listOf(other), listOf(other)), groupReads("other"))
        assertEquals(listOf(emptyList(), emptyList()), groupReads("missing"))

        buffer.discard()
        assertEquals(listOf(listOf(stored), listOf(stored)), groupReads("bind"))
        assertFailsWith<EntityNotExistException> { view.getOutgoingEdges(fresh, "bind") }
    }
}

internal data class RelationSnapshotKey(val supplied: Boolean, val key: RelationKey, val original: Segment)
internal data class RelationSnapshot(val block: RelationBlock, val records: Set<Int>)

// Snapshots actual relation state around one executed operation; the observer's own inspection is outside its cost.
internal fun relationSnapshot(stack: BufferStack): Map<RelationSnapshotKey, RelationSnapshot> {
    val result = LinkedHashMap<RelationSnapshotKey, RelationSnapshot>()
    for ((fieldName, supplied) in listOf("relations" to false, "suppliedRelations" to true)) {
        val field = RelationEffects::class.java.getDeclaredField(fieldName)
        field.isAccessible = true
        @Suppress("UNCHECKED_CAST")
        val buckets = field.get(stack.points.relationEffects) as Map<RelationKey, Map<Segment, RelationBlock>>
        for ((key, blocks) in buckets) for ((original, block) in blocks) {
            result[RelationSnapshotKey(supplied, key, original)] = RelationSnapshot(block, block.records.toSet())
        }
    }
    return result
}

// Added/replaced/removed blocks and added/removed record incidences, each counted from observed before/after state.
internal fun relationDelta(
    before: Map<RelationSnapshotKey, RelationSnapshot>,
    after: Map<RelationSnapshotKey, RelationSnapshot>,
): List<Int> = listOf(
    after.keys.count { it !in before },
    after.count { (key, value) -> before[key]?.let { it.block !== value.block } == true },
    before.keys.count { it !in after },
    after.entries.sumOf { (key, value) -> (value.records - before[key]?.records.orEmpty()).size },
    before.entries.sumOf { (key, value) -> (value.records - after[key]?.records.orEmpty()).size },
)

private fun verifyFreshRelationSiblings() {
    for (width in listOf(0, 2, 4, 8)) {
        val view = InterpretationStorage(createGraphStorage(), ::graphWriteMerge)
        val source = view.addNode()
        val destination = view.addNode()
        val parent = view.openBuffer()
        val stack = parent.stack
        val deltas = ArrayList<List<Int>>()
        repeat(width) {
            val child = view.openBuffer()
            val before = relationSnapshot(stack)
            view.addEdge(source, destination, "scope", emptyMap())
            deltas += relationDelta(before, relationSnapshot(stack))
            child.commit()
        }
        assertEquals(List(width) { listOf(RELATION_INCIDENCES, 0, 0, RELATION_INCIDENCES, 0) }, deltas)
        val retained = relationSnapshot(stack)
        assertEquals(RELATION_INCIDENCES * width, retained.size)
        assertEquals(width, stack.segments.sumOf { it.relationMembership.size })
        parent.discard()
        assertEquals(emptyMap(), relationSnapshot(stack))
        assertEquals(emptyList(), stack.segments)
    }
}

// Full/grouped incoming and outgoing plus pair/triple: six structural keys in each visibility projection.
private const val SUPPLIED_RELATION_KEYS = 6
private const val RELATION_INCIDENCES = 2 * SUPPLIED_RELATION_KEYS
// A projected record adds one exact key per visibility projection.
internal const val PROJECTED_RELATION_INCIDENCES = RELATION_INCIDENCES + 2
