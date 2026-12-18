/**
 * Results of buffer operations on a buffer with committed descendants, at several nesting depths. The visit counts
 * of the traversals are in NestedBufferTest.
 * - `held buffers keep or release their nodes at every depth` checks hold, discard, publication and retirement.
 * - `ordinary commits apply the latest write at every depth` checks a plain commit and a commit with an exact edge.
 */
package edu.jhu.cobra.commons.graph.storage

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

    @Test
    fun `held buffers keep or release their nodes at every depth`() {
        for (depth in depths) for (operation in listOf("hold", "discard", "publish", "retire")) {
            val label = "$operation at depth $depth"
            val (base, view) = Fixture().let { it.base to it.view }
            val root = view.openBuffer(ReferenceEnumerationFixture())
            val buffers = listOf<WriteBuffer>(root) + List(depth) { view.openBuffer() }
            val nodes = buffers.asReversed().map { buffer ->
                view.addNode(mapOf("note" to "value".strVal)).also { if (buffer !== root) buffer.commit() }
            }
            root.hold()
            val held = operation == "hold"
            when (operation) {
                "discard" -> root.discard()
                "publish" -> view.publish(listOf(root))
                // The retirement releases the superseded buffer and each committed child it left without a write.
                "retire" -> assertEquals(buffers.toSet(), view.retire(listOf(root), emptyList()).toSet(), label)
            }
            val counts = view.bufferedCounts()
            assertEquals(if (held) 1 else 0, counts.held, label)
            assertEquals(if (held) depth + 1 else 0, counts.nodes, label)
            val expectedState = mapOf(
                "hold" to WriteBuffer.State.HELD,
                "discard" to WriteBuffer.State.DISCARDED,
                "publish" to WriteBuffer.State.COMMITTED,
            )
            expectedState[operation]?.let { assertEquals(it, root.state, label) }
            // A held buffer keeps its added nodes visible; only a publication moves them to the underlying storage.
            assertEquals(if (held || operation == "publish") nodes.size else 0, nodes.count(view::containsNode), label)
            assertEquals(if (operation == "publish") nodes.size else 0, base.nodeIDs.size, label)
            if (operation == "publish") assertTrue(nodes.all { view.nodeSupplier(it) == null }, label)
        }
    }

    @Test
    fun `ordinary commits apply the latest write at every depth`() {
        for (depth in depths) for (withEdge in listOf(false, true)) {
            val label = "depth $depth, edge $withEdge"
            val (base, view) = Fixture().let { it.base to it.view }
            val source = view.addNode()
            val root = view.openBuffer()
            val buffers = listOf(root) + List(depth) { view.openBuffer() }
            // The innermost buffer writes first and each parent writes after its child committed, so the root's write is last.
            for ((level, buffer) in buffers.withIndex().reversed()) {
                view.setNodeProperties(source, mapOf("note" to "level$level".strVal))
                if (withEdge && level == depth) {
                    view.attachExact(source, view.addNode(mapOf("kind" to "type".strVal, "key" to "item".strVal)))
                }
                if (buffer !== root) buffer.commit()
            }
            root.commit()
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
}
