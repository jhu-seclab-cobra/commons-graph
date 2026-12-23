/**
 * - `subtree collection visits each segment once per pass` checks hold, discard, planning and retirement.
 * - `ordinary commit binds rows without collecting subtrees` checks admission, bindings and index release.
 * - `held publication uses the cached root and enumeration` checks work across nesting depths.
 */
package edu.jhu.cobra.commons.graph.storage

import edu.jhu.cobra.commons.graph.GraphWrite.Companion.atomic
import edu.jhu.cobra.commons.value.strVal
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertSame

internal class NestedBufferTest {
    private val depths = listOf(0, 1, 4, 16, 64)

    @Test
    fun `subtree collection visits each segment once per pass`() {
        for ((operation, passes) in mapOf("hold" to 1, "discard" to 1, "plan" to 1, "retire" to 2)) {
            for (depth in depths) {
                val view = InterpretationStorage(createGraphStorage(), ::graphWriteMerge)
                val root = view.openBuffer(ReferenceEnumerationFixture())
                val buffers = nested(view, root, depth)
                if (operation == "plan" || operation == "retire") root.hold()
                val visits = SubtreeVisits(buffers)
                when (operation) {
                    "hold" -> root.hold()
                    "discard" -> root.discard()
                    "plan" -> view.publish(listOf(root))
                    "retire" -> view.retire(listOf(root), emptyList())
                }
                assertEquals(List(depth + 1) { passes }, visits.counts, "$operation at depth $depth")
                assertEquals(1, visits.depth, "$operation must use an iterative traversal")
            }
        }
    }

    @Test
    fun `ordinary commit binds rows without collecting subtrees`() {
        for (depth in depths) for (selected in listOf(false, true)) {
            checkOrdinaryCommit(depth, selected)
        }
    }

    private fun checkOrdinaryCommit(depth: Int, selected: Boolean) {
        val projection = AdjacencyProjection("link", "kind", "key")
        val base = StorageAccess(LayeredStorageImpl(StorageSchema(emptyList()), projection))
        val view = InterpretationStorage(base, ::graphWriteMerge)
        val source = view.addNode()
        val root = view.openBuffer()
        val buffers = listOf(root) + List(depth) { view.openBuffer() }
        for (buffer in buffers.asReversed()) {
            view.atomic { view.setNodeProperties(source, mapOf("note" to "level".strVal)) }
            if (selected && buffer === buffers.last()) {
                val target = view.addNode(mapOf("kind" to "type".strVal, "key" to "item".strVal))
                view.attachExact(source, target)
            }
            if (buffer !== root) buffer.commit()
        }
        val probe = StorageProbe(view, base, emptyList())
        val before = probe.snapshot()
        val visits = SubtreeVisits(buffers)
        val reads = RelationVisits(root.stack)
        root.commit()
        assertEquals(List(depth + 1) { 0 }, visits.counts)
        assertEquals(if (selected) listOf(1, 1, 1) else listOf(0, 0, 0), reads.relations())
        val after = probe.snapshot()
        assertEquals(before.ids.map { it.next }, after.ids.map { it.next })
        assertEquals(before.view, after.view)
        assertBindings(after)
        assertNull(root.stack.top)
        assertEquals(emptyList(), root.stack.segments)
        assertEquals(emptyMap(), relationSnapshot(root.stack))
        val writes = EntityPointIndex::class.java.getDeclaredField("writes").apply { isAccessible = true }
        assertEquals(0, (writes.get(root.stack.points) as Map<*, *>).size)
    }

    private fun assertBindings(after: Snapshot) {
        val (nodes, edges) = after.ids
        for ((id, row) in after.view.nodes) {
            assertEquals(row, after.base.nodes.getValue(if (id < 0) nodes.toBase.getValue(id) else id))
        }
        for ((id, edge) in after.view.edges) {
            val (structure, row) = after.base.edges.getValue(edges.toBase.getValue(id))
            val logical = structure.copy(
                src = nodes.toLogical[structure.src] ?: structure.src,
                dst = nodes.toLogical[structure.dst] ?: structure.dst,
            )
            assertEquals(edge, logical to row)
        }
        assertEquals(after.view.nodes.size to after.view.edges.size, after.base.nodes.size to after.base.edges.size)
    }

    @Test
    fun `held publication uses the cached root and enumeration`() {
        for (depth in depths) {
            val base = CountingStorage(createGraphStorage())
            val view = InterpretationStorage(base, ::graphWriteMerge)
            val refs = ReferenceEnumerationFixture()
            val root = view.openBuffer(refs)
            val buffers = nested(view, root, depth)
            root.hold()
            for (buffer in buffers) {
                assertSame(root, buffer.root)
                assertSame(refs, buffer.enumeration)
            }
            val before = refs.propertyCalls
            view.publish(listOf(root))
            assertEquals(WriteBuffer.State.COMMITTED, root.state)
            assertEquals(depth + 1, base.writes)
            assertEquals(depth + 1, refs.propertyCalls - before)
        }
    }

    private fun nested(view: InterpretationStorage, root: WriteBuffer, depth: Int): List<WriteBuffer> {
        val buffers = listOf(root) + List(depth) { view.openBuffer() }
        for (buffer in buffers.asReversed()) {
            view.addNode(mapOf("note" to "value".strVal))
            if (buffer !== root) buffer.commit()
        }
        return buffers
    }
}

// Each buffer owns one segment. Count its enumeration only from subtreeSegments, excluding replay and cleanup.
private class SubtreeVisits(buffers: List<WriteBuffer>) {
    val counts = MutableList(buffers.size) { 0 }
    var depth = 0
        private set

    init {
        val field = WriteBuffer::class.java.getDeclaredField("segments").apply { isAccessible = true }
        for ((index, buffer) in buffers.withIndex()) {
            val observed = object : ArrayList<Segment>(buffer.segments) {
                override fun iterator(): MutableIterator<Segment> {
                    val frames = Thread.currentThread().stackTrace.count { it.methodName == "subtreeSegments" }
                    if (frames > 0) counts[index]++
                    depth = maxOf(depth, frames)
                    return super.iterator()
                }
            }
            field.set(buffer, observed)
        }
    }
}
