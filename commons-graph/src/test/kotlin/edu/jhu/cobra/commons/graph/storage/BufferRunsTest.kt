package edu.jhu.cobra.commons.graph.storage

import edu.jhu.cobra.commons.value.IntVal
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertSame
import kotlin.test.assertTrue

/*
 * Behavior tests for BufferRuns (design-buffer-ownership.md; spec-buffer-ownership.md).
 *
 * - `a nested owner that returns ends the invoker run and starts the next` -- one run per owner, invoker continues
 * - `a nested owner that throws keeps a run another owner's write names` -- the retirement keeps it under its owner
 * - `a nested owner that throws with no kept run leaves no run` -- the retirement releases every run of the owner
 * - `the invoker continues in a new run after a throw` -- the invoker's writes land in a run of the body
 * - `a side run is kept with a tag or discarded` -- JOIN-style runs outside the owners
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
                scope.nested(inner) { view.setNodeProperties(named, mapOf("p" to IntVal(1L))) }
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
    fun `a side run is kept with a tag or discarded`() {
        scope.startBody()
        scope.endRun()
        val kept = scope.openSide()
        scope.keepSide("header")
        val dropped = scope.openSide()
        val gone = view.addNode()
        scope.discardSide()

        assertEquals(listOf("header"), scope.runs.map { it.tag })
        assertSame(kept, scope.runs.single().buffer)
        assertEquals(WriteBuffer.State.DISCARDED, dropped.state)
        assertFalse(view.containsNode(gone))
        entry.discard()
    }
}
