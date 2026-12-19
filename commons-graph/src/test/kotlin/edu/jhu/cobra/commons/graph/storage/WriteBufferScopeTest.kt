package edu.jhu.cobra.commons.graph.storage

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/*
 * Behavior tests for InterpretationStorage.withBuffer (design-storage-buffer-scope.md; spec-storage-buffer-scope.md).
 *
 * - `commits the buffer when completed accepts the result` -- commit publishes writes and returns the result
 * - `discards the buffer when completed rejects the result` -- discard drops writes, notifies once, returns result
 * - `discards the buffer when body throws` -- exception propagates after one discard
 * - `discards the buffer when completed throws` -- predicate exception propagates after one discard
 * - `nested scope passes writes to parent only on commit` -- discarded child leaves parent clean; committed child stays
 */
internal class WriteBufferScopeTest {
    private fun newView(): Pair<LayeredContentStorage, InterpretationStorage> {
        val base = createGraphStorage()
        return base to InterpretationStorage(base, ::graphWriteMerge)
    }

    @Test
    fun `commits the buffer when completed accepts the result`() {
        val (base, view) = newView()
        var reverts = 0
        view.addRevertListener { reverts++ }

        var added = 0
        val result = view.withBuffer({ it == "ok" }) {
            added = view.addNode()
            "ok"
        }

        assertEquals("ok", result)
        assertTrue(view.containsNode(added))
        assertEquals(1, base.nodeIDs.size)
        assertEquals(0, reverts)
        assertFalse(view.openBuffer().also(WriteBuffer::discard).isNested)
    }

    @Test
    fun `discards the buffer when completed rejects the result`() {
        val (base, view) = newView()
        var reverts = 0
        view.addRevertListener { reverts++ }

        var added = 0
        val result = view.withBuffer({ false }) {
            added = view.addNode()
            "drop"
        }

        assertEquals("drop", result)
        assertFalse(view.containsNode(added))
        assertEquals(0, base.nodeIDs.size)
        assertEquals(1, reverts)
        assertFalse(view.openBuffer().also(WriteBuffer::discard).isNested)
    }

    @Test
    fun `discards the buffer when body throws`() {
        val (_, view) = newView()
        var reverts = 0
        view.addRevertListener { reverts++ }

        var added = 0
        val failure = assertFailsWith<IllegalStateException> {
            view.withBuffer({ true }) {
                added = view.addNode()
                error("body failed")
            }
        }

        assertEquals("body failed", failure.message)
        assertFalse(view.containsNode(added))
        assertEquals(1, reverts)
        assertFalse(view.openBuffer().also(WriteBuffer::discard).isNested)
    }

    @Test
    fun `discards the buffer when completed throws`() {
        val (_, view) = newView()
        var reverts = 0
        view.addRevertListener { reverts++ }

        var added = 0
        val failure = assertFailsWith<IllegalArgumentException> {
            view.withBuffer<String>({ throw IllegalArgumentException("bad result") }) {
                added = view.addNode()
                "ok"
            }
        }

        assertEquals("bad result", failure.message)
        assertFalse(view.containsNode(added))
        assertEquals(1, reverts)
        assertFalse(view.openBuffer().also(WriteBuffer::discard).isNested)
    }

    @Test
    fun `nested scope passes writes to parent only on commit`() {
        val (base, view) = newView()
        val outer = view.openBuffer()
        var reverts = 0
        view.addRevertListener { reverts++ }

        var dropped = 0
        view.withBuffer({ false }) {
            dropped = view.addNode()
        }
        assertFalse(view.containsNode(dropped))
        assertEquals(1, reverts)

        var kept = 0
        view.withBuffer({ true }) {
            kept = view.addNode()
        }
        assertTrue(view.containsNode(kept))
        assertEquals(0, base.nodeIDs.size)
        assertEquals(1, reverts)

        outer.commit()
        assertTrue(view.containsNode(kept))
        assertFalse(view.containsNode(dropped))
        assertEquals(1, base.nodeIDs.size)
        assertEquals(WriteBuffer.State.COMMITTED, outer.state)
    }
}
