package edu.jhu.cobra.commons.graph.storage

import edu.jhu.cobra.commons.graph.GraphFixtures.TestMultipleGraph
import edu.jhu.cobra.commons.graph.GraphFixtures.TestNode
import edu.jhu.cobra.commons.graph.GraphWrite.Companion.atomic
import edu.jhu.cobra.commons.value.IntVal
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertSame
import kotlin.test.assertTrue

/*
 * Behavior tests for BufferRuns (design-buffer-ownership.md; spec-buffer-ownership.md).
 *
 * - `a nested owner that returns ends the invoker run and starts the next` -- one run per owner, invoker continues
 * - `a nested owner that throws keeps a run another owner's write names` -- the retirement keeps it under its owner
 * - `a nested owner that throws with no kept run leaves no run` -- the retirement releases every run of the owner
 * - `the invoker continues in a new run after a throw` -- the invoker's writes land in a run of the body
 * - `a side run keeps its supplied node with the caller tag` -- commit the supplier without an owner
 * - `a side run discards writes for an existing node` -- return the existing node without computing a tag
 * - `a throwing side run stays open for discardOpen` -- preserve the exception and discard the writes on request
 */
internal class BufferRunsTest {
    private class Owner

    private val view = InterpretationStorage(createGraphStorage(), ::graphWriteMerge)
    private val entry = view.openBuffer(ReferenceEnumerationFixture())
    private val scope = BufferRuns<Owner, String>(view)

    @Test
    fun `a nested owner that returns ends the invoker run and starts the next`() {
        val body = scope.startBody()
        val owner = Owner()
        val before = view.addNode()
        var inside = 0

        scope.nested(owner) { inside = view.addNode() }
        val after = view.addNode()
        scope.endRun()

        assertEquals(2, body.size)
        assertEquals(listOf(WriteBuffer.State.COMMITTED, WriteBuffer.State.COMMITTED), body.map { it.state })
        assertEquals(1, scope.runs.size)
        val run = scope.runs.single()
        assertSame(owner, run.owner)
        assertEquals(WriteBuffer.State.COMMITTED, run.buffer.state)
        assertTrue(listOf(before, inside, after).all(view::containsNode))
        entry.discard()
    }

    @Test
    fun `a nested owner that throws keeps a run another owner's write names`() {
        scope.startBody()
        val thrower = Owner()
        val inner = Owner()
        var named = 0

        assertFailsWith<IllegalStateException> {
            scope.nested(thrower) {
                named = view.addNode()
                scope.nested(inner) { view.atomic { view.setNodeProperties(named, mapOf("p" to IntVal(1L))) } }
                view.addNode()
                error("callee failed")
            }
        }

        assertEquals(listOf(thrower, inner), scope.runs.map { it.owner })
        assertTrue(scope.runs.all { it.buffer.state == WriteBuffer.State.COMMITTED })
        assertTrue(view.containsNode(named))
        scope.endRun()
        entry.discard()
    }

    @Test
    fun `a nested owner that throws with no kept run leaves no run`() {
        scope.startBody()
        val thrower = Owner()
        val inner = Owner()
        var dropped = 0

        assertFailsWith<IllegalStateException> {
            scope.nested(thrower) {
                dropped = view.addNode()
                scope.nested(inner) {}
                error("callee failed")
            }
        }

        assertEquals(listOf(inner), scope.runs.map { it.owner })
        assertFalse(view.containsNode(dropped))
        scope.endRun()
        entry.discard()
    }

    @Test
    fun `the invoker continues in a new run after a throw`() {
        val body = scope.startBody()

        assertFailsWith<IllegalStateException> { scope.nested(Owner()) { error("callee failed") } }
        val later = view.addNode()
        scope.endRun()

        assertEquals(2, body.size)
        assertEquals(WriteBuffer.State.COMMITTED, body.last().state)
        assertTrue(view.containsNode(later))
        entry.discard()
    }

    @Test
    public fun `a side run keeps its supplied node with the caller tag`() {
        val graph = TestMultipleGraph(view)
        val node = scope.keepSideIfSupplied(tag = { "kept-${it.id}" }) { graph.addNode("a") }

        val run = scope.runs.single()
        assertSame(node, graph.getNode("a"))
        assertSame(run.buffer, view.nodeSupplier(node.storageId))
        assertEquals(WriteBuffer.State.COMMITTED, run.buffer.state)
        assertNull(run.owner)
        assertEquals("kept-a", run.tag)
        entry.discard()
    }

    @Test
    public fun `a side run discards writes for an existing node`() {
        val node = TestMultipleGraph(view).addNode("a")
        var added = 0
        val returned = scope.keepSideIfSupplied(tag = { error("Unexpected tag") }) {
            added = view.addNode()
            node
        }

        assertSame(node, returned)
        assertFalse(view.containsNode(added))
        assertEquals(emptyList(), scope.runs)
        entry.discard()
    }

    @Test
    public fun `a throwing side run stays open for discardOpen`() {
        val failure = IllegalStateException("Body failed")
        var added = 0
        val thrown = assertFailsWith<IllegalStateException> {
            scope.keepSideIfSupplied<TestNode>(tag = { it.id }) {
                added = view.addNode()
                throw failure
            }
        }

        assertSame(failure, thrown)
        assertEquals(WriteBuffer.State.OPEN, view.nodeSupplier(added)?.state)
        scope.discardOpen()
        assertFalse(view.containsNode(added))
        assertEquals(emptyList(), scope.runs)
        entry.discard()
    }
}
