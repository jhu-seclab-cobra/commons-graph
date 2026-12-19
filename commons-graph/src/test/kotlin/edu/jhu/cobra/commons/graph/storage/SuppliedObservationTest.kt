package edu.jhu.cobra.commons.graph.storage

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertSame

/*
 * Behavior test for Supplied.observed (design-storage-buffer-scope.md; spec-storage-buffer-scope.md).
 *
 * - `passes suppliers to observer and returns value` -- forwards suppliers unchanged and leaves buffer state intact
 */
internal class SuppliedObservationTest {
    @Test
    fun `passes suppliers to observer and returns value`() {
        val view = InterpretationStorage(createGraphStorage(), ::graphWriteMerge)
        val buffer = view.openBuffer()
        val supplied = Supplied("result", setOf(buffer))
        var seen: Set<WriteBuffer>? = null

        val returned = supplied.observed { seen = it }

        assertEquals("result", returned)
        assertSame(supplied.suppliers, seen)
        assertEquals(WriteBuffer.State.OPEN, buffer.state)
        buffer.discard()
    }
}
