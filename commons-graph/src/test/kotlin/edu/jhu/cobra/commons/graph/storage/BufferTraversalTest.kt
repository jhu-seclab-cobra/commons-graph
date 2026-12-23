/**
 * Results of buffer operations on a buffer with committed descendants, at several nesting depths. The visit counts
 * of the traversals are in NestedBufferTest.
 * - `held buffers keep or release their nodes at every depth` checks hold, discard, publication and retirement.
 * - `ordinary commits apply the latest write at every depth` checks a plain commit and a commit with an exact edge.
 */
package edu.jhu.cobra.commons.graph.storage

import edu.jhu.cobra.commons.graph.GraphWrite.Companion.atomic
import edu.jhu.cobra.commons.value.strVal
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

internal class BufferTraversalTest {
    private val depths = listOf(0, 1, 4, 16)

    private class Fixture {
        val projection = AdjacencyProjection("link", "kind", "key")
        val base = StorageAccess(LayeredStorageImpl(StorageSchema(emptyList()), projection))
        val view = InterpretationStorage(base, ::graphWriteMerge)
    }

    private val operations = listOf("hold", "discard", "publish", "retire")
    private val expectedStates = mapOf(
        "hold" to WriteBuffer.State.HELD,
        "discard" to WriteBuffer.State.DISCARDED,
        "publish" to WriteBuffer.State.COMMITTED,
    )

    @Test
    fun `held buffers keep or release their nodes at every depth`() {
        val cases = depths.flatMap { depth -> operations.map { depth to it } }
        for ((depth, operation) in cases) checkHeldCase(depth, operation)
    }

    private fun checkHeldCase(depth: Int, operation: String) {
        val label = "$operation at depth $depth"
        val fixture = Fixture()
        val (base, view) = fixture.base to fixture.view
        val root = view.openBuffer(ReferenceEnumerationFixture())
        val buffers = listOf<WriteBuffer>(root) + List(depth) { view.openBuffer() }
        val nodes = buffers.asReversed().map { buffer ->
            view.addNode(mapOf("note" to "value".strVal)).also { if (buffer !== root) buffer.commit() }
        }
        root.hold()
        applyOperation(view, root, buffers, operation, label)
        val held = operation == "hold"
        val counts = view.bufferedCounts()
        assertEquals(if (held) 1 else 0, counts.held, label)
        assertEquals(if (held) depth + 1 else 0, counts.nodes, label)
        expectedStates[operation]?.let { assertEquals(it, root.state, label) }
        assertHeldNodes(base, view, nodes, operation, label)
    }

    private fun applyOperation(
        view: InterpretationStorage,
        root: WriteBuffer,
        buffers: List<WriteBuffer>,
        operation: String,
        label: String,
    ) {
        when (operation) {
            "discard" -> root.discard()
            "publish" -> view.publish(listOf(root))
            // The retirement releases the superseded buffer and each committed child it left without a write.
            "retire" -> assertEquals(buffers.toSet(), view.retire(listOf(root), emptyList()).toSet(), label)
        }
    }

    private fun assertHeldNodes(
        base: StorageAccess,
        view: InterpretationStorage,
        nodes: List<Int>,
        operation: String,
        label: String,
    ) {
        val held = operation == "hold"
        val published = operation == "publish"
        // A held buffer keeps its added nodes visible; only a publication moves them to the underlying storage.
        assertEquals(if (held || published) nodes.size else 0, nodes.count(view::containsNode), label)
        assertEquals(if (published) nodes.size else 0, base.nodeIDs.size, label)
        if (published) assertTrue(nodes.all { view.nodeSupplier(it) == null }, label)
    }

    @Test
    fun `ordinary commits apply the latest write at every depth`() {
        val cases = depths.flatMap { depth -> listOf(false, true).map { depth to it } }
        for ((depth, withEdge) in cases) checkCommitCase(depth, withEdge)
    }

    private fun checkCommitCase(depth: Int, withEdge: Boolean) {
        val label = "depth $depth, edge $withEdge"
        val fixture = Fixture()
        val (base, view) = fixture.base to fixture.view
        val source = view.addNode()
        val root = view.openBuffer()
        val buffers = listOf(root) + List(depth) { view.openBuffer() }
        // The innermost buffer writes first and each parent writes after its child committed, so the root's write is last.
        for ((level, buffer) in buffers.withIndex().reversed()) {
            writeLevel(view, source, level, withEdge && level == depth)
            if (buffer !== root) buffer.commit()
        }
        root.commit()
        assertCommitted(base, view, source, root, withEdge, label)
    }

    private fun writeLevel(view: InterpretationStorage, source: Int, level: Int, withEdge: Boolean) {
        view.atomic { view.setNodeProperties(source, mapOf("note" to "level$level".strVal)) }
        if (withEdge) view.attachExact(source, view.addNode(mapOf("kind" to "type".strVal, "key" to "item".strVal)))
    }

    private fun assertCommitted(
        base: StorageAccess,
        view: InterpretationStorage,
        source: Int,
        root: WriteBuffer,
        withEdge: Boolean,
        label: String,
    ) {
        val exact = view.getExactOutgoingEdges(source, "type".strVal, "item".strVal)
        assertEquals(WriteBuffer.State.COMMITTED, root.state, label)
        assertNull(root.stack.top, label)
        assertEquals("level0".strVal, view.getNodeProperties(source)["note"], label)
        assertEquals("level0".strVal, base.getNodeProperties(source)["note"], label)
        assertEquals(if (withEdge) 1 else 0, exact.size, label)
        assertEquals(exact.size, base.getExactOutgoingEdges(source, "type".strVal, "item".strVal).size, label)
        assertEquals(exact.size, base.edgeIDs.size, label)
        assertEquals(1 + exact.size, base.nodeIDs.size, label)
    }
}
